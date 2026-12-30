# Daily Collection — published 1.1

Version 1.1 / code 2, promoted into main (supersedes the 1.0 test candidate recorded below)., separate package `com.universalrp.dailycollection.preview.notebook`.

Signed candidate build **passed** on GitHub Actions:
https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47670214957

Exact build source: `f1ee0e7` (full commit available in the run).

Observed successful steps:
- 12 Python source/sample checks.
- JVM unit tests, release lint, release APK assembly and Android test APK compilation.
- Release package/version/non-debuggable checks and persistent owner certificate verification (SHA-256 `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`).
- Candidate artifact upload: `Daily-Collection-v1.0-test`, artifact ID `15996841886`, compressed size 7,082,462 bytes. Contains `Daily-Collection-v1.0-test.apk`, SHA-256 file, signer and package evidence.

Download (GitHub sign-in may be required):
https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47670214957/artifacts/15996841886

The sandbox could not download artifact bytes because the artifact storage host is inaccessible here. APK byte digest is therefore supplied inside the CI artifact, not independently verified locally.

No emulator or physical-phone execution performed for this candidate. Owner testing/approval is pending. No public release, catalog or website change. Weekly Money remains unchanged. Publication must wait for owner approval.

## Publication

1.1 is published by the candidate workflow's publish job on this marker
commit, from the exact signed candidate bytes that passed unit tests,
release lint and the Android 15 emulator instrumented tests. Not
phone-tested.
