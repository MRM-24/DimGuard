package com.dimguard.firewall.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dimguard.firewall.model.FirewallPreferences
import com.dimguard.firewall.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

private val Context.firewallDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dimguard_firewall_prefs"
)

class FirewallRepository(private val context: Context) {

    private object Keys {
        val FIREWALL_ENABLED = booleanPreferencesKey("firewall_enabled")
        val BLOCKED_WIFI = stringSetPreferencesKey("blocked_wifi_packages")
        val BLOCKED_MOBILE = stringSetPreferencesKey("blocked_mobile_packages")
        val SHOW_SYSTEM_APPS = booleanPreferencesKey("show_system_apps")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val BACKGROUND_CARD_DISMISSED = booleanPreferencesKey("background_card_dismissed")
    }

    val preferencesFlow: Flow<FirewallPreferences> = context.firewallDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            FirewallPreferences(
                firewallEnabled = prefs[Keys.FIREWALL_ENABLED] ?: false,
                blockedWifi = prefs[Keys.BLOCKED_WIFI] ?: emptySet(),
                blockedMobile = prefs[Keys.BLOCKED_MOBILE] ?: emptySet(),
                showSystemApps = prefs[Keys.SHOW_SYSTEM_APPS] ?: false,
                autoStartOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: true,
                backgroundCardDismissed = prefs[Keys.BACKGROUND_CARD_DISMISSED] ?: false
            )
        }

    suspend fun setFirewallEnabled(enabled: Boolean) {
        context.firewallDataStore.edit { prefs ->
            prefs[Keys.FIREWALL_ENABLED] = enabled
        }
    }

    suspend fun toggleWifiBlock(packageName: String) {
        context.firewallDataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_WIFI].orEmpty().toMutableSet()
            if (!current.add(packageName)) {
                current.remove(packageName)
            }
            prefs[Keys.BLOCKED_WIFI] = current
        }
    }

    suspend fun toggleMobileBlock(packageName: String) {
        context.firewallDataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_MOBILE].orEmpty().toMutableSet()
            if (!current.add(packageName)) {
                current.remove(packageName)
            }
            prefs[Keys.BLOCKED_MOBILE] = current
        }
    }

    suspend fun allowAll() {
        context.firewallDataStore.edit { prefs ->
            prefs[Keys.BLOCKED_WIFI] = emptySet()
            prefs[Keys.BLOCKED_MOBILE] = emptySet()
        }
    }

    suspend fun resetAllRules() {
        context.firewallDataStore.edit { prefs ->
            prefs[Keys.BLOCKED_WIFI] = emptySet()
            prefs[Keys.BLOCKED_MOBILE] = emptySet()
            prefs[Keys.SHOW_SYSTEM_APPS] = false
            prefs[Keys.AUTO_START_ON_BOOT] = true
            prefs[Keys.BACKGROUND_CARD_DISMISSED] = false
        }
    }

    suspend fun setShowSystemApps(show: Boolean) {
        context.firewallDataStore.edit { prefs ->
            prefs[Keys.SHOW_SYSTEM_APPS] = show
        }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.firewallDataStore.edit { prefs ->
            prefs[Keys.AUTO_START_ON_BOOT] = enabled
        }
    }

    suspend fun setBackgroundCardDismissed(dismissed: Boolean) {
        context.firewallDataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_CARD_DISMISSED] = dismissed
        }
    }

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPackage = context.packageName

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherPackages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }.mapNotNullTo(HashSet()) { it.activityInfo?.packageName }

        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        }

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if (pkgInfo.packageName == selfPackage) return@mapNotNull null

            val requestsInternet = pkgInfo.requestedPermissions
                ?.contains(Manifest.permission.INTERNET) == true
            val hasLauncher = pkgInfo.packageName in launcherPackages

            if (!requestsInternet && !hasLauncher) return@mapNotNull null

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val label = pm.getApplicationLabel(appInfo).toString().ifBlank { pkgInfo.packageName }

            InstalledApp(
                packageName = pkgInfo.packageName,
                label = label,
                isSystemApp = isSystem,
                uid = appInfo.uid
            )
        }.sortedWith(compareBy<InstalledApp> { it.searchLabelLower }.thenBy { it.searchPackageLower })
    }
}
