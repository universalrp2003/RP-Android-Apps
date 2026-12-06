# தின வசூல் / Daily Collection

New, unpublished Android application derived from Weekly Money. Weekly Money and its published files are unchanged.

- Separate Gradle module `:dailycollection` and package `com.universalrp.dailycollection.preview.notebook`.
- Version 1.0 / code 1; label **தின வசூல்**.
- Collection starts the day after disbursement, on every calendar day, except explicitly recorded book holidays.
- **80 collection-day columns per page**, then an unpaid balance carries forward in red without creating another debt.
- Faint grey place/family/customer identity repeats behind each 10-day section (eight times per row), including settled rows, without changing receipt entry or totals.
- Same customer/loan model, additional receipts, missed visits, history corrections/audit trail, settlement, long-unpaid page, row ordering, archive and successor books, search/zoom, screenshots setting, password protection, biometric unlock, single-editor handoff and manual update-check features.
- Same weekly pre-entry backup and after-collection backup policy. Downloads folder: `DailyCollection`.
- Daily backups use `.dvasool` and a distinct authenticated `DCB` header. Weekly Money `.vvasool` backups must not be imported: weekly payment slots cannot safely be interpreted as daily receipts.
- Domain/JSON field `week` and `Book.collectionDay` remain internal storage fields inherited from the shared model. In this app `week` means the numbered collection **day**; the stored weekday does not restrict scheduling, holidays, or continuation.

## Validation

Python checks require the `cryptography` package (install in a virtual environment).

```sh
python3 -m unittest discover -s dailycollection/checks -v
./gradlew :dailycollection:testDebugUnitTest :dailycollection:assembleDebug
./gradlew :dailycollection:connectedDebugAndroidTest
```

Android build/runtime validation requires JDK 17, Android SDK 36, Gradle dependencies and an Android device/emulator. See BUILD-STATUS.md for observed results. No signed APK or public release is claimed by this source addition. Public site/catalog/download pointers are deliberately unchanged until an actual release exists.

## Invented sample

`samples/DailyCollection-DEMO.dvasool` uses the public demonstration passphrase `Demo-Daily-2026`. It contains invented records only. Regenerate with `tools/make_sample.py` (Python `cryptography` required).
