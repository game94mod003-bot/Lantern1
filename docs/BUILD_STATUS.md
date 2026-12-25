# Build status

- Source tree checks: see `scripts/verify_project.py`.
- Full Gradle APK build is done by GitHub Actions (JDK 17, the pinned Lantern engine, then `assembleRelease`).
- This packaging environment does not include the Android SDK, so the APK itself is not produced here.
- Install `LixNet-arm64-release.apk` from the Actions artifact on a normal phone.
