"""The drift watch must tell the truth in both directions: bumped-but-unpublished
is a report, a broken watch is a red run, and no app is ever silently skipped.
"""
import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))

import release_drift_watch as watch  # noqa: E402


def write_fixture(root: Path, entries, store: dict | None = None):
    """entries: (app_id, catalog_version, tag_version, gradle_rel|None, gradle_text|None)."""
    root.mkdir(parents=True, exist_ok=True)
    (root / "site").mkdir(exist_ok=True)
    apps, dates, sources = [], {}, {}
    for app_id, version, tag_version, rel, text in entries:
        tag = f"{app_id}-v{tag_version}"
        apps.append({
            "id": app_id,
            "version": version,
            "url": f"https://example.invalid/releases/download/{tag}/{app_id}.apk",
        })
        dates[tag] = "2026-01-01T00:00:00Z"
        sources[app_id] = rel
        if rel is not None and text is not None:
            target = root / rel
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(text, encoding="utf-8")
    if store is None:
        store = {"version": "0.32", "gradle": '        versionName = "0.32"\n'}
    store_tag = f"tamilan-store-v{store['version']}"
    dates[store_tag] = "2026-01-01T00:00:00Z"
    store_rel = "tamilanstore/build.gradle.kts"
    sources["tamilanstore"] = store_rel
    target = root / store_rel
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(store["gradle"], encoding="utf-8")
    (root / "site/catalog-v13.json").write_text(json.dumps({"apps": apps}), encoding="utf-8")
    (root / "site/release-dates.json").write_text(json.dumps({"releases": dates}), encoding="utf-8")
    return sources


PLAIN = '        versionName = "%s"\n'


class ParseTest(unittest.TestCase):
    def test_plain_literal_and_the_two_traps(self):
        text = (
            '        // Raise versionCode by one and versionName ("9.9") for every release\n'
            '            versionNameSuffix = "-debug"\n'
            '        versionName = "1.2.3"\n'
        )
        self.assertEqual(watch.parse_version_name(text), "1.2.3")

    def test_upgrade_fixture_else_branch_is_the_release_version(self):
        text = '        versionName = if (upgradeFixture) "1.0" else "1.5.12"\n'
        self.assertEqual(watch.parse_version_name(text), "1.5.12")

    def test_a_variable_is_refused_not_guessed(self):
        with self.assertRaises(ValueError):
            watch.parse_version_name("        versionName = VERSION_NAME\n")


class CompareTest(unittest.TestCase):
    def test_numeric_not_lexical_ordering(self):
        self.assertEqual(watch.compare_versions("0.10", "0.9"), 1)
        self.assertEqual(watch.compare_versions("0.9", "0.10"), -1)
        self.assertEqual(watch.compare_versions("1.3.0", "1.2.9"), 1)

    def test_zero_padding(self):
        self.assertEqual(watch.compare_versions("1.0", "1.0.0"), 0)

    def test_non_numeric_is_refused(self):
        with self.assertRaises(ValueError):
            watch.version_key("1.0-beta")


class ReportTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name) / "repo"

    def tearDown(self):
        self.tmp.cleanup()

    def statuses(self, rows):
        return {row["app"]: row["status"] for row in rows}

    def test_in_sync_ahead_and_no_source(self):
        sources = write_fixture(self.root, [
            ("alpha", "1.0", "1.0", "alpha/build.gradle.kts", PLAIN % "1.0"),
            ("beta", "1.0", "1.0", "beta/build.gradle.kts", PLAIN % "2.0"),
            ("gamma", "3.1", "3.1", None, None),
        ])
        rows, anomalies = watch.build_report(self.root, sources)
        self.assertEqual(anomalies, [])
        self.assertEqual(self.statuses(rows), {
            "alpha": "in_sync",
            "beta": "source_ahead",
            "gamma": "no_source_in_repo",
            "tamilanstore": "in_sync",
        })

    def test_source_ahead_alone_does_not_fail_main(self):
        sources = write_fixture(self.root, [
            ("beta", "1.0", "1.0", "beta/build.gradle.kts", PLAIN % "2.0"),
        ])
        out = Path(self.tmp.name) / "drift.json"
        with contextlib.redirect_stdout(io.StringIO()):
            watch.main(["--root", str(self.root), "--json-out", str(out)], sources)  # must not raise
        payload = json.loads(out.read_text(encoding="utf-8"))
        self.assertEqual(payload["source_ahead"], ["beta"])
        self.assertEqual(payload["anomalies"], [])

    def test_source_behind_is_an_anomaly_and_fails_main(self):
        sources = write_fixture(self.root, [
            ("alpha", "2.0", "2.0", "alpha/build.gradle.kts", PLAIN % "1.0"),
        ])
        with contextlib.redirect_stdout(io.StringIO()), \
                self.assertRaises(SystemExit) as caught:
            watch.main(["--root", str(self.root)], sources)
        self.assertIn("anomalies", str(caught.exception))
        self.assertIn("behind published", str(caught.exception))

    def test_missing_gradle_file_is_an_anomaly(self):
        sources = write_fixture(self.root, [
            ("alpha", "1.0", "1.0", "alpha/build.gradle.kts", None),  # mapped, never written
        ])
        _rows, anomalies = watch.build_report(self.root, sources)
        self.assertTrue(any("gradle file missing" in a for a in anomalies), anomalies)

    def test_published_without_mapping_row_is_an_anomaly(self):
        sources = write_fixture(self.root, [
            ("alpha", "1.0", "1.0", "alpha/build.gradle.kts", PLAIN % "1.0"),
            ("gamma", "3.1", "3.1", None, None),
        ])
        del sources["gamma"]
        _rows, anomalies = watch.build_report(self.root, sources)
        self.assertTrue(any("gamma" in a and "SOURCE_GRADLE" in a for a in anomalies), anomalies)

    def test_mapping_row_without_publication_is_an_anomaly(self):
        sources = write_fixture(self.root, [
            ("alpha", "1.0", "1.0", "alpha/build.gradle.kts", PLAIN % "1.0"),
        ])
        sources["delta"] = "delta/build.gradle.kts"
        _rows, anomalies = watch.build_report(self.root, sources)
        self.assertTrue(any("delta" in a and "not published" in a for a in anomalies), anomalies)

    def test_catalog_tag_disagreement_is_one_anomaly_not_two(self):
        sources = write_fixture(self.root, [
            ("alpha", "1.0", "9.9", "alpha/build.gradle.kts", PLAIN % "1.0"),
        ])
        rows, anomalies = watch.build_report(self.root, sources)
        self.assertEqual(len(anomalies), 1, anomalies)
        self.assertIn("catalog version", anomalies[0])
        self.assertNotIn("alpha", self.statuses(rows))


class RealRepoTest(unittest.TestCase):
    def test_the_real_mapping_covers_the_real_catalog(self):
        """A new app joins the catalog: this fails until its mapping row exists."""
        rows, anomalies = watch.build_report(ROOT)
        self.assertEqual(anomalies, [])
        self.assertEqual(len(rows), 25)
        self.assertEqual({row["app"]: row["status"] for row in rows}["dailycollection"],
                         "no_source_in_repo")
        for row in rows:
            self.assertIn(row["status"], ("in_sync", "source_ahead", "no_source_in_repo"), row)


if __name__ == "__main__":
    unittest.main()
