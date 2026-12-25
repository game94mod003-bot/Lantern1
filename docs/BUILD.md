# Build guide

## CI

GitHub Actions uses JDK 17 and Gradle 8.7, then runs `clean testDebugUnitTest assembleDebug assembleRelease`. Artifacts are uploaded as `LixNet-Universal-APK`.

## Local

Requires JDK 17+ and Gradle 8.7. Run `./scripts/build-local.sh` from the repository root.

## Signing

Without signing secrets, release APK is signed with the debug key. For repeatable production updates, configure the release-signing secrets described in README.md (or legacy `KS_BASE64` and `KS_PASS`) and never rotate the keystore between releases.
