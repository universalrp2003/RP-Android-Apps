"""Monthly source-vs-published version drift watch; read-only, no builds, no transfers.

Why this exists: Secret Message and Smart Gallery drifted ahead of their published
releases for months in 2026 and the drift surfaced only through a manual,
full-history review. `tools/monthly_release_health.py` already checks the other
half — that the site catalog agrees with the GitHub releases — but nothing
compared each app's source `versionName` with its published version. This tool
is that comparison, run monthly so a bumped-but-unpublished app is a one-month
report instead of an archaeology project. It reads files only: no git history,
no network, no `gh` calls, so a shallow checkout is enough.

Statuses, per published app:

* ``in_sync`` — source versionName equals the published version.
* ``source_ahead`` — the source was bumped and no release published yet. This
  is the normal pre-release state (a bump precedes device testing), so it is
  reported on a tracking issue by the workflow and does **not** fail the run.
* ``no_source_in_repo`` — published, but this repository holds no source to
  read a version from (Daily Collection: only its publication receipt is
  here). Reported as a coverage gap, never silently skipped.

Anomalies fail the run (red), because red here means the watch or the data is
broken, not that a release is pending: source behind published, a mapped
gradle file missing or unparseable, a catalog/tag/release-dates disagreement,
or a mapping gap in either direction — a newly published app with no mapping
row, or a mapping row for an app that is not published. Both directions fail
loudly instead of silently skipping an app. Unpublished modules that exist
only in source (Expense Tracker, the podcast player, Secret Message's smoke
and preview modules) are not watched until they are published.

Limit, stated plainly: version equality cannot see code changes that did not
bump the version — five apps carried real changes under an unchanged version
in December 2026. This watch catches bumped-but-unpublished drift within a
month; it does not replace the release-round drift review.

    python3 tools/release_drift_watch.py
    python3 tools/release_drift_watch.py --json-out drift.json --md-out drift-report.md
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

# Catalog app id -> build file holding its versionName, relative to the root.
# None means the app is published but its source is not in this repository.
SOURCE_GRADLE: dict[str, str | None] = {
    "smsguard": "smsguard/build.gradle.kts",
    "liveguard": "cleaner/build.gradle.kts",
    "radio": "radio/build.gradle.kts",
    "pulseeq": "equalizer/build.gradle.kts",
    "vocalremover": "vocalremover/build.gradle.kts",
    "oorarivippu": "oorarivippu/build.gradle.kts",
    "secretmessage": "secretmessage/wifi-test/app/build.gradle.kts",
    "voicenotes": "voicenotes/build.gradle.kts",
    "vasanthi": "vasanthi/build.gradle.kts",
    "launcher": "launcher/build.gradle.kts",
    "dailyvault": "dailyvault/build.gradle.kts",
    "tvguard": "tvguard/app/build.gradle.kts",
    "appdisabler": "appdisabler/app/build.gradle.kts",
    "weeklymoney": "weeklymoney/app/build.gradle.kts",
    "animalvoice": "animalvoice/app/build.gradle.kts",
    "kurippu": "kurippu/app/build.gradle.kts",
    "tamilkeyboard": "tamilkeyboard/app/build.gradle.kts",
    "phonetophone": "secretmessage/phone-to-phone/app/build.gradle.kts",
    "dailycollection": "dailycollection/app/build.gradle.kts",
    "filemanager": "filemanager/app/build.gradle.kts",
    "smartgallery": "smartgallery/app/build.gradle.kts",
    "announcer": "announcer/build.gradle.kts",
    "voiceengine": "voiceengine/build.gradle.kts",
    "speechengine": "speechengine/build.gradle.kts",
    "rpastrology": "rpastrology/app/build.gradle.kts",
    "sitekanakku": "sitekanakku/app/build.gradle.kts",
    "tamilanstore": "tamilanstore/build.gradle.kts",
}

STORE_ID = "tamilanstore"
STORE_TAG_PREFIX = "tamilan-store-v"


def parse_version_name(text: str) -> str:
    """The release versionName literal in one gradle build file.

    Handles the plain form (``versionName = "1.3.0"``) and TV Guard's fixture
    form (``versionName = if (upgradeFixture) "1.0" else "1.5.12"``), where
    the `else` branch is the real release version. Comment lines and
    ``versionNameSuffix`` are ignored. Anything else — a variable, a computed
    value, several lines — raises ValueError so the run goes red instead of
    guessing.
    """
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith("//"):
            continue
        match = re.search(r"\bversionName\b\s*=?\s*(.+)$", line)
        if not match:
            continue
        rest = match.group(1)
        fallback = re.search(r'\belse\s*"([^"]+)"', rest)
        if fallback:
            return fallback.group(1)
        literal = re.search(r'"([^"]+)"', rest)
        if literal:
            return literal.group(1)
    raise ValueError("no literal versionName assignment found")


def version_key(version: str) -> tuple[int, ...]:
    parts = []
    for piece in version.split("."):
        if not piece.isdigit():
            raise ValueError(f"version {version!r} is not dotted-numeric")
        parts.append(int(piece))
    return tuple(parts)


def compare_versions(left: str, right: str) -> int:
    """-1, 0 or 1, numerically (0.10 > 0.9) with zero-padding (1.0 == 1.0.0)."""
    a, b = version_key(left), version_key(right)
    width = max(len(a), len(b))
    a += (0,) * (width - len(a))
    b += (0,) * (width - len(b))
    return (a > b) - (a < b)


def tag_version(tag: str) -> str:
    match = re.search(r"-v([0-9][0-9A-Za-z.-]*)$", tag)
    if not match:
        raise ValueError(f"tag {tag!r} carries no -v<version> suffix")
    return match.group(1)


def build_report(root: Path, sources: dict[str, str | None] = SOURCE_GRADLE):
    """(rows, anomalies). Rows are JSON-ready dicts, one per published app."""
    anomalies: list[str] = []
    dates = json.loads((root / "site/release-dates.json").read_text(encoding="utf-8"))["releases"]
    feed = max((root / "site").glob("catalog-v*.json"), key=lambda p: int(p.stem.split("-v")[1]))
    published: dict[str, tuple[str, str]] = {}  # app id -> (version, tag), catalog order
    broken: set[str] = set()
    for app in json.loads(feed.read_text(encoding="utf-8"))["apps"]:
        app_id, tag = app["id"], app["url"].split("/")[-2]
        try:
            from_tag = tag_version(tag)
        except ValueError as error:
            anomalies.append(f"{app_id}: {error}")
            broken.add(app_id)
            continue
        if from_tag != app["version"]:
            anomalies.append(f"{app_id}: catalog version {app['version']!r} != tag {tag!r}")
            broken.add(app_id)
            continue
        if tag not in dates:
            anomalies.append(f"{app_id}: tag {tag} missing from site/release-dates.json")
            broken.add(app_id)
            continue
        published[app_id] = (app["version"], tag)

    store_tags = sorted(t for t in dates if t.startswith(STORE_TAG_PREFIX))
    if len(store_tags) != 1:
        anomalies.append(f"expected exactly one {STORE_TAG_PREFIX}* tag, found {store_tags}")
    else:
        published[STORE_ID] = (tag_version(store_tags[0]), store_tags[0])

    for app_id in published:
        if app_id not in sources:
            anomalies.append(f"{app_id}: published but missing from SOURCE_GRADLE mapping")
    for app_id in sources:
        if app_id not in published and app_id not in broken:
            anomalies.append(f"{app_id}: in SOURCE_GRADLE mapping but not published")

    rows = []
    for app_id, (pub_version, tag) in published.items():
        row = {
            "app": app_id,
            "published_version": pub_version,
            "published_tag": tag,
            "source_version": None,
            "source_path": sources.get(app_id),
            "status": None,
        }
        if app_id not in sources:
            rows.append(row)  # anomaly already recorded by the mapping check above
            continue
        if row["source_path"] is None:
            row["status"] = "no_source_in_repo"
            rows.append(row)
            continue
        path = root / row["source_path"]
        if not path.is_file():
            anomalies.append(f"{app_id}: mapped gradle file missing: {row['source_path']}")
            rows.append(row)
            continue
        try:
            source_version = parse_version_name(path.read_text(encoding="utf-8"))
            order = compare_versions(source_version, pub_version)
        except ValueError as error:
            anomalies.append(f"{app_id}: {row['source_path']}: {error}")
            rows.append(row)
            continue
        row["source_version"] = source_version
        if order == 0:
            row["status"] = "in_sync"
        elif order > 0:
            row["status"] = "source_ahead"
        else:
            row["status"] = "source_behind"
            anomalies.append(
                f"{app_id}: source {source_version} is behind published {pub_version} ({tag})")
        rows.append(row)
    return rows, anomalies


def render_markdown(rows, anomalies) -> str:
    counts = {status: 0 for status in ("in_sync", "source_ahead", "no_source_in_repo", "source_behind")}
    for row in rows:
        if row["status"] in counts:
            counts[row["status"]] += 1
    lines = [
        "## Release drift watch — source vs published versions",
        "",
        f"In sync: {counts['in_sync']} · Source ahead (bumped, unpublished): {counts['source_ahead']} · "
        f"No source in this repo: {counts['no_source_in_repo']} · Source behind: {counts['source_behind']} · "
        f"Anomalies: {len(anomalies)}",
        "",
        "| App | Published | Source | Status |",
        "|---|---|---|---|",
    ]
    for row in rows:
        lines.append(
            f"| {row['app']} | {row['published_version']} ({row['published_tag']}) "
            f"| {row['source_version'] or '—'} | {row['status'] or 'unread'} |")
    if anomalies:
        lines += ["", "### Anomalies (the watch or the data needs attention)", ""]
        lines += [f"- {anomaly}" for anomaly in anomalies]
    lines += [
        "",
        "Source-ahead is the normal pre-release state (a bump precedes device testing) and is "
        "tracked on the drift issue, not failed. Version equality cannot see code changes that "
        "did not bump the version; see the limit note in `tools/release_drift_watch.py`.",
    ]
    return "\n".join(lines)


def main(argv=None, sources: dict[str, str | None] = SOURCE_GRADLE) -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", type=Path, default=ROOT, help="repository root (tests)")
    parser.add_argument("--json-out", type=Path, help="write the machine-readable report here")
    parser.add_argument("--md-out", type=Path, help="write the markdown report here")
    args = parser.parse_args(argv)

    rows, anomalies = build_report(args.root, sources)
    text = render_markdown(rows, anomalies)
    print(text)
    if os.getenv("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as out:
            print(text, file=out)
    if args.md_out:
        args.md_out.write_text(text + "\n", encoding="utf-8")
    if args.json_out:
        payload = {
            "rows": rows,
            "anomalies": anomalies,
            "source_ahead": [row["app"] for row in rows if row["status"] == "source_ahead"],
        }
        args.json_out.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    if anomalies:
        raise SystemExit("Drift watch anomalies: " + "; ".join(anomalies))


if __name__ == "__main__":
    main()
