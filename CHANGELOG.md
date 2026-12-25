# Changelog

## 2.1.0
- Connection follows the official Lantern order: setup Radiance, then `Mobile.startVPN()`. A working tunnel is no longer torn down when a Google reachability check fails.
- If the system rejects the `systemExempted` foreground type, the service falls back to `specialUse`.
- Interface uses the Vazirmatn font and a single settings menu instead of a stack of plain buttons.
- Release APKs are split by CPU (arm64 and armv7) and native libraries are compressed, so each download is much smaller than the old universal package.

## 2.0.1
- Fixed the GitHub build: `app/libs` is created before copying `liblantern.aar` (git does not keep the empty directory, so `cp` failed with "Not a directory").
- The same step now publishes `ANDROID_HOME` for Gradle and installs platform 36 if it is missing.
- Calmer ink-and-brass home screen: power ring, quieter controls, tunnel stats kept separate from device-wide monitoring.

## 2.0
- Real VPN service on the Lantern engine; tunnel-only statistics; notification with disconnect.
