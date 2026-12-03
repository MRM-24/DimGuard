package com.dimguard.firewall.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dimguard.firewall.DimGuardApp
import com.dimguard.firewall.model.ActiveNetworkType
import com.dimguard.firewall.model.AppFilter
import com.dimguard.firewall.model.FirewallPreferences
import com.dimguard.firewall.model.InstalledApp
import com.dimguard.firewall.service.DimGuardVpnService
import com.dimguard.firewall.service.FirewallRuntimeState
import com.dimguard.firewall.util.BackgroundSettingsHelper
import com.dimguard.firewall.util.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppRuleRowItem(
    val app: InstalledApp,
    val blockWifi: Boolean,
    val blockMobile: Boolean
) {
    val isAnyBlocked: Boolean get() = blockWifi || blockMobile
}

data class FirewallUiState(
    val isLoading: Boolean = true,
    val firewallEnabled: Boolean = false,
    val isVpnRunning: Boolean = false,
    val activeNetwork: ActiveNetworkType = ActiveNetworkType.NONE,
    val activeNetworkBlockedCount: Int = 0,
    val totalAppsWithRulesCount: Int = 0,
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val showSystemApps: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val isBatteryExempt: Boolean = true,
    val showBackgroundHelperCard: Boolean = false,
    val visibleApps: List<AppRuleRowItem> = emptyList()
)

class FirewallViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = (application as DimGuardApp).repository

    private val installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val isLoading = MutableStateFlow(true)
    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(AppFilter.ALL)
    private val isBatteryExempt = MutableStateFlow(
        BackgroundSettingsHelper.isIgnoringBatteryOptimizations(appContext)
    )

    private val activeNetworkFlow = NetworkMonitor.observeActiveNetwork(appContext)

    private data class CoreInputs(
        val apps: List<InstalledApp>,
        val loading: Boolean,
        val prefs: FirewallPreferences,
        val network: ActiveNetworkType,
        val runtimeRunning: Boolean
    )

    private val coreInputsFlow = combine(
        installedApps,
        isLoading,
        repository.preferencesFlow,
        activeNetworkFlow,
        FirewallRuntimeState.snapshot
    ) { apps, loading, prefs, network, snapshot ->
        CoreInputs(
            apps = apps,
            loading = loading,
            prefs = prefs,
            network = network,
            runtimeRunning = snapshot.isRunning
        )
    }

    val uiState: StateFlow<FirewallUiState> = combine(
        coreInputsFlow,
        searchQuery,
        selectedFilter,
        isBatteryExempt
    ) { core, query, filter, batteryExempt ->
        val prefs = core.prefs
        val normalizedQuery = query.trim().lowercase()

        val rows = core.apps.map { app ->
            AppRuleRowItem(
                app = app,
                blockWifi = app.packageName in prefs.blockedWifi,
                blockMobile = app.packageName in prefs.blockedMobile
            )
        }

        val installedPkgSet = core.apps.asSequence().map { it.packageName }.toHashSet()
        val activeBlockedCount = when (core.network) {
            ActiveNetworkType.WIFI -> prefs.blockedWifi.count { it in installedPkgSet }
            ActiveNetworkType.MOBILE -> prefs.blockedMobile.count { it in installedPkgSet }
            ActiveNetworkType.NONE -> 0
        }
        val totalRulesCount = (prefs.blockedWifi + prefs.blockedMobile).count { it in installedPkgSet }

        val filtered = rows.filter { item ->
            val systemVisibilityPass = when (filter) {
                AppFilter.SYSTEM -> item.app.isSystemApp
                AppFilter.USER -> !item.app.isSystemApp
                AppFilter.BLOCKED -> item.isAnyBlocked && (prefs.showSystemApps || !item.app.isSystemApp)
                AppFilter.ALL -> prefs.showSystemApps || !item.app.isSystemApp
            }

            if (!systemVisibilityPass) return@filter false

            if (normalizedQuery.isEmpty()) {
                true
            } else {
                item.app.label.lowercase().contains(normalizedQuery) ||
                    item.app.packageName.lowercase().contains(normalizedQuery)
            }
        }

        FirewallUiState(
            isLoading = core.loading,
            firewallEnabled = prefs.firewallEnabled,
            isVpnRunning = core.runtimeRunning,
            activeNetwork = core.network,
            activeNetworkBlockedCount = activeBlockedCount,
            totalAppsWithRulesCount = totalRulesCount,
            searchQuery = query,
            selectedFilter = filter,
            showSystemApps = prefs.showSystemApps,
            autoStartOnBoot = prefs.autoStartOnBoot,
            isBatteryExempt = batteryExempt,
            showBackgroundHelperCard = !batteryExempt && !prefs.backgroundCardDismissed,
            visibleApps = filtered
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FirewallUiState()
    )

    init {
        refreshInstalledApps()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            isLoading.value = true
            installedApps.value = repository.loadInstalledApps()
            isLoading.value = false
        }
    }

    fun refreshBatteryStatus() {
        isBatteryExempt.value = BackgroundSettingsHelper.isIgnoringBatteryOptimizations(appContext)
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(filter: AppFilter) {
        selectedFilter.value = filter
        if (filter == AppFilter.SYSTEM && !uiState.value.showSystemApps) {
            viewModelScope.launch { repository.setShowSystemApps(true) }
        }
    }

    fun setShowSystemApps(show: Boolean) {
        viewModelScope.launch {
            repository.setShowSystemApps(show)
            if (!show && selectedFilter.value == AppFilter.SYSTEM) {
                selectedFilter.value = AppFilter.ALL
            }
        }
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoStartOnBoot(enabled)
        }
    }

    fun dismissBackgroundHelperCard() {
        viewModelScope.launch {
            repository.setBackgroundCardDismissed(true)
        }
    }

    fun showBackgroundHelperCardAgain() {
        viewModelScope.launch {
            repository.setBackgroundCardDismissed(false)
            refreshBatteryStatus()
        }
    }

    fun enableFirewallAfterConsent() {
        viewModelScope.launch {
            repository.setFirewallEnabled(true)
            DimGuardVpnService.start(appContext)
        }
    }

    fun disableFirewall() {
        viewModelScope.launch {
            repository.setFirewallEnabled(false)
            DimGuardVpnService.stop(appContext)
        }
    }

    fun toggleWifiRule(packageName: String) {
        viewModelScope.launch {
            repository.toggleWifiBlock(packageName)
        }
    }

    fun toggleMobileRule(packageName: String) {
        viewModelScope.launch {
            repository.toggleMobileBlock(packageName)
        }
    }

    fun allowAllApps() {
        viewModelScope.launch {
            repository.allowAll()
        }
    }

    fun resetAllRules() {
        viewModelScope.launch {
            repository.resetAllRules()
            selectedFilter.value = AppFilter.ALL
            searchQuery.value = ""
        }
    }
}
