# System App Disabler (சிஸ்டம் செயலி முடக்கி)

[Download 0.5.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/system-app-disabler-v0.5.5) · package `com.universalrp.appdisabler` · version code 11 · Android 8.0+

Use the separately installed [Shizuku](https://shizuku.rikka.app/guide/setup/) to request that Android disable selected packages, without uninstalling them. The device may refuse; the app may attempt suspension instead. A suspended app may still run. Shizuku may need to be started again after reboot.

Apps missing from the UAD database are **Unlisted**, not automatically safe. The optional Google and Google AI links send the app name and package to Google. AI answers can be wrong; research and decide yourself.

## Safety and recovery

Ratings—including Safe—are not safety guarantees. Android Accessibility Suite, for example, provides TalkBack and other accessibility features. The app retains critical-package, bootloop-warning, active-keyboard and enabled-accessibility-service protections, but these cannot cover every dependency or device. Do not disable essential packages. Enable attempts recovery, but recovery can fail; immediate-reboot persistence is not established.

Disabled and suspended states may overlap. Unknown suspension state and stale local records are possible. Counts and process observations are not guarantees that an app cannot run. Android and manufacturer restrictions vary.

## Verification

The exact signed 0.5.5 candidate passed CI unit tests and lint only. It was not installed on a physical phone or TV, and this release run did not perform an emulator test. Earlier 0.3.0 testing on one Redmi 13 5G covered a disposable user-app disable, delayed restart, Enable and another delayed restart; those earlier checks do not establish behavior for 0.5.5, immediate-reboot persistence, system-package behavior or broad OEM compatibility. Experimental synchronous-write research is debug-only and not part of the release.

APK SHA-256: `bb5c75c2d3258346b0d7352537ebd73fc8e1b133fc22f7f59101ae3d90fad7a0`. A checksum identifies bytes, not safety. Update in place if Android accepts the signature; do not uninstall or clear app data to force an update. Do not bypass device security warnings.

## Changes in 0.5.5

Rows can show Android-observed running-process state, including package subprocesses; when suspension cannot be reliably determined, the app reports unknown rather than implying certainty. A daily foreground-only check reads the official release catalog and can open the official website; it does not download or install APKs. System apps can be essential: change one package at a time and keep independent backups. The older bilingual camera/photo and recovery guidance remains, but no rating or package list guarantees safety. No app is disabled automatically.
