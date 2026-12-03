# Keep Android system-instantiated components
-keep class com.dimguard.firewall.DimGuardApp { *; }
-keep class com.dimguard.firewall.MainActivity { *; }
-keep class com.dimguard.firewall.service.DimGuardVpnService { *; }
-keep class com.dimguard.firewall.service.DimGuardTileService { *; }
-keep class com.dimguard.firewall.receiver.BootReceiver { *; }

# Keep Kotlin Coroutines internal fields used by atomic updaters
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
