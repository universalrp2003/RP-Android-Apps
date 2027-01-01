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
            self.assertIn(row["category"], {"fuel", "bullion", "grocery", "produce"})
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
        """A per-10 g row in a table is read from its own row and scaled. The old loose tail
        accepted only "per g", so a number the page legitimately quoted per 10 g was read as
        nothing, and the old anchor could not step over the "(916)" purity bracket."""
        page = "<table><tr><td>Gold 22K (916)</td><td>₹73,000</td><td>per 10 g</td></tr></table>"
        self.assertEqual(7300.0, f.table_price("gold_22k", page))
        page24 = "<table><tr><td>Gold Rate 24K (999)</td><td>₹79,565</td><td>per 10 grams</td></tr></table>"
        self.assertEqual(7956.5, f.table_price("gold_24k", page24))

    def test_a_per_kilogram_silver_page_produces_a_per_gram_price(self):
        page = "<tr><td>Silver</td><td>₹92,000</td><td>per 1 kg</td></tr>"
        self.assertEqual(92.0, f.table_price("silver", page))

    def test_a_bullion_number_in_prose_without_a_table_row_is_not_invented(self):
        # The row is what separates "₹73,000 per 10 g" in Gold 916's own row from any other 73,000
        # on the page. Prose near the word gold is not a quote, for the generic parser or IBJA's.
        prose = "<p>22K gold ₹73,000 for the month</p>"
        self.assertIsNone(f.table_price("gold_22k", prose))
        self.assertIsNone(f.parse_ibja_price("gold_22k", prose))

    def test_scaled_bullion_still_has_to_clear_its_own_range(self):
        # 730,000 per 10 g scales to 73,000 per gram, which is not a gold price in this country, so
        # the scaling must not become a licence to publish nonsense.
        self.assertFalse(f.sane("gold_22k", f.per_gram("gold_22k", 730_000.0)))

    def test_bullion_prefers_tamil_nadu_retail_with_ibja_as_fallback(self):
        # TN retail (BankBazaar) is asked first when it answers cleanly; IBJA's structured table
        # is the fallback that is known to answer from GitHub Actions. The reverse order would put
        # ex-GST wholesale rates in front of the retail rates a TN buyer actually pays.
        for key in ("gold_22k", "gold_24k", "silver"):
            loose_urls = [url for url, _ in f.SOURCES[key]]
            table_urls = [url for url, _ in f.TABLE_SOURCES[key]]
            self.assertTrue(any("bankbazaar.com" in url for url in loose_urls), key)
            self.assertEqual([f.IBJA], table_urls, key)
            endpoints = f._endpoints(key)
            self.assertIn("bankbazaar.com", endpoints[0][0], key)
            self.assertTrue(any(mode == "ibja" for _, mode, _ in endpoints), key)

    def test_small_onion_is_read_from_the_trichy_row_and_its_spellings(self):
        urls = [url for url, _ in f.TABLE_SOURCES["small_onion"]]
        self.assertEqual(f.TRICHY, urls[0])
        self.assertIn(f.DINDIGUL, urls)
        self.assertIn(f.ODDANCHATRAM, urls)
        self.assertNotIn(f.FCAI, urls)  # FCAI carries no small onion; that absence made it null
        # A mandi row written as a table (the old loose pattern needed the price within 40
        # characters of the words and matched nothing on the page that was actually there).
        row = "<table><tr><td>Small Onion</td><td>45</td><td>60</td></tr></table>"
        self.assertEqual(45.0, f.table_price("small_onion", row))
        sambar = "<table><tr><td>Sambar Onion (per kg)</td><td>₹ 58.00</td></tr></table>"
        self.assertEqual(58.0, f.table_price("small_onion", sambar))

    def test_the_tamil_labels_match_what_the_app_speaks(self):
        """The producer writes the label into the file too, so both copies have to be right."""
        self.assertEqual("உருளைக்கிழங்கு", f.CATALOG["potato"]["label_ta"])
        self.assertEqual("சின்ன வெங்காயம்", f.CATALOG["small_onion"]["label_ta"])
        self.assertEqual("வெங்காயம்", f.CATALOG["onion"]["label_ta"])
        # The v3.25-ahead rows carry exactly the labels the brief fixed for them.
        self.assertEqual("முருங்கைக்காய்", f.CATALOG["drumstick"]["label_ta"])
        self.assertEqual("தேங்காய்", f.CATALOG["coconut"]["label_ta"])
        self.assertEqual("Drumstick", f.CATALOG["drumstick"]["label_en"])
        self.assertEqual("Coconut", f.CATALOG["coconut"]["label_en"])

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
        # Producer-only keys are deliberate: drumstick/coconut publish ahead of app v3.25, which
        # v3.24 ignores by keeping only its own SPEAKABLE_KEYS. Pin the set so no further silent
        # drift can sneak in, and hold every app-labelled key to the checks below.
        self.assertEqual({"drumstick", "coconut"}, set(f.CATALOG) - set(english))
        for key in english:
            meta = f.CATALOG[key]
            self.assertIn(key, tamil, key)
            self.assertTrue(meta["label_en"].strip() and meta["label_ta"].strip(), key)
        for key in ("drumstick", "coconut"):
            meta = f.CATALOG[key]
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
    boundary. The producer now parses mandi tables row-by-row (Trichy first, FCAI last) and
    `validate()` refuses to publish a number that three grocery/produce items share from one source: a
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

    def test_trichy_is_asked_before_the_all_india_authority_table(self):
        # 2027-01-01: the FCAI All-India average under-reported TN retail (potato ₹22 against
        # Trichy retail ₹31–36), so the central-TN mandi pages go first and FCAI is last resort.
        for key in ("tomato", "onion", "potato"):
            urls = [url for url, _ in f.TABLE_SOURCES[key]]
            self.assertEqual(f.TRICHY, urls[0], key)
            self.assertEqual(f.DINDIGUL, urls[1], key)
            self.assertEqual(f.FCAI, urls[-1], key)

    def test_the_mandi_row_form_still_reads_when_the_authority_page_has_nothing(self):
        page = "<table><tr><td>Tomato</td><td>38</td><td>52</td></tr></table>"
        self.assertEqual(38.0, f.table_price("tomato", page))

    def test_vegetables_have_no_loose_cross_row_regex_fallback(self):
        # A name that is not a row label must read as nothing, never steal a neighbouring cell:
        # vegetables are structured-table only, with FCAI's own table as the last structured source.
        for key in ("tomato", "onion", "small_onion", "potato", "drumstick", "coconut",
                    "rice", "dal", "oil"):
            self.assertNotIn(key, f.SOURCES, key)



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


