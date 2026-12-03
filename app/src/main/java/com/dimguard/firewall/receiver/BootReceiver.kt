package com.dimguard.firewall.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.dimguard.firewall.DimGuardApp
import com.dimguard.firewall.service.DimGuardVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != ACTION_QUICKBOOT_POWERON
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repository = (appContext as DimGuardApp).repository

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = repository.preferencesFlow.first()
                if (prefs.firewallEnabled &&
                    prefs.autoStartOnBoot &&
                    VpnService.prepare(appContext) == null
                ) {
                    DimGuardVpnService.start(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
