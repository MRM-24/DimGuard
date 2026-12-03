package com.dimguard.firewall

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dimguard.firewall.service.FirewallRuntimeState
import com.dimguard.firewall.ui.FirewallScreen
import com.dimguard.firewall.ui.FirewallViewModel
import com.dimguard.firewall.ui.theme.DimGuardTheme
import com.dimguard.firewall.util.BackgroundSettingsHelper

class MainActivity : ComponentActivity() {

    private val viewModel: FirewallViewModel by viewModels()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            viewModel.enableFirewallAfterConsent()
        } else {
            viewModel.disableFirewall()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Proceed with VPN consent regardless of notification choice;
        // foreground service notification displays automatically when granted.
        requestVpnConsentAndStart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DimGuardTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                FirewallScreen(
                    uiState = uiState,
                    onToggleMasterFirewall = { shouldEnable ->
                        if (shouldEnable) {
                            beginEnableFirewallFlow()
                        } else {
                            viewModel.disableFirewall()
                        }
                    },
                    onToggleWifiRule = viewModel::toggleWifiRule,
                    onToggleMobileRule = viewModel::toggleMobileRule,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onFilterSelected = viewModel::onFilterSelected,
                    onToggleShowSystemApps = viewModel::setShowSystemApps,
                    onToggleAutoStartOnBoot = viewModel::setAutoStartOnBoot,
                    onAllowAll = viewModel::allowAllApps,
                    onResetRules = viewModel::resetAllRules,
                    onRefreshApps = viewModel::refreshInstalledApps,
                    onRequestBatteryExemption = {
                        BackgroundSettingsHelper.openBatteryOptimizationExemption(this)
                    },
                    onOpenBackgroundSettings = {
                        BackgroundSettingsHelper.openBackgroundAppSettings(this)
                    },
                    onDismissBackgroundCard = viewModel::dismissBackgroundHelperCard,
                    onShowBackgroundCard = viewModel::showBackgroundHelperCardAgain
                )
            }
        }

        handleTileLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTileLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBatteryStatus()
    }

    private fun handleTileLaunchIntent(intent: Intent?) {
        val token = intent?.getStringExtra(EXTRA_TILE_ENABLE_TOKEN) ?: return
        intent.removeExtra(EXTRA_TILE_ENABLE_TOKEN)
        if (FirewallRuntimeState.consumeTileEnableToken(token)) {
            beginEnableFirewallFlow()
        }
    }

    private fun beginEnableFirewallFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        requestVpnConsentAndStart()
    }

    private fun requestVpnConsentAndStart() {
        val consentIntent = VpnService.prepare(this)
        if (consentIntent != null) {
            vpnPermissionLauncher.launch(consentIntent)
        } else {
            viewModel.enableFirewallAfterConsent()
        }
    }

    companion object {
        const val EXTRA_TILE_ENABLE_TOKEN = "com.dimguard.firewall.EXTRA_TILE_ENABLE_TOKEN"
    }
}
