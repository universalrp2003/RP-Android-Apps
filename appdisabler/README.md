# System App Disabler (சிஸ்டம் செயலி முடக்கி)

[Download 0.5.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/system-app-disabler-v0.5.6) · package `com.universalrp.appdisabler` · version code 12 · Android 8.0+

Use the separately installed [Shizuku](https://shizuku.rikka.app/guide/setup/) to request that Android disable selected packages, without uninstalling them. The device may refuse; the app may attempt suspension instead. A suspended app may still run. Shizuku may need to be started again after reboot.

Apps missing from the UAD database are **Unlisted**, not automatically safe. The optional Google and Google AI links send the app name and package to Google. AI answers can be wrong; research and decide yourself.

## Safety and recovery

Ratings—including Safe—are not safety guarantees. Android Accessibility Suite, for example, provides TalkBack and other accessibility features. The app retains critical-package, bootloop-warning, active-keyboard and enabled-accessibility-service protections, but these cannot cover every dependency or device. Do not disable essential packages. Enable attempts recovery, but recovery can fail; immediate-reboot persistence is not established.

Disabled and suspended states may overlap. Unknown suspension state and stale local records are possible. Counts and process observations are not guarantees that an app cannot run. Android and manufacturer restrictions vary.

## Verification

The exact signed 0.5.6 candidate passed CI unit tests and lint, a same-signer in-place upgrade over public 0.5.1, and TV focus tests on a disposable emulator. The owner installed these exact bytes on one physical phone, confirmed that About shows 0.5.6 and that the Apps screen opens without the removed Compare/Plan panels, and approved publication; the installed APK hash was not independently measured on the device. Earlier 0.3.0 testing on one Redmi 13 5G covered a disposable user-app disable, delayed restart, Enable and another delayed restart; those earlier checks do not establish behavior for the current release, immediate-reboot persistence, system-package behavior or broad OEM compatibility. Experimental synchronous-write research is debug-only and not part of the release.

APK SHA-256: `7129bd2b7d65f5ac3e625836e69bbcc629a89e133fc4193a6f473cf9540f3910`. A checksum identifies bytes, not safety. Update in place if Android accepts the signature; do not uninstall or clear app data to force an update. Do not bypass device security warnings.

## Changes in 0.5.6

The Compare and Plan panels are removed: the two buttons at the top of the Apps screen, their dialogs, the baseline snapshot store and the per-row "+ Plan" toggle are gone. The Apps screen now opens straight on the Shizuku status row, counts and filters, and no saved baseline record is kept any more. Nothing else changes: disable and enable, suspension reporting, running-process indicators, search, filters, the colour legend and the read-only daily update check behave as in 0.5.5. The older bilingual camera/photo and recovery guidance remains, but no rating or package list guarantees safety. System apps can be essential: change one package at a time and keep independent backups. No app is disabled automatically.
