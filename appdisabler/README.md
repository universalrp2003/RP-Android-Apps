# System App Disabler (சிஸ்டம் செயலி முடக்கி)

[Download 0.6.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/system-app-disabler-v0.6.0) · package `com.universalrp.appdisabler` · version code 13 · Android 8.0+

Use the separately installed [Shizuku](https://shizuku.rikka.app/guide/setup/) to request that Android disable selected packages, without uninstalling them. The device may refuse; the app may attempt suspension instead. A suspended app may still run. Shizuku may need to be started again after reboot.

Apps missing from the UAD database are **Unlisted**, not automatically safe. The optional Google and Google AI links send the app name and package to Google. AI answers can be wrong; research and decide yourself.

## Safety and recovery

Ratings—including Safe—are not safety guarantees. Android Accessibility Suite, for example, provides TalkBack and other accessibility features. The app retains critical-package, bootloop-warning, active-keyboard and enabled-accessibility-service protections, but these cannot cover every dependency or device. Do not disable essential packages. Enable attempts recovery, but recovery can fail; immediate-reboot persistence is not established.

Disabled and suspended states may overlap. Unknown suspension state and stale local records are possible. Counts and process observations are not guarantees that an app cannot run. Android and manufacturer restrictions vary.

## Verification

The exact signed 0.6.0 candidate passed CI unit tests and lint, a same-signer in-place upgrade over public 0.5.6, and TV focus tests on a disposable emulator. No physical-device test of this candidate was made before publication; the installed APK hash was not independently measured on any device. Earlier 0.3.0 testing on one Redmi 13 5G covered a disposable user-app disable, delayed restart, Enable and another delayed restart; those earlier checks do not establish behavior for the current release, immediate-reboot persistence, system-package behavior or broad OEM compatibility. Experimental synchronous-write research is debug-only and not part of the release.

APK SHA-256: `6f97bd94beada9d5627b58ed3ae979a7f229446da4dd170f9cc5b2d0bd06ea0d` (9,011,468 bytes). A checksum identifies bytes, not safety. Update in place if Android accepts the signature; do not uninstall or clear app data to force an update. Do not bypass device security warnings.

## Changes in 0.6.0

Verified-issue fixes from the 0.5.6 code review: the unused `REQUEST_DELETE_PACKAGES` permission is removed (this app only disables and enables; it never deletes packages) and cleartext traffic is declared off. Safety guards: disable and enable now refuse any package name that is not a plain dotted name before a command runs, and the blocking-reason check protects System App Disabler itself and both Shizuku packages below the UI hide-list. Interface fixes: the footer shows the installed version instead of a hardcoded `v0.1.0`; the Apps tab honours Tamil-first ordering for toasts and dialogs; with the running-apps filter on, the clear-filters hint still renders; help links and the App info settings intent fail safely with a bilingual message on devices without a browser. The About app directory now lists all 26 current RP Ideas apps. Disable and enable, suspension reporting, running-process indicators, search, filters, the colour legend and the read-only daily update check otherwise behave as in 0.5.6. The older bilingual camera/photo and recovery guidance remains, but no rating or package list guarantees safety. System apps can be essential: change one package at a time and keep independent backups. No app is disabled automatically.
