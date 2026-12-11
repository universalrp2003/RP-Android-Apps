# CI build failure excerpt

## Kotlin / resource errors
```
```

## Gradle summary
```
```
(no failing tests in 326 result file(s))

## APK verification output
```
Source: 92c770e489482542454479ff1e379f33efa96f43
File: equalizer-debug.apk
Bytes: 17801792
SHA-256: fae692118a82f728ef0ca90f9481372d0614706b2e964b7cd3a07a33f205ad0e
Candidate only; not a published release or a Play Protect assessment.

PASS: actual APK equalizer-debug.apk has no package-install permission or update APK provider
OK: PulseEQ has read-only update-check network access and no package-install/update-provider capability
OK: the background equalizer service is declared
android:name="com.universalrp.pulseeq.service.EqService"
OK: PeakingBiquad is in the equalizer APK
OK: EqEngine is in the equalizer APK
OK: SessionEffectReceiver is in the equalizer APK
OK: Bands is in the equalizer APK
=== Ramesh Radio checks ===
OK: INTERNET permission present (streaming)
OK: foreground media playback permission declared
OK: local audio permission declared
OK: the Media3 playback service is declared
OK: no Accessibility service
Permissions in the merged manifest:
android.permission.ACCESS_NETWORK_STATE
android.permission.BLUETOOTH_PRIVILEGED
android.permission.DUMP
android.permission.FOREGROUND_SERVICE
android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK
android.permission.FOREGROUND_SERVICE_SPECIAL_USE
android.permission.INTERNET
android.permission.MODIFY_AUDIO_SETTINGS
android.permission.POST_NOTIFICATIONS
android.permission.READ_EXTERNAL_STORAGE
android.permission.READ_MEDIA_AUDIO
android.permission.WAKE_LOCK
android:permission=
OK: the home-screen widget receiver is declared in the manifest
OK: the தமிழ் menu label is inside the radio APK
OK: the widget info is packaged in the APK
OK: PlaybackService is in the Ramesh Radio APK
OK: AudioFx is in the Ramesh Radio APK
OK: EqPresets is in the Ramesh Radio APK
OK: StationRepository is in the Ramesh Radio APK
OK: MainViewModel is in the Ramesh Radio APK
OK: DirectoryClient is in the Ramesh Radio APK
OK: RadioWidgetProvider is in the Ramesh Radio APK
OK: the station seed list is packaged (319325 bytes)
seed list OK: 616 stations (336 Tamil, 170 news, 536 verified)
OK: seed list parsed and contains Tamil + news stations
=== RP VOCAL REMOVER STUDIO checks (debug and signed release) ===
OK: Vocal Remover declares android.permission.INTERNET
OK: Vocal Remover declares android.permission.FOREGROUND_SERVICE
OK: Vocal Remover declares android.permission.FOREGROUND_SERVICE_DATA_SYNC
OK: Vocal Remover declares android.permission.FOREGROUND_SERVICE_MEDIA_PROCESSING
OK: Vocal Remover declares android.permission.WAKE_LOCK
OK: ProcessingQueue is present in vocal-remover-debug.dex
OK: ProcessingPolicy is present in vocal-remover-debug.dex
OK: ChunkedSeparationProcessor is present in vocal-remover-debug.dex
OK: WavPlaybackController is present in vocal-remover-debug.dex
OK: ModelRepository is present in vocal-remover-debug.dex
OK: DeviceMonitor is present in vocal-remover-debug.dex
OK: SeparationService is present in vocal-remover-debug.dex
OK: AppUpdates is present in vocal-remover-debug.dex
OK: AppLanguage is present in vocal-remover-debug.dex
OK: PcmWavToMp3Encoder is present in vocal-remover-debug.dex
OK: ProcessingQueue is present in vocal-remover-release.dex
OK: ProcessingPolicy is present in vocal-remover-release.dex
OK: ChunkedSeparationProcessor is present in vocal-remover-release.dex
OK: WavPlaybackController is present in vocal-remover-release.dex
OK: ModelRepository is present in vocal-remover-release.dex
OK: DeviceMonitor is present in vocal-remover-release.dex
OK: SeparationService is present in vocal-remover-release.dex
OK: AppUpdates is present in vocal-remover-release.dex
OK: AppLanguage is present in vocal-remover-release.dex
OK: PcmWavToMp3Encoder is present in vocal-remover-release.dex
OK: Vocal Remover ships standalone signed bytes, local-processing runtime, and Store/browser handoff
=== Store listing inventory (warnings) ===
cleaner: locales=[en-US ta-IN ] screenshots=16 icon=2 featureGraphic=2
equalizer: locales=[en-US ] screenshots=0 icon=1 featureGraphic=1
WARN: equalizer has fewer than 2 phone screenshots - the store page will show no gallery
radio: locales=[en-US ta-IN ] screenshots=8 icon=2 featureGraphic=2
ALL CHECKS PASSED
```

