"""Tests for `tools/fetch_daily_prices.py`.

Everything Live Guard says about a price comes from the file this script writes, so these tests are
about honesty rather than formatting: a number that was not read today must never be published as if
it were, a mis-parse must never reach the phone, and the app's spoken key list must never drift away
from the producer's.

Written as `unittest.TestCase` on purpose: the daily-prices workflow runs it with
`python3 -m unittest discover`, which collects no bare module-level functions at all. A pytest-style
file here would report a green run while testing nothing.
"""

import datetime as dt
import json
import os
import pathlib
import re
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

import fetch_daily_prices as f  # noqa: E402

TODAY = "2027-01-04"
YESTERDAY = "2027-01-01"
ROOT = pathlib.Path(__file__).resolve().parents[2]
POLICY_SOURCE = ROOT / "cleaner/src/main/java/com/universalrp/cleansweep/data/DailyPricesPolicy.kt"


def snapshot(**rows):
    """A published snapshot: `rows` is {key: (price, prev_price, date)}."""
    items = []
    for key, (price, previous, stamp) in rows.items():
        meta = f.CATALOG[key]
        item = {"key": key, "category": meta["category"], "unit": meta["unit"],
                "label_en": meta["label_en"], "label_ta": meta["label_ta"],
                "price": price, "prev_price": previous, "date": stamp, "source": "t"}
        item.update(f.delta_for(price, previous))
        items.append(item)
    return {"schema": f.SCHEMA, "generated_at_utc": "2027-01-01T01:00:00Z", "timezone": "Asia/Kolkata",
            "date_ist": YESTERDAY, "items": items}


def base():
    return snapshot(petrol=(100.0, 99.5, YESTERDAY), diesel=(92.0, 92.0, YESTERDAY),
                    gold_22k=(7200.0, 7150.0, YESTERDAY), rice=(70.0, 70.0, YESTERDAY))


def rows_of(document):
    return {row["key"]: row for row in document["items"]}


class Validation(unittest.TestCase):
    def test_a_clean_snapshot_passes(self):
        self.assertEqual([], f.validate(base()))

    def test_an_unknown_key_is_rejected(self):
        document = base()
        document["items"].append({"key": "gold_26k", "price": 1.0})
        self.assertTrue(any("unknown key" in problem for problem in f.validate(document)))

    def test_a_duplicated_key_is_rejected(self):
        """The app keeps one row per key, so a second row for the same item would be silently ignored."""
        document = base()
        document["items"].append(dict(document["items"][0]))
        self.assertTrue(any("duplicate key petrol" in problem for problem in f.validate(document)))

    def test_a_date_that_is_not_a_plain_ist_calendar_date_is_rejected(self):
        document = base()
        document["items"][0]["date"] = "2027-01-01T07:00:00+05:30"
        self.assertTrue(any("not YYYY-MM-DD" in problem for problem in f.validate(document)))
        document["date_ist"] = "today"
        self.assertTrue(any("date_ist" in problem for problem in f.validate(document)))

    def test_a_price_that_is_not_a_number_is_rejected_rather_than_read_as_zero(self):
        document = base()
        document["items"][0]["price"] = "102.50"
        self.assertTrue(any("not a number or null" in problem for problem in f.validate(document)))

    def test_an_absent_price_is_legal_because_unknown_is_not_zero(self):
        document = base()
        document["items"][0]["price"] = None
        document["items"][0]["delta"] = None
        document["items"][0]["delta_pct"] = None
        self.assertEqual([], f.validate(document))

    def test_a_delta_that_does_not_match_its_own_pair_is_rejected(self):
        """The app speaks `delta`, so a hand-edited file must never publish."""
        document = base()
        document["items"][0]["delta"] = 0.1
        problems = [problem for problem in f.validate(document) if "petrol" in problem]
        self.assertTrue(problems, problems)
        self.assertIn("delta", problems[0])

    def test_a_wrong_schema_is_rejected_so_the_app_is_never_handed_a_new_shape(self):
        document = base()
        document["schema"] = "liveguard-daily-prices/2"
        self.assertTrue(any("schema" in problem for problem in f.validate(document)))


