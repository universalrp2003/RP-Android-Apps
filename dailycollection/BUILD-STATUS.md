# Daily Collection candidate validation

- New app source: version 1.0 / code 1, not published.
- Python checks: 12 passed locally (identity/resources/guide, daily schedule and 80-column source contracts, authenticated sample decryption/date/balance checks). These are not JVM or device tests.
- Android build / JVM tests attempted with `./gradlew :dailycollection:testDebugUnitTest :dailycollection:assembleDebug`.
- Blocked before Gradle startup: this workspace has no Java installation or JAVA_HOME. Android compilation, instrumentation, APK signing, installation and phone behavior are **not verified**.
- Weekly Money source and public release/catalog assets remain unchanged.
