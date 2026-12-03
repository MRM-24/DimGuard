package com.dimguard.firewall.model

import androidx.compose.runtime.Immutable

enum class ActiveNetworkType(val displayLabel: String) {
    WIFI("Wi-Fi"),
    MOBILE("Mobile Data"),
    NONE("Offline")
}

enum class AppFilter(val label: String) {
    ALL("All"),
    BLOCKED("Blocked"),
    USER("User Apps"),
    SYSTEM("System Apps")
}

@Immutable
data class InstalledApp(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val uid: Int,
    val searchLabelLower: String = label.lowercase(),
    val searchPackageLower: String = packageName.lowercase()
)

@Immutable
data class FirewallPreferences(
    val firewallEnabled: Boolean = false,
    val blockedWifi: Set<String> = emptySet(),
    val blockedMobile: Set<String> = emptySet(),
    val showSystemApps: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val backgroundCardDismissed: Boolean = false
)
