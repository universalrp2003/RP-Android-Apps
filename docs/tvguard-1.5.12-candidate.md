# Android TV Guard 1.5.12 candidate

Status: **published** from this candidate without rebuilding; the owner reports it works on their physical TV.
The published version is 1.5.12. The owner's screenshots showed an earlier candidate,
not the exact APK identified below. The latest photos show Bluetooth link/audio states,
settings falling back to general settings, an empty Recent list, accessible APK results, and the
separate Disabler screen. A filename alone does not identify the installed APK bytes.

- Candidate source commit: `890d41070c66e5a28d3b616ebda8752c92673e3f`.
- Signed CI: https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50725340912
- Artifact `tvguard-1.5.12-stable-signed-tested-candidate`, ID `17407041014`;
  archive SHA-256 `fd26a1ffb1a3ab6cf1c3d08bbabdc480e4ad6219d63cb334e642992617c5ba6b`;
  expires 2027-01-20.
- Candidate APK SHA-256 `929b475573c822133803a2a6258f619f0231e0c76dce05061fe86ca50b15658b`.
- CI passed 127 release unit tests, lint, signer and permission-delta checks, ten TV focus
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
  Installation uses Android's installer with confirmation. APK rows show file names, with folder
  labels only for duplicates. Optional page buttons scroll TV Guard lists and the Home grid;
  Android system screens and some dialogs are outside their scope.
- System App Disabler is a separately installed app, opened by a user-activated shortcut;
  TV Guard no longer opens its old in-app debloater or scans for it. No background start of the
  separate app is performed. TV Guard only reads its package version when available.
- The independent process pill switch and download/upload colours are retained. Icon loading is
  limited to visible tiles and duplicate launcher-side overlay samplers were removed. No
  before/after physical-memory measurement has been made.
- **Owner report:** after receiving the link to this candidate and being asked to install it and
  test the APK list and page buttons, the owner replied “Its working fine you can publish
  everywhere”. The installed device hash was not independently measured. Bluetooth adds dangerous
  permissions; promote identical CI-tested bytes and do not rebuild under this test evidence.
- No disk-filling test, automatic cleanup, factory reset, firmware modification or publication was
  performed before release. Storage values remain platform reports, not proof of physical capacity.

Use the signed candidate for an update test, not the debug artifact. If Android reports an
incompatible signature, stop rather than uninstalling: uninstalling can erase local settings.
