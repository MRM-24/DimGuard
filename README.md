# DimGuard

Universal, no-root local Android firewall built with Kotlin, Jetpack Compose, and Material 3.

## Highlights

- **Local-only blocklist VPN**: Routes only blocked apps into a local TUN packet sink using `VpnService.Builder.addAllowedApplication`. Allowed apps bypass the VPN completely with zero speed loss or extra battery drain.
- **Zero internet permission**: DimGuard does not declare `android.permission.INTERNET`, uses zero remote servers, and collects zero analytics.
- **Separate Wi-Fi & Mobile Data rules**: Automatically detects Wi-Fi / Cellular switches via `ConnectivityManager.NetworkCallback` and rebuilds active rules in real time.
- **Universal background resilience**: Runs as an Android 14+ `specialUse` foreground service with boot auto-start, battery optimization exemption helper, universal OEM App Launch / Background settings shortcut, and a Quick Settings tile.
- **Universal APK**: Targets Android 14+ (`compileSdk 35`, `targetSdk 34`, `minSdk 26`) for all Android devices.

## Cloud Build via GitHub Actions

1. Push this repository to GitHub on the `main` branch.
2. Open the **Actions** tab and run **Build DimGuard APK** (or let it trigger automatically on push).
3. Download `DimGuard-debug-apk` from the workflow run artifacts and install it on your Android device.

### Optional Signed Release APK

Add these four repository secrets in **Settings → Secrets and variables → Actions** to automatically produce a minified, signed Release APK alongside the Debug APK:

- `KEYSTORE_BASE64`: Base64-encoded JKS keystore (`base64 -w 0 release.jks`)
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Signing key alias
- `KEY_PASSWORD`: Signing key password