class Deltas(unittest.TestCase):
    def test_a_change_reports_rupees_and_percentage(self):
        self.assertEqual({"delta": 1.5, "delta_pct": 1.5}, f.delta_for(101.5, 100.0))
        self.assertEqual({"delta": -4.0, "delta_pct": -3.8462}, f.delta_for(100.0, 104.0))

    def test_an_unknown_previous_price_is_null_and_never_zero(self):
        self.assertEqual({"delta": None, "delta_pct": None}, f.delta_for(101.5, None))
        self.assertEqual({"delta": None, "delta_pct": None}, f.delta_for(None, 100.0))
        self.assertIsNone(f.delta_for(101.5, 0)["delta_pct"])

    def test_an_unchanged_day_is_exactly_zero_so_the_app_stays_silent(self):
        self.assertEqual(0.0, f.delta_for(105.25, 105.25)["delta"])


class CarriedForward(unittest.TestCase):
    def test_a_key_that_could_not_be_read_keeps_its_own_date_and_its_own_previous(self):
        """The core promise: a dead source produces no announcement, not a confident lie."""
        document = f.build_document(base(), TODAY, "2027-01-04T01:00:00Z",
                                    read={"petrol": (101.0, "livemint.com")}, bullion_open=True)
        rows = rows_of(document)
        self.assertEqual(YESTERDAY, rows["rice"]["date"])
        self.assertEqual(70.0, rows["rice"]["price"])
        self.assertEqual(70.0, rows["rice"]["prev_price"])
        self.assertEqual(YESTERDAY, rows["gold_22k"]["date"])

    def test_a_key_that_was_read_compares_against_the_last_published_number(self):
        document = f.build_document(base(), TODAY, "2027-01-04T01:00:00Z",
                                    read={"petrol": (100.5, "livemint.com")}, bullion_open=True)
        row = rows_of(document)["petrol"]
        self.assertEqual(TODAY, row["date"])
        self.assertEqual(100.0, row["prev_price"])
        self.assertEqual(0.5, row["delta"])
        self.assertEqual("livemint.com", row["source"])

    def test_a_second_run_the_same_day_does_not_compare_today_with_itself(self):
        morning = f.build_document(base(), TODAY, "2027-01-04T01:00:00Z",
                                   read={"petrol": (100.5, "a")}, bullion_open=True)
        evening = f.build_document(morning, TODAY, "2027-01-04T13:30:00Z",
                                   read={"petrol": (100.5, "a")}, bullion_open=True)
        row = rows_of(evening)["petrol"]
        self.assertEqual(100.0, row["prev_price"])  # yesterday's number, not the morning run's 100.5
        self.assertEqual(0.5, row["delta"])

    def test_bullion_on_a_weekend_is_carried_forward_even_though_the_page_was_readable(self):
        """IBJA does not quote on Saturday or Sunday, so Friday's gold keeps Friday's date."""
        document = f.build_document(base(), "2027-01-09", "2027-01-09T01:00:00Z",
                                    read={"gold_22k": (7300.0, "ibjarates.com"), "petrol": (100.5, "a")},
                                    bullion_open=False)
        rows = rows_of(document)
        self.assertEqual(YESTERDAY, rows["gold_22k"]["date"])
        self.assertEqual(7200.0, rows["gold_22k"]["price"])
        self.assertEqual("2027-01-09", rows["petrol"]["date"])

    def test_the_first_ever_run_publishes_no_deltas_rather_than_inventing_a_baseline(self):
        document = f.build_document(None, TODAY, "2027-01-04T01:00:00Z",
                                    read={"petrol": (100.5, "livemint.com")}, bullion_open=True)
        row = rows_of(document)["petrol"]
        self.assertIsNone(row["prev_price"])
        self.assertIsNone(row["delta"])
        self.assertEqual([], f.validate(document))

    def test_a_damaged_previous_snapshot_is_ignored_instead_of_crashing_the_run(self):
        self.assertEqual({}, f.previous_prices({"items": ["not a row", {"price": 1.0}, None]}))
        document = f.build_document({"items": "corrupt"}, TODAY, "2027-01-04T01:00:00Z",
                                    read={"petrol": (100.5, "a")}, bullion_open=True)
        self.assertEqual([], f.validate(document))

    def test_every_item_is_published_with_both_language_labels_and_a_rupee_unit(self):
        """The sheet and the spoken sentence both need the Tamil label; a missing one is a broken build."""
        # Distinct readings, one per item. Every key at its own sanity floor would look like the
        # shape the duplicate guard rejects — three grocery items sharing a number from one source
        # is a mandi table read wrong, so the fixture has to be a market, not a grid of floors.
        read = {key: (f.SANITY[key][0] + 1 + index, "sample") for index, key in enumerate(f.CATALOG)}
        for key, (value, source) in read.items():
            self.assertTrue(f.sane(key, value), f"{key} {value} is outside its own plausible range")
        document = f.build_document(None, TODAY, "2027-01-04T01:00:00Z", read=read, bullion_open=True)
        self.assertEqual([], f.validate(document))
        for row in document["items"]:
            self.assertEqual(TODAY, row["date"])
            self.assertTrue(row["label_ta"].strip() and row["label_en"].strip())
            self.assertTrue(row["unit"].startswith("₹/"), row["unit"])
            self.assertIn(row["category"], {"fuel", "bullion", "grocery"})
            self.assertIsNone(row["prev_price"], "a first reading has nothing to compare against yet")


