# Android TV Guard 1.5.12 candidate

Status: **unpublished; this exact candidate has not been tested on the owner's physical TV**.
The published version remains 1.5.11. The owner's screenshots showed an earlier candidate,
not the exact APK identified below.

- Candidate source commit: `d3dd59cdc06683d31c2d7a959ff6489781d717a3`.
- Signed CI: https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50712008006
- Artifact `tvguard-1.5.12-stable-signed-tested-candidate`, ID `17400674287`;
  archive SHA-256 `34fb6dc6efefc6c85a5e0a4260e81c949b8f3f366ee20ddba38853b351bd2812`;
  expires 2027-01-20.
- Candidate APK SHA-256 `5173458d8f6c7a2d0e28d6e4a131b7d715d0059e4a83ea3e74e06f328349cfe0`.
- CI passed 127 release unit tests, lint, signer and permission-delta checks, nine TV focus
  tests, synthetic Downloads and APK scan safety tests, signer mismatch rejection, same-version
  reinstall, and synthetic-data-preserving updates from public 1.5.3, 1.5.10 and 1.5.11 on an
  Android TV emulator. These do not prove OEM behavior or memory savings on the physical box.
- Bluetooth connections are shown when Android reports supported audio/GATT profiles or a link
  event observed by the app. Classic remotes already connected before the screen opens may remain
  unknown. Bluetooth settings falls back to general Android settings where the dedicated page is
  unavailable; neither path is verified on the owner's firmware.
- The recent-apps window is usage history, not a live task list, and needs usage access. The APK
  window scans primary shared storage on request, with bounded depth/entry counts and no symlink
  traversal; restricted folders, removable volumes and files beyond limits can be missing.
  Installation uses Android's installer with confirmation.
- System App Disabler is a separately installed app, opened by a user-activated shortcut;
  TV Guard no longer opens its old in-app debloater or scans for it. No background start of the
  separate app is performed. TV Guard only reads its package version when available.
- The independent process pill switch and download/upload colours are retained. Icon loading is
  limited to visible tiles and duplicate launcher-side overlay samplers were removed. No
  before/after physical-memory measurement has been made.
- **Publication gate:** Bluetooth adds dangerous runtime permissions; physical-device installation
  evidence for this exact APK is required before publishing. The owner authorized publication of
  the earlier scope, but has not tested this exact new candidate. Promote identical tested bytes;
  do not rebuild under the same test evidence.
- No disk-filling test, automatic cleanup, factory reset, firmware modification or publication was
  performed. Storage values remain platform reports, not proof of physical capacity.

Use the signed candidate for an update test, not the debug artifact. If Android reports an
incompatible signature, stop rather than uninstalling: uninstalling can erase local settings.
