# LixNet — An Abulix Project

LixNet is a Persian-first Android **network status and data-usage dashboard**. This repository intentionally does not implement a VPN tunnel or proxy. It displays the device-wide counters exposed by Android and reports connectivity changes while the application is open.

## Features

- Persian RTL interface, dark theme and lightweight animated network indicator.
- Optional one-time introduction to the Abulix Telegram channel (`https://t.me/Abulixpanel`). No membership check is performed and joining is not required.
- Optional reminder every five application launches.
- Device-wide RX/TX monitoring while the in-app monitor is active.
- Simple Persian explanations for download and upload.
- Network type and Android's validated-network state.
- Notifications for network loss/restoration while the app is open and notifications are permitted.
- Android 10+ (API 29+) baseline.
- GitHub Actions builds debug and release APKs.

## Important data semantics

`TrafficStats.getTotalRxBytes()` and `getTotalTxBytes()` are Android device-wide counters, not VPN counters and not per-app counters. LixNet calculates the difference only while its monitor is running. It does not collect browsing history, visited domains, packets, or destinations. Statistics are stored locally in app preferences.

This app is not a VPN, does not create an Android `VpnService`, does not route traffic through a tunnel, and does not change the device's network path.

## Build configuration

The project uses the supplied reference build baseline where applicable:

- Android Gradle Plugin: 8.6.1
- Gradle: 8.7
- JDK: 17
- compileSdk: 35
- minSdk: 29 (Android 10)
- targetSdk: 35
- Java: 17

The APK is a single universal package because the project contains no ABI-specific native libraries. It can run on Android 10+ devices with a supported Android CPU ABI.

## Build with GitHub Actions

1. Create a GitHub repository and upload all files from this directory.
2. Push to `main` or run **Actions → LixNet Android Build → Run workflow**.
3. Open the completed workflow run and download the `LixNet-Universal-APK` artifact.
4. The artifact includes debug and release APKs plus SHA-256 checksums.
5. Push a tag such as `v1.0.0` to create a GitHub Release.

The release workflow uses the debug signing key when no signing secrets are configured. Such an APK is a preview build and must not be used as a production signing identity. For stable updates, configure these repository secrets:

- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

For the naming convention in the supplied reference ZIP, the workflow also accepts `KS_BASE64` and `KS_PASS` (alias `abulix`).

Keep the same private keystore for every published version. Never commit the keystore to the repository.

## Local build

Install JDK 17 and Gradle 8.7, then run:

```bash
./scripts/build-local.sh
```

## Project identity

- App: LixNet
- Package: `com.abulix.lixnet`
- Brand: An Abulix Project
- Channel: https://t.me/Abulixpanel

## License

The source files authored for this LixNet network dashboard are provided under the MIT License. Third-party Android platform APIs are provided by the Android SDK and remain subject to their own terms.
