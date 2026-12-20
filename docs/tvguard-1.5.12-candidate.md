# Android TV Guard 1.5.12 candidate

Status: **unpublished; this exact candidate has not been tested on the owner's physical TV**.
The published version remains 1.5.11. The owner's screenshots showed an earlier 1.5.12
candidate on the SYNOVO TV, not the exact APK identified below.

- Source commit: `984692c58798ee3b71b2da0a19f2df5aada5ddeb`.
- Signed CI: https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50650180941
- Artifact: `tvguard-1.5.12-stable-signed-tested-candidate`, ID `17375783419`;
  archive SHA-256 `c235b1d01759ddcbdef4b17a047edf4b146b274f97347b43f953f6dcdf0b25b1`;
  expires 2027-01-19.
- Exact candidate APK SHA-256 `7f59e499d5668191f411271f071005616be271aaea4db2c32da854eb39e00c95`.
- CI passed 127 release unit tests, lint, signing, permission-delta checks, nine Android TV focus
  tests, synthetic Downloads safety tests, signer mismatch rejection, same-version reinstall,
  and synthetic-data-preserving emulator updates from public 1.5.3, 1.5.10 and 1.5.11.
  These do not establish behavior on a physical box or prove a memory reduction on that TV.
- Status-colour mode distinguishes downloaded (green) and uploaded (orange) totals. The
  monochrome white/cyan choices override these colours. Process count has a separate saved switch;
  disabling that cell leaves Shizuku diagnostics available and avoids its overlay process scan.
- App icons load as visible tiles need them; unused duplicate launcher-side overlay samplers were
  removed. No before/after physical-memory measurement is claimed.
- An explicitly selected Downloads-only cleanup fallback does not recurse or delete automatically;
  individual deletion requires confirmation. Different storage APIs remain separate reports,
  not verified physical capacities. Bluetooth discovery is optional and permission-gated.
- **Publication gate:** Bluetooth adds dangerous runtime permissions. Physical-device installation
  evidence for this exact APK is required before publishing; the owner authorized publishing but
  has not yet reported testing this exact candidate. Do not rebuild or publish different bytes
  under its test evidence.
- No Airtel debug unlock, disk-filling test, reset, automatic data deletion or publication was performed.

For an update test, use the signed candidate (not the debug artifact) and let Android update the
existing installation without uninstalling it. If Android reports an incompatible signature, stop:
uninstalling can erase local settings and favorites. Do not bypass security warnings.
