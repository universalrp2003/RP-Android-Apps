# Android TV Guard 1.5.12 candidate

Status: **unpublished; this exact candidate has not been tested on the owner's physical TV**.
The published version remains 1.5.11. The owner's screenshots showed an earlier candidate,
not the exact APK identified below. The latest photos show Bluetooth link/audio states,
settings falling back to general settings, an empty Recent list, accessible APK results, and the
separate Disabler screen. A filename alone does not identify the installed APK bytes.

- Candidate source commit: `ed44d468f1b8dc434af04a0518f0b4bc05e059d2`.
- Signed CI: https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50718452169
- Artifact `tvguard-1.5.12-stable-signed-tested-candidate`, ID `17403038444`;
  archive SHA-256 `10b54cae469dd7d8559111f829860b4999e254a6826fc1db7ba53fc24f765104`;
  expires 2027-01-20.
- Candidate APK SHA-256 `183cb20749fd0e8947212c6d30268128048ca17a8317cb7ae0d140e766563784`.
- CI passed 127 release unit tests, lint, signer and permission-delta checks, nine TV focus
  tests, synthetic Downloads, APK scan and recent-history tests, signer mismatch rejection, same-version
  reinstall, and synthetic-data-preserving updates from public 1.5.3, 1.5.10 and 1.5.11 on an
  Android TV emulator. These do not prove OEM behavior or memory savings on the physical box.
- Bluetooth connections are shown when Android reports supported audio/GATT profiles or a link
  event observed by the app. Classic remotes already connected before the screen opens may remain
  unknown. Bluetooth settings falls back to general Android settings where the dedicated page is
  unavailable; neither path is verified on the owner's firmware.
- The recent-apps window is usage history, not a live task list. Android usage history needs
  usage access; successful TV Guard launches after this change are also recorded locally for up to
  seven days. Some firmware may still omit other applications. The APK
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
