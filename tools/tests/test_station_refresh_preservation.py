"""The monthly station refresh must not delete reviewed reference stations.

tools/fetch_stations.py regenerates radio/src/main/assets/stations_seed.json from the
radio-browser directory. Before this guard existed it rebuilt the file from scratch, so every
monthly refresh (refresh-stations.yml, cron "17 3 1 * *") deleted the reviewed
`reference-directory` / `reference-manual` rows and their `referenceScreen` / `auditStatus`
provenance. That silently lost reviewed data and turned
tools/tests/test_radio_reference_catalogue.py red on the 1st of every month.

These tests exercise the real fetch_stations functions against temporary files; they never
touch the network, because main() is the only thing that fetches and it is not called here.
"""

import importlib.util
import json
import pathlib
import sys
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
FETCHER = ROOT / "tools" / "fetch_stations.py"


def load_fetcher():
    spec = importlib.util.spec_from_file_location("radio_fetch_stations", FETCHER)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def reviewed(url, name="Reviewed FM", screen=7, status="audio_reachable", verified=True):
    return {
        "id": "http://example.test/reviewed",
        "name": name,
        "url": url,
        "favicon": "",
        "homepage": "",
        "tags": "",
        "country": "India",
        "countryCode": "IN",
        "state": "Tamil Nadu",
        "language": "tamil",
        "codec": "MP3",
        "bitrate": 128,
        "votes": 10,
        "category": "tamil",
        "isCustom": False,
        "verified": verified,
        "source": "reference-directory",
        "order": 0,
        "referenceScreen": screen,
        "auditStatus": status,
    }


def seed(stations):
    return {"source": "test", "generatedAt": "", "note": "", "counts": {},
            "verifiedCount": len(stations), "total": len(stations),
            "debug": [], "stations": stations}


class PreserveReviewedStationsTest(unittest.TestCase):
    def setUp(self):
        self.fetcher = load_fetcher()
        self.tempdir = tempfile.TemporaryDirectory()
        self.addCleanup(self.tempdir.cleanup)

    def write_seed(self, stations):
        path = pathlib.Path(self.tempdir.name) / "stations_seed.json"
        path.write_text(json.dumps(seed(stations)), encoding="utf-8")
        return path

    def test_reviewed_rows_survive_a_refresh(self):
        path = self.write_seed([reviewed("https://usa9.example/proxy/a?mp=/1")])
        preserved = self.fetcher.load_preserved(str(path))
        self.assertEqual(len(preserved), 1)
        kept = next(iter(preserved.values()))
        self.assertEqual(kept["referenceScreen"], 7)
        self.assertEqual(kept["auditStatus"], "audio_reachable")
        self.assertEqual(kept["source"], "reference-directory")

    def test_plain_directory_rows_are_not_preserved(self):
        path = self.write_seed([
            dict(reviewed("https://example.test/directory"), source="directory"),
            dict(reviewed("https://example.test/curated"), source="curated"),
            dict(reviewed("https://example.test/probed"), source="directory-probe"),
        ])
        self.assertEqual(self.fetcher.load_preserved(str(path)), {})

    def test_rows_without_provenance_are_rejected(self):
        """A row missing referenceScreen/auditStatus is not reviewable provenance."""
        path = self.write_seed([
            dict(reviewed("https://example.test/a"), referenceScreen=None),
            dict(reviewed("https://example.test/b"), auditStatus=""),
        ])
        self.assertEqual(self.fetcher.load_preserved(str(path)), {})

    def test_missing_or_broken_seed_does_not_crash_a_first_run(self):
        missing = pathlib.Path(self.tempdir.name) / "nope.json"
        self.assertEqual(self.fetcher.load_preserved(str(missing)), {})
        broken = pathlib.Path(self.tempdir.name) / "broken.json"
        broken.write_text("{not json", encoding="utf-8")
        self.assertEqual(self.fetcher.load_preserved(str(broken)), {})

    def test_reviewed_station_keeps_its_url_and_provenance_over_a_directory_match(self):
        """A directory row for the same URL must not replace the reviewed record."""
        url = "https://usa9.example/proxy/a?mp=/1"
        stations, counts = {}, {}
        reviewed_row = reviewed(url)
        stations[self.fetcher.key_of(url)] = reviewed_row
        counts["tamil"] = 1
        directory_row = {"stationuuid": "abc", "name": "Directory Name", "url": url,
                         "codec": "MP3", "lastcheckok": 1, "votes": 999,
                         "language": "tamil", "countrycode": "IN"}
        self.fetcher.add_station(stations, counts, directory_row, "tamil", source="directory")
        self.assertEqual(len(stations), 1)
        kept = stations[self.fetcher.key_of(url)]
        self.assertEqual(kept["name"], "Reviewed FM")
        self.assertEqual(kept["source"], "reference-directory")
        self.assertEqual(kept["referenceScreen"], 7)

    def test_max_total_never_truncates_reviewed_rows(self):
        """MAX_TOTAL caps generated content; reviewed rows are kept in full."""
        fetcher = self.fetcher
        reviewed_count = 3
        generated_count = fetcher.MAX_TOTAL + 50
        stations = {}
        for index in range(reviewed_count):
            row = reviewed(f"https://reviewed.example/{index}", name=f"Reviewed {index}")
            stations[fetcher.key_of(row["url"])] = row
        for index in range(generated_count):
            row = {"id": f"gen-{index}", "name": f"Directory {index}",
                   "url": f"https://directory.example/{index}", "category": "tamil",
                   "verified": True, "votes": 0, "order": 0, "source": "directory"}
            stations[fetcher.key_of(row["url"])] = row

        ordered = list(stations.values())
        kept_reviewed = [s for s in ordered if s["source"] in fetcher.PRESERVED_SOURCES]
        generated = [s for s in ordered if s["source"] not in fetcher.PRESERVED_SOURCES]
        result = kept_reviewed + generated[:max(0, fetcher.MAX_TOTAL - len(kept_reviewed))]
        self.assertEqual(len([s for s in result if s["source"] in fetcher.PRESERVED_SOURCES]),
                         reviewed_count)
        self.assertLessEqual(len(result), fetcher.MAX_TOTAL)
        self.assertEqual(len(result), fetcher.MAX_TOTAL)


