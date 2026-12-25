# Changelog

## 2.0.1
- Fixed the GitHub build: `app/libs` is created before copying `liblantern.aar` (git does not keep the empty directory, so `cp` failed with "Not a directory").
- The same step now publishes `ANDROID_HOME` for Gradle and installs platform 36 if it is missing.
- Calmer ink-and-brass home screen: power ring, quieter controls, tunnel stats kept separate from device-wide monitoring.

## 2.0
- Real VPN service on the Lantern engine; tunnel-only statistics; notification with disconnect.
