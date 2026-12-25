# Build guide

## CI

GitHub Actions uses JDK 17 and Gradle, builds `liblantern.aar`, then runs `testArm64DebugUnitTest assembleRelease`. Release APKs are uploaded as `LixNet-arm64-release.apk` and `LixNet-armv7-release.apk`.

## Local

Requires JDK 17+ and Gradle 8.7+. Run `./scripts/build-local.sh` from the repository root. The script expects the Android SDK and a built `app/libs/liblantern.aar`.

## Signing

Without signing secrets, release APK is signed with the debug key. For repeatable production updates, configure the release-signing secrets described in the workflow and never rotate the keystore between releases.
