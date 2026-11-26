# LAN Battery Monitor

Local-only Android multi-device battery monitor. Each phone advertises itself using UDP multicast and serves its status over HTTP. No cloud backend, account, analytics, or runtime internet dependency is included.

## Requirements
- Android 8.0+ (API 26)
- JDK 17 and Android SDK for local builds
- Devices reachable on the same LAN; router multicast/client-isolation settings affect discovery

## Build
GitHub Actions installs Gradle 8.9 and builds the project:
- Push to `main`: Debug APK artifact
- Push a `v*` tag: signed Release APK and GitHub Release

For local builds with Gradle 8.9 installed: `gradle assembleDebug`.

## Use
1. Install the APK on each Android phone.
2. Connect phones to the same Wi-Fi network or compatible hotspot.
3. Open the app on each phone.
4. Open Settings and set the same long random shared token on every phone (at least 16 characters).
5. Keep both apps open while testing. Discovery uses UDP multicast `224.0.0.167:53317`.
6. Status is requested from `http://<device-ip>:8080/status`.

## Privacy and limitations
No cloud sync, account, analytics, or telemetry. SSID availability depends on Android version, permissions, location settings, and manufacturer behavior. Battery temperature may be unavailable.

This is a V1 source starter, not a security-hardened production release:
- Shared token is entered manually; QR pairing and per-peer tokens are not implemented.
- HTTP is unencrypted. The token is only a basic LAN access gate and can be observed by someone sniffing traffic. Use only on a trusted private LAN. A production build should add TLS with certificate pinning or authenticated encryption.
- Monitoring runs while the app Activity is alive; persistent foreground monitoring is not implemented yet.
- Some routers/hotspots block multicast or client-to-client traffic.
- IP selection is best-effort on devices with multiple network interfaces.

## Troubleshooting
- Put both phones on the same subnet.
- Disable AP/client isolation on a trusted router.
- Ensure UDP multicast is not blocked.
- Keep both apps in foreground for initial testing.
- Confirm the same token on all phones.
- Try a different router if a hotspot filters multicast.