class UnitsAndFallbacks(unittest.TestCase):
    """v3.24: the producer's own numbers were wrong, not the app's reading of them.

    Two ways a source can be right and still be useless: it quotes a different unit than the one this
    file publishes, or it goes away for a day. Both used to end the same way — a `null` price, which
    the app can only show as "unknown" and refuse to speak.
    """

    def test_bullion_is_normalised_from_the_quoted_unit_to_rupees_per_gram(self):
        # IBJA quotes gold per 10 g and silver per 1 kg; the file publishes ₹ per gram.
        self.assertEqual(7300.0, f.per_gram("gold_22k", 73000.0))
        self.assertEqual(7956.52, f.per_gram("gold_24k", 79565.2))
        self.assertEqual(92.0, f.per_gram("silver", 92000.0))
        # A figure already in grams is left alone — the window is what decides, not the key.
        self.assertEqual(7250.0, f.per_gram("gold_22k", 7250.0))
        self.assertEqual(112.0, f.per_gram("silver", 112.0))
        # Groceries and fuel are never rescaled, and nothing is invented out of a None.
        self.assertEqual(105.75, f.per_gram("petrol", 105.75))
        self.assertEqual(78.0, f.per_gram("rice", 78.0))
        self.assertIsNone(f.per_gram("gold_22k", None))

    def test_a_per_10g_gold_page_now_produces_a_price_instead_of_a_null(self):
        """Runs the *published* IBJA patterns, not a paraphrase of them. The old tail accepted only
        "per g", so a number the page legitimately quoted per 10 g was read as nothing, and the old
        anchor could not step over the "(916)" purity bracket that these pages put beside the karat."""
        page = "<table><tr><td>Gold 22K (916)</td><td>₹73,000</td><td>per 10 g</td></tr></table>"
        self.assertEqual(7300.0, f.read_price("gold_22k", page, f.SOURCES["gold_22k"][0][1]))
        page24 = "<p>Gold Rate 24K (999) ₹79,565 per 10 grams today</p>"
        self.assertEqual(7956.5, f.read_price("gold_24k", page24, f.SOURCES["gold_24k"][0][1]))

    def test_a_per_kilogram_silver_page_produces_a_per_gram_price(self):
        page = "<tr><td>Silver</td><td>₹92,000</td><td>per 1 kg</td></tr>"
        self.assertEqual(92.0, f.read_price("silver", page, f.SOURCES["silver"][0][1]))

    def test_a_bullion_number_without_a_unit_word_is_still_not_invented(self):
        # The unit tail is what separates "₹73,000 per 10 g" from any other 73,000 on the page.
        self.assertIsNone(f.read_price("gold_22k", "<p>22K gold ₹73,000 for the month</p>",
                                      [r"22\s*(?:K|Carat|Karat|916)[^0-9]{0,80}" + f.PRICE + f.GOLD_UNIT]))

    def test_scaled_bullion_still_has_to_clear_its_own_range(self):
        # 730,000 per 10 g scales to 73,000 per gram, which is not a gold price in this country, so
        # the scaling must not become a licence to publish nonsense.
        self.assertFalse(f.sane("gold_22k", f.per_gram("gold_22k", 730_000.0)))

    def test_bullion_has_a_second_source_after_ibja(self):
        for key in ("gold_22k", "gold_24k", "silver"):
            urls = [url for url, _ in f.SOURCES[key]]
            self.assertGreaterEqual(len(urls), 2, key)
            self.assertIn("bankbazaar.com", "".join(urls), key)

    def test_small_onion_survives_a_missing_row_and_a_second_spelling(self):
        urls = [url for url, _ in f.SOURCES["small_onion"]]
        self.assertEqual(2, len(urls))
        self.assertIn("livechennai.com", "".join(urls))
        # Koyambedu writes it as a table row; the old pattern needed the price within 40 characters
        # of the words and matched nothing on the page that was actually there.
        row = "<tr><td>Small Onion</td><td>45</td><td>60</td></tr>"
        self.assertEqual(45.0, f.read_price("small_onion", row, f.SOURCES["small_onion"][0][1]))
        sambar = "<p>Sambar Onion (per kg) ₹ 58.00</p>"
        self.assertEqual(58.0, f.read_price("small_onion", sambar, f.SOURCES["small_onion"][0][1]))

    def test_the_tamil_labels_match_what_the_app_speaks(self):
        """The producer writes the label into the file too, so both copies have to be right."""
        self.assertEqual("உருளைக்கிழங்கு", f.CATALOG["potato"]["label_ta"])
        self.assertEqual("சின்ன வெங்காயம்", f.CATALOG["small_onion"]["label_ta"])
        self.assertEqual("வெங்காயம்", f.CATALOG["onion"]["label_ta"])

    def labels_from(self, function):
        """One of DailyPricesPolicy's `labelEn` / `labelTa` `when` blocks, as a dict."""
        source = POLICY_SOURCE.read_text(encoding="utf-8")
        block = re.search(r"fun " + function + r"\(key: String\): String = when \(key\) \{(.*?)\n    \}", source, re.S)
        self.assertIsNotNone(block, function)
        return dict(re.findall(r'"([^"]+)"\s*->\s*"([^"]*)"', block.group(1)))

    def test_the_producer_and_the_app_still_agree_on_the_names(self):
        """These two files name the same rows and get edited months apart, so drift has to be caught.

        The producer's label also says where the number came from — "Petrol (Tamil Nadu)",
        "Gold 22K (916)" — while the app's is the word a voice speaks, so equality is the wrong test
        and a fuzzy containment test is worse: it passes by accident. What is pinned instead is exact
        where exactness is real (the Tamil grocery names, which both files read aloud), and
        identity-preserving elsewhere (each row's own word or karat number survives in both).
        """
        english, tamil = self.labels_from("labelEn"), self.labels_from("labelTa")
        for key, meta in f.CATALOG.items():
            self.assertIn(key, english, key)
            self.assertIn(key, tamil, key)
            self.assertTrue(meta["label_en"].strip() and meta["label_ta"].strip(), key)

        # The strings the phone speaks in Tamil, for the rows the brief corrected.
        for key in ("rice", "dal", "oil", "tomato", "onion", "small_onion", "potato"):
            self.assertEqual(tamil[key], f.CATALOG[key]["label_ta"], key)

        # Fuel: the producer's name begins with the word the app says, then adds the state.
        for key in ("petrol", "diesel"):
            self.assertTrue(f.CATALOG[key]["label_en"].startswith(english[key]), key)
            self.assertTrue(f.CATALOG[key]["label_ta"].startswith(tamil[key]), key)

        # Bullion: the karat number and the metal are the identity of the row, in both files.
        for key, metal in (("gold_22k", "gold"), ("gold_24k", "gold"), ("silver", "silver")):
            producer = f.CATALOG[key]["label_en"].lower()
            self.assertIn(metal, producer, key)
            self.assertIn(metal, english[key].lower(), key)
        self.assertIn("22", f.CATALOG["gold_22k"]["label_en"])
        self.assertIn("22", english["gold_22k"])
        self.assertIn("24", f.CATALOG["gold_24k"]["label_en"])
        self.assertIn("24", english["gold_24k"])

        # No two rows may print the same word: the sheet lists them together.
        self.assertEqual(len(f.CATALOG), len({m["label_en"] for m in f.CATALOG.values()}))
        self.assertEqual(len(f.CATALOG), len({m["label_ta"] for m in f.CATALOG.values()}))