def mandi_page(rows):
    """A vegetablemarketprice-shaped page: image cell, Tamil-glossed label, Price, Retail, Units."""
    body = "".join(
        f'<tr><td><img src="x.png" alt="{name}"></td><td>{name} ({tamil})</td>'
        f'<td>₹{price}</td><td>₹{retail}</td><td>1kg</td></tr>'
        for name, tamil, price, retail in rows)
    return ("<table><tr><th></th><th>Vegetable</th><th>Price</th><th>Retail Price</th>"
            f"<th>Units</th></tr>{body}</table>")


class StructuredTamilNaduTables(unittest.TestCase):
    """2027-01-01 live failures, pinned as fixtures: wrong silver, null gold, All-India vegetables.

    The Trichy/Dindigul figures below are the pages' own 2027-01-01 rows, and the IBJA figures
    its 2027-01-01 AM table — a regression here is a regression in what the phone would say.
    """

    TRICHY_ROWS = [
        ("Onion Big", "பெரிய வெங்காயம்", 35, "39 - 46"),
        ("Onion Small", "சின்ன வெங்காயம்", 70, "77 - 91"),
        ("Tomato", "தக்காளி", 26, "29 - 34"),
        ("Potato", "உருளைக்கிழங்கு", 28, "31 - 36"),
        ("Drumsticks", "முருங்கைக்காய்", 70, "77 - 91"),
        ("Coconut", "தேங்காய்", 65, "72 - 85"),
        ("Onion Green", "பச்சை வெங்காயம்", 33, "36 - 43"),
    ]

    def test_trichy_retail_column_is_read_per_row(self):
        page = mandi_page(self.TRICHY_ROWS)
        for key, expected in (("onion", 39.0), ("small_onion", 77.0), ("tomato", 29.0),
                              ("potato", 31.0), ("drumstick", 77.0), ("coconut", 72.0)):
            self.assertEqual(expected, f.table_price(key, page, prefer_retail=True), key)

    def test_onion_big_and_onion_small_never_collide(self):
        # The whole point of parsing rows: `onion` must land on Onion Big's row and
        # `small_onion` on Onion Small's, in both columns, with Onion Green matching neither.
        page = mandi_page(self.TRICHY_ROWS)
        self.assertEqual(39.0, f.table_price("onion", page, prefer_retail=True))
        self.assertEqual(77.0, f.table_price("small_onion", page, prefer_retail=True))
        self.assertEqual(35.0, f.table_price("onion", page))
        self.assertEqual(70.0, f.table_price("small_onion", page))
        # A page whose only onion row is the small one must not satisfy plain `onion` at all.
        only_small = mandi_page([self.TRICHY_ROWS[1]])
        self.assertIsNone(f.table_price("onion", only_small, prefer_retail=True))
        self.assertEqual(77.0, f.table_price("small_onion", only_small, prefer_retail=True))

    def test_dindigul_page_shape_parses_the_same_way(self):
        page = mandi_page([
            ("Onion Big", "பெரிய வெங்காயம்", 34, "37 - 44"),
            ("Onion Small", "சின்ன வெங்காயம்", 63, "69 - 82"),
            ("Potato", "உருளைக்கிழங்கு", 29, "32 - 38"),
            ("Drumsticks", "முருங்கைக்காய்", 60, "66 - 78"),
            ("Coconut", "தேங்காய்", 62, "68 - 81"),
        ])
        self.assertEqual(37.0, f.table_price("onion", page, prefer_retail=True))
        self.assertEqual(69.0, f.table_price("small_onion", page, prefer_retail=True))
        self.assertEqual(32.0, f.table_price("potato", page, prefer_retail=True))
        self.assertEqual(66.0, f.table_price("drumstick", page, prefer_retail=True))
        self.assertEqual(68.0, f.table_price("coconut", page, prefer_retail=True))

    def test_retail_column_falls_back_to_the_same_rows_price_cell(self):
        page = mandi_page([("Potato", "உருளைக்கிழங்கு", 28, "-")])
        self.assertEqual(28.0, f.table_price("potato", page, prefer_retail=True))

    def test_unclosed_cells_and_nested_markup_still_parse_as_rows(self):
        page = "<table><tr><td><span>Onion <b>Small</b></span><td>₹70<td>77 - 91</table>"
        self.assertEqual(70.0, f.table_price("small_onion", page))
        self.assertIsNone(f.table_price("onion", page))

    def test_oddanchatram_spellings_stay_separate(self):
        page = """<table><tr><th>Variety</th><th>Quantity</th><th>Price</th></tr>
        <tr><td>Bangalore Tomato (Bangalore Thakkali)</td><td>1 Kg</td><td>45.00</td></tr>
        <tr><td>Onion (Vengayam)</td><td>1 Kg</td><td>25.00</td></tr>
        <tr><td>Onion (Small) (Chinna Vengayam)</td><td>1 Kg</td><td>70.00</td></tr>
        <tr><td>Potato (Urulaikilangu)</td><td>1 Kg</td><td>20.00</td></tr>
        <tr><td>Drumstick (Murungakkai)</td><td>1 Kg</td><td>60.00</td></tr>
        <tr><td>Tomato (Thakkali)</td><td>1 Kg</td><td>40.00</td></tr></table>"""
        self.assertEqual(25.0, f.table_price("onion", page))          # not the small onion's ₹70
        self.assertEqual(70.0, f.table_price("small_onion", page))    # not the big onion's ₹25
        self.assertEqual(40.0, f.table_price("tomato", page))         # plain tomato, not Bangalore's
        self.assertEqual(20.0, f.table_price("potato", page))         # the "1 Kg" quantity is not a price
        self.assertEqual(60.0, f.table_price("drumstick", page))      # singular spelling

    def test_drumstick_and_coconut_are_produce_keys_with_mandi_sources(self):
        for key, label_en in (("drumstick", "Drumstick"), ("coconut", "Coconut")):
            meta = f.CATALOG[key]
            self.assertEqual("produce", meta["category"], key)
            self.assertEqual("₹/kg", meta["unit"], key)
            self.assertEqual(label_en, meta["label_en"], key)
            self.assertIn(key, f.SANITY, key)
        self.assertEqual([f.TRICHY, f.DINDIGUL],
                         [url for url, _ in f.TABLE_SOURCES["coconut"]])
        self.assertNotIn(f.FCAI, [url for url, _ in f.TABLE_SOURCES["drumstick"]])

    def test_livechennai_boiled_rice_and_thuvaram_dal_by_exact_row(self):
        page = """<table><tr><td>Name</td><td>Price (Rs)</td></tr>
        <tr><td>Kadalai Paruppu - Dhal - Gram (1 Kg) :</td><td>120.00</td></tr>
        <tr><td>Thuvaram paruppu - Dhal - Toor (1 Kg) :</td><td>149.00</td></tr>
        <tr><td>Rice - Basmathi (1 Kg) :</td><td>250.00</td></tr>
        <tr><td>Rice - Karnataka Ponni (1 Kg) :</td><td>700.00</td></tr>
        <tr><td>Rice - Boiled (1 Kg) :</td><td>90.00</td></tr></table>"""
        self.assertEqual(90.0, f.table_price("rice", page))    # boiled, not basmathi/ponni
        self.assertEqual(149.0, f.table_price("dal", page))    # thuvaram/toor, not gram dal ₹120

    def test_fcai_fallback_dal_is_tur_arhar_not_the_gram_dal_above_it(self):
        page = """<table><tr><th>Commodity</th><th>Prices</th></tr>
        <tr><td>Rice</td><td>48.4</td></tr>
        <tr><td>Gram Dal</td><td>96.62</td></tr>
        <tr><td>Tur/Arhar Dal</td><td>137.05</td></tr></table>
        <table><tr><th>Commodity</th><th>Prices</th></tr>
        <tr><td>Groundnut Oil (Packed)</td><td>212.28</td></tr></table>"""
        self.assertEqual(48.4, f.table_price("rice", page))
        self.assertEqual(137.05, f.table_price("dal", page))   # the live ₹96.83 was gram dal's row
        self.assertEqual(212.28, f.table_price("oil", page))

    # -- IBJA -----------------------------------------------------------------

    IBJA_MAIN = """<table><tr><th>Purity</th><th>AM</th><th>PM</th></tr>
    <tr><td>Gold 999</td><td>123675</td><td>123841</td></tr>
    <tr><td>Gold 995</td><td>123180</td><td>123345</td></tr>
    <tr><td>Gold 916</td><td>113286</td><td>113438</td></tr>
    <tr><td>Silver 999</td><td>147850</td><td>147825</td></tr>
    <tr><td>Platinum 999</td><td>51860</td><td>53907</td></tr></table>"""

    IBJA_HISTORY = """<table><tr><td></td><td>999</td><td>995</td><td>916</td><td>750</td>
    <td>585</td><td>Silver 999</td><td>Platinum 999</td></tr>
    <tr><td>31/12/2026</td><td>123791</td><td>123295</td><td>113393</td><td>92843</td>
    <td>72418</td><td>147008</td><td>50883</td></tr>
    <tr><td>30/12/2026</td><td>123766</td><td>123270</td><td>113370</td><td>92825</td>
    <td>72403</td><td>145860</td><td>52278</td></tr></table>"""

    def test_ibja_916_and_999_rows_are_gold_22k_and_24k_per_gram(self):
        # IBJA never prints "22K"/"24K" beside these rates — 916 is 22K and 999 is 24K, per 10 g.
        self.assertEqual(11328.6, f.parse_ibja_price("gold_22k", self.IBJA_MAIN))
        self.assertEqual(12367.5, f.parse_ibja_price("gold_24k", self.IBJA_MAIN))
        self.assertEqual(147.85, f.parse_ibja_price("silver", self.IBJA_MAIN))

    def test_ibja_history_is_read_by_column_from_the_newest_dated_row_only(self):
        self.assertEqual(11339.3, f.parse_ibja_price("gold_22k", self.IBJA_HISTORY))
        self.assertEqual(12379.1, f.parse_ibja_price("gold_24k", self.IBJA_HISTORY))
        self.assertEqual(147.008, f.parse_ibja_price("silver", self.IBJA_HISTORY))

    def test_an_unrelated_230420_cell_can_never_become_the_silver_price(self):
        """Regression for the live ₹230.42/g: 230420 sat on the IBJA page outside Silver 999's
        own row/column and the loose regex divided it by 1000 and published it as per-gram silver."""
        page = (self.IBJA_MAIN
                + "<table><tr><td>Unrelated notice</td><td>230420</td></tr></table>"
                + self.IBJA_HISTORY.replace("145860", "230420"))  # older dated row carries it now
        silver = f.parse_ibja_price("silver", page)
        self.assertEqual(147.85, silver)
        self.assertNotEqual(230.42, silver)
        # And with the main table gone, the newest dated row still wins over the older 230420.
        history_only = self.IBJA_HISTORY.replace("145860", "230420")
        self.assertEqual(147.008, f.parse_ibja_price("silver", history_only))
        # Prose mentioning silver and a big number — the old pattern's exact input — reads as nothing.
        prose = "<p>Silver 999 ₹230,420 per kg — see notice 230420</p>"
        self.assertIsNone(f.parse_ibja_price("silver", prose))
        self.assertIsNone(f.parse_ibja_price("gold_22k", prose))

    def test_bankbazaar_tamil_nadu_retail_patterns_are_anchored(self):
        gold_page = ("<div>₹ 11,000 ₹ 12,000 weekly graph</div>"
                     "<h2>Gold Rate, Tamil Nadu</h2><div>₹ 11,550/ 1 gram (22K)</div>"
                     "<p>24 Carat Gold Rate in Tamil Nadu (Today &amp; Yesterday) Gram Today "
                     "Yesterday Price Change 1 gram ₹ 12,128 ₹ 12,128 -</p>")
        self.assertEqual(11550.0, f.read_price("gold_22k", gold_page, f.SOURCES["gold_22k"][0][1]))
        self.assertEqual(12128.0, f.read_price("gold_24k", gold_page, f.SOURCES["gold_24k"][0][1]))
        silver_page = ("<div>₹ 150 graph</div><h2>Silver Rate, Tamil Nadu</h2>"
                       "<div>₹ 160/ 1 gram</div>")
        self.assertEqual(160.0, f.read_price("silver", silver_page, f.SOURCES["silver"][0][1]))
        # Without the anchored per-gram shape, graph numbers alone must publish nothing.
        self.assertIsNone(f.read_price("silver", "<div>₹ 150 ₹ 160</div>",
                                       f.SOURCES["silver"][0][1]))

    def test_goodreturns_is_not_a_guessed_source(self):
        # It did not answer the 2027-01-01 probe at all (bot block); IBJA is the bullion fallback
        # known to answer from GitHub Actions. No endpoint may be invented for an unreachable page.
        all_urls = ([url for endpoints in f.SOURCES.values() for url, _ in endpoints]
                    + [url for endpoints in f.TABLE_SOURCES.values() for url, _ in endpoints])
        self.assertFalse(any("goodreturns" in url for url in all_urls), all_urls)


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
