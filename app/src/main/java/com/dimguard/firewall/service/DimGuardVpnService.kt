package com.dimguard.firewall.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dimguard.firewall.DimGuardApp
import com.dimguard.firewall.MainActivity
import com.dimguard.firewall.R
import com.dimguard.firewall.model.ActiveNetworkType
import com.dimguard.firewall.model.FirewallPreferences
import com.dimguard.firewall.util.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.FileInputStream
import java.io.IOException

class DimGuardVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tunMutex = Mutex()

    private var vpnInterface: ParcelFileDescriptor? = null
    private var packetDrainJob: Job? = null
    private var monitorJob: Job? = null

    private var lastAppliedNetwork: ActiveNetworkType? = null
    private var lastAppliedBlocked: Set<String>? = null
    private var isForegroundActive = false

    private val repository by lazy { (application as DimGuardApp).repository }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    repository.setFirewallEnabled(false)
                }
                stopFirewallInternal()
                return START_NOT_STICKY
            }
            ACTION_START, ACTION_RELOAD, null -> {
                if (intent?.action == ACTION_START &&
                    vpnInterface != null &&
                    monitorJob?.isActive == true
                ) {
                    return START_STICKY
                }
                if (!isForegroundActive) {
                    val initialNetwork = NetworkMonitor.getCurrentNetworkType(this)
                    promoteToForeground(initialNetwork, 0)
                }
                startRuleAndNetworkObserver()
                return START_STICKY
            }
            else -> return START_STICKY
        }
    }

    private fun startRuleAndNetworkObserver() {
        if (monitorJob?.isActive == true) return

        monitorJob = serviceScope.launch {
            combine(
                repository.preferencesFlow,
                NetworkMonitor.observeActiveNetwork(applicationContext)
            ) { prefs, network ->
                prefs to network
            }.collect { (prefs, network) ->
                if (!prefs.firewallEnabled) {
                    stopFirewallInternal()
                    return@collect
                }
                applyRulesForNetwork(prefs, network)
            }
        }
    }

    private suspend fun applyRulesForNetwork(
        prefs: FirewallPreferences,
        network: ActiveNetworkType
    ) = tunMutex.withLock {
        val blockedForActive = when (network) {
            ActiveNetworkType.WIFI -> prefs.blockedWifi
            ActiveNetworkType.MOBILE -> prefs.blockedMobile
            ActiveNetworkType.NONE -> emptySet()
        }

        // Skip unnecessary TUN rebuild if neither network nor active block set changed
        if (vpnInterface != null &&
            network == lastAppliedNetwork &&
            blockedForActive == lastAppliedBlocked
        ) {
            return
        }

        val established = establishVpnTunnel(blockedForActive)
        if (established == null) {
            // VPN consent was revoked or unavailable
            repository.setFirewallEnabled(false)
            stopFirewallInternal()
            return
        }
        val (newInterface, addedBlockedCount) = established

        val previousInterface = vpnInterface
        val previousDrain = packetDrainJob

        vpnInterface = newInterface
        lastAppliedNetwork = network
        lastAppliedBlocked = blockedForActive

        packetDrainJob = launchPacketSink(newInterface)

        // Close previous TUN after the new one is active for seamless handoff
        previousDrain?.cancel()
        runCatching { previousInterface?.close() }

        FirewallRuntimeState.update(
            isRunning = true,
            activeNetwork = network,
            activeBlockedCount = addedBlockedCount
        )
        updateNotification(network, addedBlockedCount)
        requestTileRefresh()
    }

    private fun establishVpnTunnel(
        blockedForActive: Set<String>
    ): Pair<ParcelFileDescriptor, Int>? {
        val builder = Builder()
            .setSession("DimGuard Local Firewall")
            .setMtu(1500)
            .addAddress(LOCAL_IPV4_ADDRESS, 32)
            .addAddress(LOCAL_IPV6_ADDRESS, 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            // Sink DNS servers keep DNS queries from blocked apps inside the local TUN packet sink
            // so blocked apps cannot leak DNS lookups outside the VPN interface.
            .addDnsServer(LOCAL_DNS_IPV4)
            .addDnsServer(LOCAL_DNS_IPV6)
            .setBlocking(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        // Lightweight blocklist routing: ONLY blocked apps enter the local TUN interface.
        // Allowed apps bypass the VPN completely with zero speed loss or battery overhead.
        var addedBlockedCount = 0
        for (pkg in blockedForActive) {
            if (pkg == packageName) continue
            try {
                builder.addAllowedApplication(pkg)
                addedBlockedCount++
            } catch (_: PackageManager.NameNotFoundException) {
                // Skip uninstalled packages gracefully
            }
        }

        // Critical Android VpnService invariant:
        // If addAllowedApplication is never called, Android routes ALL apps through the VPN.
        // When 0 apps are blocked on the current network, route only DimGuard itself (which has
        // zero INTERNET permission and zero outbound traffic) so all other apps bypass untouched.
        if (addedBlockedCount == 0) {
            runCatching { builder.addAllowedApplication(packageName) }
        }

        val pfd = runCatching { builder.establish() }.getOrNull() ?: return null
        return pfd to addedBlockedCount
    }

    private fun launchPacketSink(pfd: ParcelFileDescriptor): Job {
        return serviceScope.launch(Dispatchers.IO) {
            val buffer = ByteArray(32767)
            try {
                FileInputStream(pfd.fileDescriptor).use { input ->
                    while (isActive) {
                        val bytesRead = input.read(buffer)
                        if (bytesRead < 0) break
                        // Intentionally drop all packets locally — zero external routing.
                    }
                }
            } catch (_: IOException) {
                // Expected when the TUN descriptor is closed during rebuild or shutdown
            }
        }
    }

    private fun stopFirewallInternal() {
        monitorJob?.cancel()
        monitorJob = null

        packetDrainJob?.cancel()
        packetDrainJob = null

        runCatching { vpnInterface?.close() }
        vpnInterface = null
        lastAppliedNetwork = null
        lastAppliedBlocked = null

        val currentNetwork = NetworkMonitor.getCurrentNetworkType(this)
        FirewallRuntimeState.markStopped(currentNetwork)
        requestTileRefresh()

        isForegroundActive = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        serviceScope.launch {
            repository.setFirewallEnabled(false)
        }
        stopFirewallInternal()
        super.onRevoke()
    }

    override fun onDestroy() {
        packetDrainJob?.cancel()
        monitorJob?.cancel()
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        isForegroundActive = false
        FirewallRuntimeState.markStopped(NetworkMonitor.getCurrentNetworkType(this))
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(network: ActiveNetworkType, blockedCount: Int) {
        val notification = buildNotification(network, blockedCount)
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
        isForegroundActive = true
    }

    private fun updateNotification(network: ActiveNetworkType, blockedCount: Int) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(network, blockedCount))
    }

    private fun buildNotification(network: ActiveNetworkType, blockedCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, DimGuardVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val blockedText = when (blockedCount) {
            0 -> "No apps blocked"
            1 -> "1 app blocked"
            else -> "$blockedCount apps blocked"
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_shield)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText("${network.displayLabel} · $blockedText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, DimGuardTileService::class.java)
            )
        }
    }

    companion object {
        const val ACTION_START = "com.dimguard.firewall.ACTION_START"
        const val ACTION_STOP = "com.dimguard.firewall.ACTION_STOP"
        const val ACTION_RELOAD = "com.dimguard.firewall.ACTION_RELOAD"

        private const val NOTIFICATION_CHANNEL_ID = "dimguard_firewall_channel"
        private const val NOTIFICATION_ID = 1042
        private const val LOCAL_IPV4_ADDRESS = "10.215.173.1"
        private const val LOCAL_IPV6_ADDRESS = "fd00:1:fd00:1:fd00:1:fd00:1"
        private const val LOCAL_DNS_IPV4 = "10.10.10.10"
        private const val LOCAL_DNS_IPV6 = "fd00:10:10::1"

        fun start(context: Context) {
            if (!FirewallRuntimeState.tryBeginStart()) {
                return
            }
            val intent = Intent(context, DimGuardVpnService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (t: Throwable) {
                FirewallRuntimeState.clearStarting()
                throw t
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DimGuardVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
