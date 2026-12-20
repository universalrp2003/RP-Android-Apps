# Android TV Guard 1.5.12 candidate

Status: unpublished; not tested on the owner's physical TV. The published version remains 1.5.11.

- Candidate source: `8a794cf18037f4a7559fb76e7e734f919b78d6e5` (the subsequent commit only updates a repository version assertion).
- Signed CI: https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50634766628
- Artifact: `tvguard-1.5.12-stable-signed-tested-candidate`, ID `17369907930`; archive SHA-256 `0ad82e105b074cd3fbef34fe565c2c843c62bd2936d4df1ce8c200e9c26836cd`; expires 2027-01-19.
- Signed candidate APK SHA-256 `bfd886069f1e40e41abb02d1525cb1aaf7070873ea5ed4a29ef5438315122544`.
- 121 release unit tests, lint, signing, permission-delta checks, eight Android TV focus tests, signer mismatch rejection, and synthetic-data-preserving emulator updates from public 1.5.3, 1.5.10 and 1.5.11 passed. These do not establish behavior on a physical box.
- RAM change is a difference between two system measurements, including negative differences; it does not prove an action freed memory. The app explains that Android 14 normally prevents an ordinary app from stopping other apps this way. The no-root control does not increase physical RAM.
- The storage explanation distinguishes decimal GB, binary GiB, and reclaimable cache. It does not verify physical storage capacity or explain every manufacturer-provided setting.
- No Airtel debug unlock, disk-filling test, reset, data deletion or publication was performed.

For an update test, use the signed candidate (not the debug artifact) and let Android update the existing installation without uninstalling it. If Android reports an incompatible signature, stop: uninstalling can erase the app's local settings and favorites. Do not bypass security warnings.