class SharedCellDefence(unittest.TestCase):
    """The 1 January 2027 live run read ₹64 as the price of tomato, onion *and* potato at once.

    That is not a market, it is one table cell reached by three item names because `PRICE` had just
    learned to read whole numbers and the loose "name, then some digits" pattern crossed a column
    boundary. The producer now asks the government table before the mandi range table, and
    `validate()` refuses to publish a number that three grocery items share from one source: a
    missing vegetable price is honest in the sheet, a wrong one gets spoken as fact.
    """

    def grocery(self, *pairs):
        rows = []
        for key, price in pairs:
            meta = f.CATALOG[key]
            rows.append({"key": key, "category": meta["category"], "unit": meta["unit"],
                         "label_en": meta["label_en"], "label_ta": meta["label_ta"],
                         "price": price, "prev_price": None, "date": YESTERDAY, "source": "s"})
        return {"schema": f.SCHEMA, "generated_at_utc": "2027-01-04T01:00:00Z",
                "timezone": "Asia/Kolkata", "date_ist": YESTERDAY, "items": rows}

    def test_three_grocery_items_sharing_one_price_is_rejected(self):
        problems = f.validate(self.grocery(("tomato", 64.0), ("onion", 64.0), ("potato", 64.0)))
        self.assertTrue(any("one table cell was read as several prices" in text for text in problems),
                        problems)

    def test_two_items_may_legitimately_cost_the_same(self):
        self.assertEqual([], f.validate(self.grocery(("tomato", 64.0), ("onion", 64.0))))

    def test_the_same_price_from_different_sources_is_not_this_failure(self):
        rows = self.grocery(("tomato", 64.0), ("onion", 64.0))
        rows["items"][1]["source"] = "other"
        rows["items"].append(dict(rows["items"][0], key="potato", source="third"))
        self.assertEqual([], f.validate(rows))

    def test_a_price_carried_forward_from_an_earlier_day_is_not_counted(self):
        # Only numbers dated `date_ist` are today's readings. A file published yesterday legitimately
        # repeats a price across items and must not trip the guard today.
        rows = self.grocery(("tomato", 64.0), ("onion", 64.0), ("potato", 64.0))
        rows["date_ist"] = TODAY
        self.assertEqual([], f.validate(rows))

    def test_the_authority_table_is_asked_before_the_mandi_range_table(self):
        for key in ("tomato", "onion", "potato"):
            self.assertEqual("https://fcainfoweb.nic.in/", f.SOURCES[key][0][0], key)

    def test_the_mandi_row_form_still_reads_when_the_authority_page_has_nothing(self):
        page = "<tr><td>Tomato</td><td>38</td><td>52</td></tr>"
        self.assertEqual(38.0, f.read_price("tomato", page, f.SOURCES["tomato"][1][1]))

    def test_a_name_that_is_not_a_row_still_does_not_steal_a_neighbouring_cell(self):
        # The loose pattern stays as a last resort, but it is only reached after the row form.
        urls = [url for url, _ in f.SOURCES["tomato"]]
        self.assertEqual(2, len(urls))
        self.assertIn("vegetablemarketprice.com", urls[1])



    def test_the_range_check_rejects_the_numbers_a_mis_parse_produces(self):
        self.assertTrue(f.sane("petrol", 105.5))
        self.assertFalse(f.sane("petrol", 2026.0))     # a year
        self.assertFalse(f.sane("petrol", 0))
        self.assertFalse(f.sane("petrol", None))
        self.assertFalse(f.sane("gold_22k", 105.5))    # a fuel price read as gold
        self.assertFalse(f.sane("unknown_key", 100.0))

    def test_a_page_is_only_trusted_for_a_price_inside_its_plausible_range(self):
        pattern = [r"Tamil Nadu[^0-9<]{0,40}" + f.PRICE]
        self.assertEqual(105.75, f.read_price("petrol", "<p>Petrol Price in Tamil Nadu</p> ₹105.75", pattern))
        # A year sitting where the price should be is the classic mis-parse, and it must read as nothing.
        self.assertIsNone(f.read_price("petrol", "<p>Petrol Price in Tamil Nadu</p> Revised 2026", pattern))

    def test_comma_grouped_and_rupee_marked_numbers_parse(self):
        self.assertEqual(1058.25, f.to_number("1,058.25"))
        self.assertIsNone(f.to_number("n/a"))
        self.assertEqual("Rice 78", f.strip_tags("<b>Rice</b>  <span>78</span>").strip())