## Store artwork step
```
Setting up fonts-noto-mono (20201225-2build1) ...
Setting up libwmflite-0.2-7:amd64 (0.2.14-1) ...
Setting up libijs-0.35:amd64 (0.35-16) ...
Setting up libgs-common (10.06.0~dfsg-3ubuntu1.2) ...
Setting up libnetpbm11t64:amd64 (2:11.10.02-1build1) ...
Setting up poppler-data (0.4.12-1build1) ...
Setting up libjxr0t64:amd64 (1.2~git20170615.f752187-5.3build1) ...
Setting up libjbig2dec0:amd64 (0.20-1ubuntu0.26.04.1) ...
Setting up xfonts-encodings (1:1.0.5-0ubuntu3) ...
Setting up libopenexr-3-1-30:amd64 (3.1.13-2build1) ...
Setting up libidn12:amd64 (1.43-2ubuntu0.26.04.1) ...
Setting up netpbm (2:11.10.02-1build1) ...
Setting up imagemagick (8:7.1.2.18+dfsg1-1) ...
Setting up fonts-droid-fallback (1:8.1.0r7-1~1.gbp36536bbuild1) ...
Setting up libpaper2:amd64 (2.2.5-0.3maysync1) ...
Setting up libdjvulibre-text (3.5.29-1ubuntu0.1) ...
Setting up libjxr-tools (1.2~git20170615.f752187-5.3build1) ...
Setting up libdjvulibre21:amd64 (3.5.29-1ubuntu0.1) ...
Setting up libpaper-utils (2.2.5-0.3maysync1) ...
Setting up xfonts-utils (1:7.7+7build1) ...
Setting up libmagickcore-7.q16-10-extra:amd64 (8:7.1.2.18+dfsg1-1) ...
Setting up fonts-urw-base35 (20200910-8build1) ...
Setting up libgs10-common (10.06.0~dfsg-3ubuntu1.2) ...
Setting up libgs10:amd64 (10.06.0~dfsg-3ubuntu1.2) ...
Setting up ghostscript (10.06.0~dfsg-3ubuntu1.2) ...
Processing triggers for fontconfig (2.17.1-3ubuntu1) ...
Processing triggers for hicolor-icon-theme (0.18-2build1) ...
Processing triggers for libc-bin (2.43-2ubuntu2.7) ...
Processing triggers for man-db (2.13.1-1build1) ...
Not building database; man-db/auto-update is not 'true'.

Running kernel seems to be up-to-date.

Restarting services...

Service restarts being deferred:
 systemctl restart hosted-compute-agent.service

No containers need to be restarted.

No user sessions are running outdated binaries.

No VM guests are running outdated hypervisor (qemu) binaries on this host.
ImageMagick installed
fonts: title='DejaVu-Sans-Bold' body='DejaVu-Sans'
wrote cleaner/fastlane/metadata/android/en-US/images/featureGraphic.png
wrote cleaner/fastlane/metadata/android/ta-IN/images/featureGraphic.png
wrote radio/fastlane/metadata/android/en-US/images/featureGraphic.png
wrote radio/fastlane/metadata/android/ta-IN/images/featureGraphic.png
wrote equalizer/fastlane/metadata/android/en-US/images/featureGraphic.png
wrote tvguard/fastlane/metadata/android/en-US/images/featureGraphic.png
wrote tvguard/fastlane/metadata/android/ta-IN/images/featureGraphic.png

cleaner/fastlane/metadata/android/en-US/images/featureGraphic.png        1024x500
cleaner/fastlane/metadata/android/ta-IN/images/featureGraphic.png        1024x500
equalizer/fastlane/metadata/android/en-US/images/featureGraphic.png      1024x500
radio/fastlane/metadata/android/en-US/images/featureGraphic.png          1024x500
radio/fastlane/metadata/android/ta-IN/images/featureGraphic.png          1024x500
tvguard/fastlane/metadata/android/en-US/images/featureGraphic.png        1024x500
tvguard/fastlane/metadata/android/ta-IN/images/featureGraphic.png        1024x500
```

## Release publication step
```
Publication layout: destination=universalrp2003/RP-Android-Apps source=universalrp2003/RP-Android-Apps same_repo=true
OK: publishing to this repository with the workflow token (no cross-repository secret).
OK: release publication is enabled: this job's workflow token carries contents: write.
A newer branch source exists; refusing stale-candidate publication.
```
