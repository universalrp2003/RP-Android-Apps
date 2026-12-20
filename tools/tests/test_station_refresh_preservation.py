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
        built = [reviewed(f"https://reviewed.example/{index}", name=f"Reviewed {index}")
                 for index in range(3)]
        for index, row in enumerate(built):
            row["id"] = f"reviewed-{index}"
        built += [generated(index) for index in range(fetcher.MAX_TOTAL + 50)]
        result, added = fetcher.merge_into_previous([], built)
        self.assertEqual(len([s for s in result if s["source"] in fetcher.PRESERVED_SOURCES]), 3)
        self.assertEqual(len(added), fetcher.MAX_TOTAL)
        self.assertEqual(result[:3], built[:3])


def generated(index, source="directory"):
    return {"id": f"gen-{index}", "name": f"Directory {index}",
            "url": f"https://directory.example/{index}", "category": "tamil",
            "verified": True, "votes": 0, "order": 0, "source": source}


class RefreshOnlyAddsTest(unittest.TestCase):
    """A refresh adds new stations. It never changes, moves or removes one that is there.

    The list is reviewed and audited by hand: catalogue-audit-receipt.json records its results
    by position, retained-station-ids.json pins every id, and the owner's rule is that an
    availability check must not remove a saved station. Until 14 December 2026 the fetcher
    rebuilt the file. That deleted 240 stations on 1 December; after reviewed rows were
    preserved it still dropped the reviewer's notes on "Punnagai Radio", so the refresh
    workflow stopped with "evidence 83->82" in eight runs from 5 to 14 December.
    """

    SEED = ROOT / "radio/src/main/assets/stations_seed.json"

    def setUp(self):
        self.fetcher = load_fetcher()
        self.tempdir = tempfile.TemporaryDirectory()
        self.addCleanup(self.tempdir.cleanup)

    def test_previous_rows_stay_in_place_and_new_rows_follow(self):
        previous = [generated(1), reviewed("https://reviewed.example/a"), generated(2)]
        built = [generated(9), generated(2), generated(8)]
        result, added = self.fetcher.merge_into_previous(previous, built)
        self.assertEqual(result[:3], previous)
        self.assertIs(result[0], previous[0])
        self.assertEqual([row["id"] for row in added], ["gen-9", "gen-8"])
        self.assertEqual(result[3:], added)

    def test_a_stream_already_listed_is_not_added_again(self):
        listed = dict(generated(1), url="http://example.test:5206/;stream.mp3")
        for url, station_id in (
                ("http://example.test:5206/;stream.mp3", "other-1"),   # same address
                ("HTTP://EXAMPLE.TEST:5206/;stream.mp3/", "other-2"),  # same after tidying
                ("https://example.test:5206/", "other-3"),             # the Shoutcast alias
                ("https://moved.example/new", "gen-1")):               # same directory id
            with self.subTest(url=url):
                candidate = dict(generated(7), url=url, id=station_id)
                result, added = self.fetcher.merge_into_previous([listed], [candidate])
                self.assertEqual(added, [])
                self.assertEqual(result, [listed])

    def test_one_new_stream_is_not_added_twice_in_one_refresh(self):
        first = dict(generated(7), url="http://example.test:9000/;", id="a")
        second = dict(generated(8), url="https://example.test:9000/", id="b")
        result, added = self.fetcher.merge_into_previous([generated(1)], [first, second])
        self.assertEqual(added, [first])

    def test_generated_rows_stop_at_the_limit_and_reviewed_rows_do_not_count(self):
        fetcher = self.fetcher
        previous = [generated(index) for index in range(fetcher.MAX_TOTAL - 2)]
        previous += [dict(reviewed(f"https://reviewed.example/{index}"), id=f"r-{index}")
                     for index in range(40)]
        built = [generated(10_000 + index) for index in range(5)]
        result, added = fetcher.merge_into_previous(previous, built)
        self.assertEqual(len(added), 2)
        self.assertEqual(result[:len(previous)], previous)
        full, added = fetcher.merge_into_previous(result, built)
        self.assertEqual(added, [])
        self.assertEqual(full, result)

    def refresh_offline(self, directory_rows, curated_alive=False, room=None, answers=None, alive=None):
        """The real main() on a copy of the shipped seed, with the network replaced.

        Curated streams that are not in the list do not answer unless curated_alive is set.
        `room` sets how many generated rows still fit, whatever the shipped list holds.
        `answers(query)` replaces the directory for every query; `alive(url)` decides each probe.
        """
        import contextlib
        import io
        fetcher = load_fetcher()
        if room is not None:
            fetcher.MAX_TOTAL = self.generated_now() + room
        path = pathlib.Path(self.tempdir.name) / "stations_seed.json"
        path.write_bytes(self.SEED.read_bytes())
        asked = []
        fetcher.fetch = lambda query, retries=2: (
            asked.append(query) or (answers(query) if answers else (directory_rows if len(asked) == 1 else [])))
        fetcher.probe = lambda url, timeout=15: (alive(url) if alive else curated_alive, "stub", url)
        fetcher.time.sleep = lambda seconds: None
        argv = sys.argv
        sys.argv = ["fetch_stations.py", str(path)]
        try:
            with contextlib.redirect_stdout(io.StringIO()) as log:
                fetcher.main()
        finally:
            sys.argv = argv
        return path, log.getvalue()

    def generated_now(self):
        shipped = json.loads(self.SEED.read_text(encoding="utf-8"))["stations"]
        return sum(1 for s in shipped if s.get("source") not in self.fetcher.PRESERVED_SOURCES)

    def directory_row(self, index, **changes):
        row = {"stationuuid": f"new-uuid-{index}", "name": f"New Tamil FM {index}",
               "url": f"https://new.example/{index}", "codec": "MP3", "lastcheckok": 1,
               "votes": 100 - index, "language": "tamil", "countrycode": "IN",
               "tags": "tamil", "bitrate": 128}
        row.update(changes)
        return row

    def test_a_refresh_with_nothing_new_leaves_the_file_untouched(self):
        """Also when the directory returns every station again, with other data."""
        shipped = json.loads(self.SEED.read_text(encoding="utf-8"))["stations"]
        again = [self.directory_row(index, stationuuid=station["id"], url=station["url"],
                                    name=station["name"] + " (renamed)", lastcheckok=0)
                 for index, station in enumerate(shipped)
                 if station.get("source") in ("directory", "directory-probe")]
        self.assertGreater(len(again), 400)
        for rows in ([], again):
            with self.subTest(directory_rows=len(rows)):
                # Room for ten, so the directory really is asked and its answer really is refused.
                path, log = self.refresh_offline(rows, room=10)
                self.assertEqual(path.read_bytes(), self.SEED.read_bytes())
                self.assertIn("nothing to add", log)

    def test_a_refresh_appends_new_stations_and_changes_nothing_else(self):
        before = json.loads(self.SEED.read_text(encoding="utf-8"))
        room = 7
        offered = [self.directory_row(index) for index in range(room + 5)]
        # One more that is the same stream as a listed station under another address form.
        listed = before["stations"][0]
        offered.insert(0, self.directory_row(999, url=listed["url"] + "/"))
        path, log = self.refresh_offline(offered, room=room)
        after = json.loads(path.read_text(encoding="utf-8"))

        count = len(before["stations"])
        self.assertEqual(after["stations"][:count], before["stations"],
                         "a station that was in the list was changed, moved or removed")
        added = after["stations"][count:]
        self.assertEqual(len(added), room)
        self.assertEqual({row["source"] for row in added}, {"directory"})
        self.assertNotIn(listed["url"] + "/", [row["url"] for row in added])
        self.assertEqual(after["total"], len(after["stations"]))
        self.assertEqual(after["verifiedCount"],
                         sum(1 for s in after["stations"] if s.get("verified", True)))
        expected = {}
        for station in after["stations"]:
            expected[station["category"]] = expected.get(station["category"], 0) + 1
        self.assertEqual(after["counts"], expected)
        self.assertEqual(after["source"], before["source"])
        self.assertTrue(after["note"].startswith(before["note"]))
        self.assertIn(self.fetcher.REFRESH_NOTE, after["note"])
        self.assertEqual(sorted(after), sorted(before))
        self.assertTrue(path.read_text(encoding="utf-8").endswith("}\n"))

        ids = [s["id"] for s in after["stations"]]
        self.assertEqual(len(ids), len(set(ids)))
        self.assertEqual(path.read_text(encoding="utf-8").count(self.fetcher.REFRESH_NOTE), 1)

    def test_a_wrong_codec_label_does_not_let_a_foreign_station_in(self):
        """Run 49324977376: a station refused for its name came in through the codec re-check."""
        mexican = self.directory_row(1, name="LOKURA FM 104.5 (Colima) - 104.5 FM - XHTTT-FM", codec="ASP",
                                     language="spanish", countrycode="MX", tags="colima,entretenimiento",
                                     url="https://mx.example/lokura")
        tamil = self.directory_row(2, name="Oli FM", codec="ASP", language="", countrycode="CA", tags="",
                                   url="https://ca.example/oli")
        path, log = self.refresh_offline(
            [], room=5,
            answers=lambda query: [mexican, tamil] if query.get("name") == "oli" else [],
            alive=lambda url: url.endswith(("/lokura", "/oli")))
        added = json.loads(path.read_text(encoding="utf-8"))["stations"][self.count_now():]
        self.assertEqual([row["name"] for row in added], ["Oli FM"], log[-600:])
        self.assertEqual(added[0]["source"], "directory-probe")

    def count_now(self):
        return len(json.loads(self.SEED.read_text(encoding="utf-8"))["stations"])

    def test_a_full_list_takes_nothing_however_much_the_directory_offers(self):
        offered = [self.directory_row(index) for index in range(30)]
        path, log = self.refresh_offline(offered, room=0)
        self.assertEqual(path.read_bytes(), self.SEED.read_bytes())
        self.assertIn("the list is full", log)
        # ... and nothing is asked or probed for a list that can take nothing.
        self.assertNotIn("-> ", log)
        self.assertNotIn("curated streams answered", log)

    def test_a_curated_stream_that_answers_now_is_added_once(self):
        before = json.loads(self.SEED.read_text(encoding="utf-8"))
        path, log = self.refresh_offline([], curated_alive=True, room=5)
        after = json.loads(path.read_text(encoding="utf-8"))
        count = len(before["stations"])
        self.assertEqual(after["stations"][:count], before["stations"])
        added = after["stations"][count:]
        self.assertEqual(len(added), 5)
        self.assertTrue(all(row["source"] == "curated" for row in added))
        listed = {self.fetcher.endpoint_key(s["url"]) for s in before["stations"]}
        for row in added:
            self.assertNotIn(self.fetcher.endpoint_key(row["url"]), listed)

    def test_a_first_run_without_a_file_still_builds_one(self):
        import contextlib
        import io
        fetcher = load_fetcher()
        path = pathlib.Path(self.tempdir.name) / "new" / "stations_seed.json"
        fetcher.fetch = lambda query, retries=2: [self.directory_row(1), self.directory_row(2)]
        fetcher.probe = lambda url, timeout=15: (False, "stub", url)
        fetcher.time.sleep = lambda seconds: None
        argv = sys.argv
        sys.argv = ["fetch_stations.py", str(path)]
        try:
            with contextlib.redirect_stdout(io.StringIO()):
                fetcher.main()
        finally:
            sys.argv = argv
        written = json.loads(path.read_text(encoding="utf-8"))
        self.assertEqual(written["total"], 2)
        self.assertNotIn(fetcher.REFRESH_NOTE, written["note"])


