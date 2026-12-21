## What this PR changes

<!-- One concern per PR. Release-tooling changes must not ride along with feature changes. -->

## Apps affected

<!-- List every app/module touched (e.g. `:radio`, `:smsguard`, `shared/`, `site/`, docs only). -->

## Build and tests

- [ ] I built the affected app(s), e.g. `./gradlew :radio:testDebugUnitTest :radio:assembleDebug`
- [ ] I ran `bash tools/check_repository.sh` (needs PyYAML and a clone with tags: `git fetch --tags`)
- [ ] I checked the affected app on a device/emulator — **or** I state below exactly what was NOT verified

Result / not verified:

## Rules from CONTRIBUTING.md

- [ ] No release signing, release workflow or published tag changes (unless this PR is specifically about them)
- [ ] No `versionCode`/`versionName` bump (unless this PR is a release)
- [ ] Every user-facing string is provided in Tamil **and** English
- [ ] No private key, keystore, password or token is committed
- [ ] Data files that ship inside an APK were changed together with a guard test that would have caught the change

## Notes for the reviewer

<!-- Anything reviewers must know: shared-code impact, update/backup effects, risks, screenshots. -->