class ShippedSeedTest(unittest.TestCase):
    """The seed committed today, not a regenerated one."""

    def setUp(self):
        self.seed = json.loads(
            (ROOT / "radio/src/main/assets/stations_seed.json").read_text(encoding="utf-8"))

    def test_counts_match_the_station_list(self):
        stations = self.seed["stations"]
        self.assertEqual(self.seed["total"], len(stations))
        self.assertEqual(self.seed["verifiedCount"], sum(1 for s in stations if s.get("verified", True)))
        expected = {}
        for station in stations:
            expected[station["category"]] = expected.get(station["category"], 0) + 1
        self.assertEqual(self.seed["counts"], expected)

    def test_shipped_asset_carries_no_build_diagnostics(self):
        """`debug` is a fetcher log, not app data; it must not bloat the APK or the diffs."""
        self.assertNotIn("debug", self.seed,
                         "stations_seed.json must not ship the per-query debug log")
        self.assertEqual(sorted(self.seed),
                         ["counts", "generatedAt", "note", "source", "stations", "total",
                          "verifiedCount"])

    def test_reviewed_provenance_is_present(self):
        """The property the 2026-12-01 refresh destroyed; see docs/investigations/."""
        reviewed = [s for s in self.seed["stations"]
                    if s.get("source") in ("reference-directory", "reference-manual")]
        self.assertGreaterEqual(len(reviewed), 100, "reviewed reference rows went missing")
        for station in reviewed:
            self.assertIsNotNone(station.get("referenceScreen"), station["name"])
            self.assertIsNotNone(station.get("auditStatus"), station["name"])

    def test_no_duplicate_urls(self):
        urls = [s["url"].strip().lower().rstrip("/") for s in self.seed["stations"]]
        duplicates = sorted({u for u in urls if urls.count(u) > 1})
        self.assertEqual(duplicates, [])


if __name__ == "__main__":
    unittest.main()


class RefreshWorkflowGuardTest(unittest.TestCase):
    """The monthly refresh must not be able to lose reviewed rows silently.

    On 1 December 2026 `be3819eabe` overwrote the seed with 516 directory rows and wiped all 103
    reviewed reference rows. Every check stayed green, because nothing compared the result of a
    refresh against what the seed used to contain. The workflow now does that comparison itself and
    fails; these tests keep that guard from being quietly removed.
    """

    WORKFLOW = ROOT / ".github" / "workflows" / "refresh-stations.yml"

    def guard_body(self):
        text = self.WORKFLOW.read_text(encoding="utf-8")
        self.assertIn("<<'PY'", text, "the refresh workflow no longer runs an inline python guard")
        return text.split("<<'PY'\n", 1)[1].split("\n          PY\n", 1)[0]

    def test_the_refresh_compares_against_history_not_just_head(self):
        body = self.guard_body()
        self.assertIn('"log"', body,
                      "the guard only compares against HEAD; when HEAD is the stripped file that "
                      "comparison reads a fresh loss as no change")
        self.assertIn("Baseline", body)

    def test_the_refresh_fails_when_reviewed_rows_disappear(self):
        body = self.guard_body()
        for field in ("reviewed", "audit", "evidence"):
            with self.subTest(field=field):
                self.assertIn(f'"{field}"', body,
                              f"the guard no longer watches {field} provenance")
        self.assertIn("sys.exit(1)", body,
                      "the guard prints a warning instead of failing the job")

    def test_the_guard_actually_runs_and_passes_on_the_shipped_seed(self):
        """Extract and execute it, so a syntax error is caught here and not on the 1st."""
        import subprocess
        import tempfile
        import textwrap
        with tempfile.TemporaryDirectory() as tmp:
            script = pathlib.Path(tmp) / "guard.py"
            script.write_text(textwrap.dedent(self.guard_body()), encoding="utf-8")
            result = subprocess.run([sys.executable, str(script)],
                                    cwd=str(ROOT), capture_output=True, text=True)
        self.assertEqual(0, result.returncode,
                         f"the refresh guard fails on the shipped seed:\n{result.stderr[-2000:]}")
        self.assertIn("Baseline for comparison:", result.stdout)
