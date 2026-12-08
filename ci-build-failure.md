# CI build failure excerpt

## Kotlin / resource errors
```
```

## Gradle summary
```
```
(no failing tests in 322 result file(s))

## APK verification output
```
OK: setOnlineVoice is in the CleanSweep APK
OK: openScanner is in the CleanSweep APK
OK: CrashLog is in the CleanSweep APK
OK: StatusPillContent is in the CleanSweep APK
OK: showNetworkMeter is in the CleanSweep APK
OK: SecuritySettingsRoutes is in the CleanSweep APK
OK: FindingApp is in the CleanSweep APK
OK: SecurityAiPrompt is in the CleanSweep APK
OK: runSecurityAiAnalysis is in the CleanSweep APK
OK: powerConnected is in the CleanSweep APK
OK: AiRequestPolicy is in the CleanSweep APK
OK: RequestBudget is in the CleanSweep APK
OK: BoundedHttp is in the CleanSweep APK
OK: ProductEvidencePolicy is in the CleanSweep APK
OK: PermissionReviewStore is in the CleanSweep APK
OK: DisplayTime is in the CleanSweep APK
OK: AnswerVoicePreferences is in the CleanSweep APK
OK: FeatureSetupScreen is in the CleanSweep APK
OK: CorePrivacyMigrationPolicy is in the CleanSweep APK
OK: inSilentPlace is in the CleanSweep APK
OK: silentPlaceSlots is in the CleanSweep APK
OK: NO_INTERNET is in the CleanSweep APK
OK: SILENT_PLACE is in the CleanSweep APK
OK: SilentPlaceSlot is in the CleanSweep APK
OK: toggleSilentPlaceDay is in the CleanSweep APK
OK: VoiceNotifier is in the CleanSweep APK
OK: isoDayOfWeek is in the CleanSweep APK
OK: ALL_DAYS is in the CleanSweep APK
OK: SILENT_PLACE_DAY_LABELS is in the CleanSweep APK
OK: CorePrivacyMigration is in the CleanSweep APK
OK: DailyWebsiteUpdateNotice is in the CleanSweep APK
OK: UpdateReminderPolicy is in the CleanSweep APK
OK: StoreUpdateRouter is in the CleanSweep APK
OK: LastUnplugRepo is in the CleanSweep APK
OK: CompactWidgetPolicy is in the CleanSweep APK
OK: CleanSweepDataWidget is in the CleanSweep APK
OK: CleanSweepPhoneWidget is in the CleanSweep APK
OK: LocalReadGate is in the CleanSweep APK
OK: cancelAiReport is in the CleanSweep APK
OK: cancelDeviceIdentification is in the CleanSweep APK
OK: ChargingHonestyPolicy is in the CleanSweep APK
OK: ThermalWarningPolicy is in the CleanSweep APK
OK: AiOutputBudgetPolicy is in the CleanSweep APK
=== removed LM Arena rating feature gate (debug DEX) ===
OK: ArenaRatingPolicy is absent from the CleanSweep APK
OK: ArenaRatings is absent from the CleanSweep APK
OK: ArenaRatingCard is absent from the CleanSweep APK
=== v2.40 retired notification-reader gate (debug AND release) ===
OK: MessageReaderService is absent from both shipped APK variants
OK: LocalMessageTranslator is absent from both shipped APK variants
OK: NotificationReaderPrefs is absent from both shipped APK variants
OK: NotificationReaderScreen is absent from both shipped APK variants
OK: NotificationReadingPolicy is absent from both shipped APK variants
OK: NotificationReaderConfig is absent from both shipped APK variants
PASS: cleaner/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml declares no notification-listener, SMS, Contacts, call-log, Accessibility or device-admin capability.
PASS: no retired reader class inside 2 compiled DEX file(s): cleaner-release.dex, cleaner.dex.
Source/static checks only: not Play Protect approval, not a device installation test and not Google review.
OK: merged CleanSweep manifest and both DEX blobs declare no retired capability
=== v2.41 honest-charging / heat-warning / AI-budget gate (debug AND release) ===
OK: batterySideWatts is in the CleanSweep DEBUG APK
OK: batterySideWatts is in the CleanSweep RELEASE APK
OK: screenNote is in the CleanSweep DEBUG APK
OK: screenNote is in the CleanSweep RELEASE APK
OK: shouldAnnounce is in the CleanSweep DEBUG APK
OK: shouldAnnounce is in the CleanSweep RELEASE APK
OK: effectiveOutputTokens is in the CleanSweep DEBUG APK
OK: effectiveOutputTokens is in the CleanSweep RELEASE APK
OK: checkModel is in the CleanSweep DEBUG APK
OK: checkModel is in the CleanSweep RELEASE APK
=== PulseEQ checks ===
PASS: launcher, podcast and PulseEQ use foreground update checks and browser downloads without installer capabilities
Traceback (most recent call last):
  File "/home/runner/work/RP-Android-Apps/RP-Android-Apps/tools/verify_browser_update_policy.py", line 131, in <module>
    verify_apk(args.apk)
    ~~~~~~~~~~^^^^^^^^^^
  File "/home/runner/work/RP-Android-Apps/RP-Android-Apps/tools/verify_browser_update_policy.py", line 113, in verify_apk
    identity = verify_apk_identity(badging, (ROOT / module / 'build.gradle.kts').read_text())
  File "/home/runner/work/RP-Android-Apps/RP-Android-Apps/tools/verify_browser_update_policy.py", line 90, in verify_apk_identity
    raise ValueError('Actual APK package/version differs from its source configuration')
ValueError: Actual APK package/version differs from its source configuration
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
Setting up libdjvulibre-text (3.5.29-1) ...
Setting up libjxr-tools (1.2~git20170615.f752187-5.3build1) ...
Setting up libdjvulibre21:amd64 (3.5.29-1) ...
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
