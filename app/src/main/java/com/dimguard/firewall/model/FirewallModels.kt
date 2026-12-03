package com.dimguard.firewall.model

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

data class InstalledApp(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val uid: Int
)

data class FirewallPreferences(
    val firewallEnabled: Boolean = false,
    val blockedWifi: Set<String> = emptySet(),
    val blockedMobile: Set<String> = emptySet(),
    val showSystemApps: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val backgroundCardDismissed: Boolean = false
)
