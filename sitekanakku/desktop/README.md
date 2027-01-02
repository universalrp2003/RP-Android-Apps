# Site Ledger Desktop 1.0

Site Ledger Desktop is a self-contained Compose Multiplatform front end for the
same offline construction-site attendance and wage ledger as the Android app.
It mirrors the Android domain: sites, maistries, work roles, count-based
attendance, advances, settlements, notes, worker-day/cost summaries, and
period reports. It does not add income, expense, material, or worker-name
records that are not present in the Android JSON schema.

The Android module, its version `1.0` / versionCode `1`, releases, and catalog
files are unchanged. The desktop module compiles the Android module's
pure-Kotlin domain, codec, calculator, action, localization, and report sources.

## Run and test

```bash
./gradlew :sitekanakku-desktop:run
./gradlew :sitekanakku-desktop:test :sitekanakku-desktop:createDistributable
```

The wide window provides Tamil/English and Light/Dark themes, dashboard totals,
attendance and cash add/edit/delete forms, site/maistry/role management,
date filters and search, worker/role summaries, site reports, and native
Open/Save dialogs for JSON, CSV, and PDFBox 3 PDF exports.

## Local JSON storage

- Windows: `%APPDATA%\Site Ledger\ledger.json`
- Linux: `~/.config/site-ledger/ledger.json` (or
  `$XDG_CONFIG_HOME/site-ledger/ledger.json` when XDG is set)

The document uses the exact Android `sitekanakku` schema version 1. Writes use
a temporary file and atomic move where the filesystem supports it. Keep a
manual JSON backup; the desktop app has no network service, ads, or analytics.

## Packages and validation

`.github/workflows/site-ledger-desktop.yml` runs the JVM tests and real
Compose screenshots on `windows-latest` and `ubuntu-latest`, then validates
and stages:

- `Site-Ledger-Desktop-1.0-windows-x64.msi`
- `Site-Ledger-Desktop-1.0-windows-x64.zip`
- `Site-Ledger-Desktop-1.0-linux-x64.deb`
- `Site-Ledger-Desktop-1.0-linux-x64.tar.gz`

Every package includes a private JRE. Noto Sans Tamil and the DejaVu Sans PDF
fallback are bundled with their licenses. Launcher icons are reproducibly
rendered from `sitekanakku/app/src/main/res/drawable/ic_sitekanakku.xml` by
`tools/site_ledger_desktop_assets.py`; run it with `--check` to verify them.
`tools/site_ledger_desktop_candidate.py` validates tests, screenshots, fonts,
icons, runtime modules, portable bundles, MSI app images, and Zstandard DEB
payloads.

Publication is an explicit manual `publish` opt-in. It creates the separate
`site-ledger-desktop-v1.0` release with `SHA256SUMS.txt`; it never changes an
Android release or catalogue.