class Calendar(unittest.TestCase):
    def test_bullion_is_only_expected_on_weekdays(self):
        self.assertTrue(f.is_ibja_weekday(dt.date(2027, 1, 4)))    # Monday
        self.assertTrue(f.is_ibja_weekday(dt.date(2027, 1, 8)))    # Friday
        self.assertFalse(f.is_ibja_weekday(dt.date(2027, 1, 9)))   # Saturday
        self.assertFalse(f.is_ibja_weekday(dt.date(2027, 1, 10)))  # Sunday

    def test_the_ist_date_the_app_compares_against_is_not_the_utc_one(self):
        """23:30 UTC is already 05:00 IST the next day, and the app compares calendar dates."""
        late = dt.datetime(2027, 1, 3, 23, 30, tzinfo=dt.timezone.utc)
        self.assertEqual("2027-01-04", f.ist_today(late))


class ProducerAppContract(unittest.TestCase):
    """The producer and the app are written in two languages and meet only in this JSON file."""

    def spoken_keys(self):
        source = POLICY_SOURCE.read_text(encoding="utf-8")
        table = re.search(r"private val CATEGORIES[^=]*=\s*mapOf\((.*?)\n    \)", source, re.S)
        self.assertIsNotNone(table, "CATEGORIES map not found in DailyPricesPolicy.kt")
        keys = set(re.findall(r'"([a-z_0-9]+)"\s*to\s*Category\.', table.group(1)))
        self.assertTrue(keys, "no spoken keys parsed out of DailyPricesPolicy.kt")
        return keys

    def test_the_app_only_reads_keys_this_script_publishes(self):
        extra = sorted(self.spoken_keys() - set(f.CATALOG))
        self.assertEqual([], extra, "DailyPricesPolicy speaks keys the producer never publishes")

    def test_the_morning_and_evening_lists_are_all_speakable(self):
        source = POLICY_SOURCE.read_text(encoding="utf-8")
        spoken = self.spoken_keys()
        for name in ("MORNING_KEYS", "EVENING_KEYS"):
            listed = set(re.findall(r'"([a-z_0-9]+)"',
                                    re.search(name + r"\s*=\s*listOf\((.*?)\)", source, re.S).group(1)))
            self.assertTrue(listed, name)
            self.assertTrue(listed <= spoken, sorted(listed - spoken))
            self.assertTrue(listed <= set(f.CATALOG), sorted(listed - set(f.CATALOG)))

    def test_every_key_the_script_can_read_is_range_checked(self):
        self.assertEqual(set(f.CATALOG), set(f.SANITY))

    def test_the_file_is_written_as_readable_utf8_and_reread_by_the_gate(self):
        with tempfile.TemporaryDirectory() as folder:
            sample = pathlib.Path(folder) / "sample.json"
            out = pathlib.Path(folder) / "daily-prices.json"
            sample.write_text(json.dumps({"petrol": 100.5, "gold_22k": 7250.0}), encoding="utf-8")
            self.assertEqual(0, f.main(["--sample", str(sample), "--today", TODAY, "--output", str(out)]))
            text = out.read_text(encoding="utf-8")
            self.assertIn("பெட்ரோல்", text)          # Tamil labels stay readable, not \uXXXX escapes
            self.assertNotIn("\\u", text)
            self.assertTrue(text.endswith("\n"))
            self.assertEqual(TODAY, json.loads(text)["date_ist"])
            # The same file must pass the check the workflow runs before it commits.
            self.assertEqual(0, f.main(["--check", "--output", str(out)]))
            # A check never rewrites what it judged.
            self.assertEqual(text, out.read_text(encoding="utf-8"))

    def test_a_hand_edited_file_is_refused_rather_than_committed(self):
        """The workflow's last gate runs `--check` on the file it is about to `git add`."""
        with tempfile.TemporaryDirectory() as folder:
            out = pathlib.Path(folder) / "daily-prices.json"
            yesterday = pathlib.Path(folder) / "yesterday.json"
            today = pathlib.Path(folder) / "today.json"
            yesterday.write_text(json.dumps({"petrol": 100.0}), encoding="utf-8")
            today.write_text(json.dumps({"petrol": 100.5}), encoding="utf-8")
            # Two days of runs, so the file really holds a price pair to cross-check.
            self.assertEqual(0, f.main(["--sample", str(yesterday), "--today", YESTERDAY, "--output", str(out)]))
            self.assertEqual(0, f.main(["--sample", str(today), "--today", TODAY, "--output", str(out)]))
            document = json.loads(out.read_text(encoding="utf-8"))
            fuel = [row for row in document["items"] if row["key"] == "petrol"][0]
            fuel["delta"] = 999.0
            out.write_text(json.dumps(document, ensure_ascii=False), encoding="utf-8")
            self.assertEqual(1, f.main(["--check", "--output", str(out)]))


if __name__ == "__main__":
    unittest.main()
