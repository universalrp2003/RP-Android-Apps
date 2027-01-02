# RP Astrology Desktop — Phase 1 candidate

This JVM module is a candidate desktop front end for RP Astrology. It does not
change the Android application, its `0.8.27` / `54` identity, or its NDK build.

## Run from the repository

```bash
./gradlew :rpastrology-desktop:run
```

The Gradle native task configures CMake against the host JDK and builds the
same Swiss Ephemeris C sources as Android. On Linux the output is
`libswisseph.so`; on Windows it is `swisseph_jni.dll`. The desktop loader uses
that file directly, while Android continues to load `swisseph_jni` from the APK's native library directory.

The window includes English/Tamil and light/dark controls, birth details and
extended place search, a Live RP Now card, and a native birth-horoscope summary.
The ephemeris files and `places_extended.tsv` are read from the same bundled
assets as Android and extracted to the JVM temporary cache on startup.

## Verification and portable candidates

```bash
./gradlew :rpastrology-desktop:test :rpastrology-desktop:installDist
```

The tests run the Android reference vectors through JNI on the host and render
English and Tamil PNGs without opening a window. `.github/workflows/rpastrology-desktop.yml` runs this check on Windows and Linux and packages
`RP-Astrology-Desktop-windows-x64.zip` and
`RP-Astrology-Desktop-linux-x64.tar.gz` as workflow artifacts only. These are
candidates, not GitHub Releases, and no store catalog is changed.

Noto Sans Tamil is bundled under the SIL Open Font License; see
`src/main/resources/fonts/OFL.txt`.
