# Build status at packaging time

- Source tree and required-file checks: passed.
- Android manifest and resource XML parsing: passed.
- Traffic formatter standalone Java compile and smoke tests: passed.
- MainActivity Java syntax parsing: no syntax diagnostics were reported; full compilation was not possible because this environment has no Android SDK or `android.jar`.
- Gradle build / APK generation: not run because Gradle and the Android SDK are not installed in the current container.
- Android device / emulator tests: not run.

The GitHub Actions workflow is configured to perform the actual Android build on an Ubuntu runner with JDK 17 and Gradle 8.7. Do not treat the APK as tested until that workflow completes successfully.