class NameSearchTrustTest(unittest.TestCase):
    """A station is Tamil because of what it is called, not because of letters inside a word.

    The search for "oli" (ஒலி) returned Mexican stations of "Radiópolis" and of the city of
    Colima; nine of them and a Greek one are in the list audited on 28 November 2026 under Tamil
    FM, and the first refresh of 14 December 2026 brought four more before this rule existed.
    """

    def setUp(self):
        self.fetcher = load_fetcher()

    def row(self, name, country, language="", tags=""):
        return {"name": name, "countrycode": country, "language": language, "tags": tags,
                "lastcheckok": 1, "codec": "MP3", "url": "https://example.invalid/" + name.replace(" ", "-")}

    def verdict(self, row, searched):
        return self.fetcher.usable(row, "tamil_fm", False, True, searched)

    def test_letters_inside_another_word_are_not_a_name(self):
        for name, country in (("LOKURA FM 104.5 (Colima) - 104.5 FM - XHTTT-FM", "MX"),
                              ("LA Q 940 (CDMX) - 940 AM - XEQ-AM - Radiópolis", "MX"),
                              ("Alexandroupolis Dee Jay 94.8", "GR"),
                              # Being in India does not make a station Tamil (run 49326413520).
                              ("Maayboli Marathi", "IN")):
            self.assertEqual(self.verdict(self.row(name, country), "oli"),
                             (False, "name-inside-another-word"), name)

    def test_a_station_really_called_that_is_kept(self):
        for name, country, searched in (("Oli FM", "CA", "oli"), ("Jaffna Radio", "CA", "jaffna"),
                                        ("Raaga FM 90's Hits", "GB", "raaga"), ("OLI 96.8", "AE", "oli"),
                                        ("Minnal-FM", "GB", "minnal")):
            self.assertEqual(self.verdict(self.row(name, country, "english"), searched), (True, "ok"), name)

    def test_a_longer_search_word_may_begin_a_word_of_the_name(self):
        for name, searched in (("AIR Raagam", "raaga"), ("MinnalFM", "minnal"), ("Shakthifm Colombo", "shakthi")):
            self.assertEqual(self.verdict(self.row(name, "DE"), searched), (True, "ok"), name)
        # ... but not end one, and a short word gets no such allowance.
        self.assertEqual(self.verdict(self.row("Anuraaga Hits", "IN"), "raaga"), (False, "name-inside-another-word"))
        self.assertEqual(self.verdict(self.row("Olimpica Stereo", "CO"), "oli"), (False, "name-inside-another-word"))

    def test_a_station_that_says_it_is_tamil_needs_no_name(self):
        row = self.row("Thamizholi", "DE", "tamil")
        self.assertEqual(self.verdict(row, "oli"), (True, "ok"))
        self.assertEqual(self.fetcher.usable(self.row("Radio Colima", "MX", "spanish"), "tamil", False, False, None),
                         (False, "not-tamil"))

    def test_every_station_a_refresh_added_is_tamil_for_a_reason(self):
        """Rows after the audited list are refresh additions; the audited rows are not judged here."""
        receipt = json.loads((ROOT / "tools/radio_reference/catalogue-audit-receipt.json").read_text(encoding="utf-8"))
        shipped = json.loads((ROOT / "radio/src/main/assets/stations_seed.json").read_text(encoding="utf-8"))
        added = shipped["stations"][receipt["shippedChecked"]:]
        for station in added:
            if not station["category"].startswith("tamil") or self.fetcher.tamil_evidence(station):
                continue
            named = any(self.fetcher.searched_name_is_a_word(station, word) for word in self.fetcher.NAME_IMPLIES_TAMIL)
            self.assertTrue(named, f"{station['name']} ({station.get('countryCode')}) is listed under {station['category']}")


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

    def test_the_refresh_fails_when_a_listed_station_is_changed_moved_or_removed(self):
        body = self.guard_body()
        self.assertIn('new["stations"][:len(head)] != head', body)
        self.assertIn("A refresh may only add stations.", body)

    def steps(self):
        """(name, text) of each step, read as text: this file also runs inside the refresh
        job, where PyYAML is not installed."""
        text = self.WORKFLOW.read_text(encoding="utf-8").split("\n    steps:", 1)[1]
        parts = text.split("\n      - name: ")
        return [(part.split("\n", 1)[0].strip(), part) for part in parts[1:]]

    def test_the_guard_can_see_the_history_it_compares_with(self):
        """Without fetch-depth 0 the checkout holds one commit and "history" is HEAD alone."""
        checkout = next(body for name, body in self.steps() if "actions/checkout@" in body)
        self.assertRegex(checkout, r"\n\s+with:\n(\s+#[^\n]*\n)*\s+fetch-depth: 0\n")

    def test_the_list_is_tested_before_it_is_committed(self):
        """The push uses the workflow token and starts no check; the job must check itself."""
        names = [name for name, _ in self.steps()]
        tests = names.index("Run the station list's own tests on the result")
        self.assertLess(names.index("Fetch the station directory"), tests)
        self.assertLess(tests, names.index("Commit if anything changed"))
        run = self.steps()[tests][1]
        for name in ("test_station_refresh_preservation.py", "test_radio_reference_catalogue.py",
                     "test_radio_search_news_regressions.py"):
            self.assertIn(name, run)
        self.assertIn("set -o pipefail", run)
        self.assertNotIn("continue-on-error", run)

    def test_this_file_needs_nothing_that_the_refresh_job_lacks(self):
        """The job runs these tests with a bare Python; an import of PyYAML would stop it."""
        for name in ("test_station_refresh_preservation.py", "test_radio_reference_catalogue.py",
                     "test_radio_search_news_regressions.py"):
            source = (ROOT / "tools/tests" / name).read_text(encoding="utf-8")
            self.assertNotRegex(source, r"(?m)^\s*(import|from) yaml\b", name)

    def test_the_guard_actually_runs_and_passes_on_the_shipped_seed(self):
        """Extract and execute it, so a syntax error is caught here and not on the 1st."""
        import subprocess
        import tempfile
        import textwrap
        with tempfile.TemporaryDirectory() as tmp:
            # Use a committed fixture: an intentional catalogue edit in the working tree
            # must not be mistaken for a monthly refresh that changed committed rows.
            fixture = pathlib.Path(tmp)
            seed = fixture / "radio/src/main/assets/stations_seed.json"
            seed.parent.mkdir(parents=True)
            seed.write_bytes((ROOT / "radio/src/main/assets/stations_seed.json").read_bytes())
            subprocess.run(["git", "init", "-q"], cwd=fixture, check=True)
            subprocess.run(["git", "add", str(seed.relative_to(fixture))], cwd=fixture, check=True)
            subprocess.run(["git", "-c", "user.name=Radio test", "-c", "user.email=radio@example.invalid",
                            "commit", "-qm", "seed fixture"], cwd=fixture, check=True)
            script = fixture / "guard.py"
            script.write_text(textwrap.dedent(self.guard_body()), encoding="utf-8")
            result = subprocess.run([sys.executable, str(script)],
                                    cwd=fixture, capture_output=True, text=True)
            altered = json.loads(seed.read_text(encoding="utf-8"))
            altered["stations"][0]["name"] += " changed"
            seed.write_text(json.dumps(altered), encoding="utf-8")
            rejected = subprocess.run([sys.executable, str(script)],
                                      cwd=fixture, capture_output=True, text=True)
            self.assertNotEqual(0, rejected.returncode)
            self.assertIn("A refresh may only add stations.", rejected.stdout)
        self.assertEqual(0, result.returncode,
                         f"the refresh guard fails on the shipped seed:\n{result.stderr[-2000:]}")
        self.assertIn("Baseline for comparison:", result.stdout)
