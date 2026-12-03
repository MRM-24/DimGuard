package com.dimguard.firewall.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dimguard.firewall.DimGuardApp
import com.dimguard.firewall.MainActivity
import com.dimguard.firewall.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DimGuardTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val repository = (application as DimGuardApp).repository
        val isRunning = FirewallRuntimeState.snapshot.value.isRunning

        if (isRunning) {
            tileScope.launch {
                repository.setFirewallEnabled(false)
            }
            DimGuardVpnService.stop(applicationContext)
            updateTileState(active = false, subtitleText = getString(R.string.qs_tile_inactive_subtitle))
            return
        }

        val consentIntent = VpnService.prepare(this)
        if (consentIntent == null) {
            tileScope.launch {
                repository.setFirewallEnabled(true)
            }
            DimGuardVpnService.start(applicationContext)
            updateTileState(active = true, subtitleText = getString(R.string.qs_tile_active_subtitle))
        } else {
            // VPN consent has not been granted yet; open MainActivity with a one-time in-memory token
            val token = FirewallRuntimeState.issueTileEnableToken()
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_TILE_ENABLE_TOKEN, token)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    204,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(launchIntent)
            }
        }
    }

    private fun syncTileUi() {
        val snapshot = FirewallRuntimeState.snapshot.value
        val subtitle = if (snapshot.isRunning) {
            "${snapshot.activeNetwork.displayLabel} · ${snapshot.activeBlockedCount} blocked"
        } else {
            getString(R.string.qs_tile_inactive_subtitle)
        }
        updateTileState(active = snapshot.isRunning, subtitleText = subtitle)
    }

    private fun updateTileState(active: Boolean, subtitleText: String) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleText
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
