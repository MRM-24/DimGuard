package com.dimguard.firewall.service

import com.dimguard.firewall.model.ActiveNetworkType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RuntimeSnapshot(
    val isRunning: Boolean = false,
    val activeNetwork: ActiveNetworkType = ActiveNetworkType.NONE,
    val activeBlockedCount: Int = 0
)

object FirewallRuntimeState {
    private val _snapshot = MutableStateFlow(RuntimeSnapshot())
    val snapshot: StateFlow<RuntimeSnapshot> = _snapshot.asStateFlow()

    fun update(
        isRunning: Boolean,
        activeNetwork: ActiveNetworkType,
        activeBlockedCount: Int
    ) {
        _snapshot.value = RuntimeSnapshot(
            isRunning = isRunning,
            activeNetwork = activeNetwork,
            activeBlockedCount = activeBlockedCount
        )
    }

    fun markStopped(activeNetwork: ActiveNetworkType) {
        _snapshot.value = RuntimeSnapshot(
            isRunning = false,
            activeNetwork = activeNetwork,
            activeBlockedCount = 0
        )
    }
}
