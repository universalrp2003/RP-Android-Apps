#!/usr/bin/env python3
"""Writes Live Guard's daily essential-price file, from public price pages, to `daily-prices.json`.

Live Guard can speak a price change, and speaking one that is wrong is worse than speaking none. This
script therefore never guesses a number: every value it publishes was read off a named public page on
a named date, and every value it could not read is carried forward with the date it was actually
published. That last point is the whole design. The app's reader only speaks an item whose own
`date` is today in IST, so a source that is down for a day silently produces no announcement for
that item instead of a confident lie about "today's" gold price.

Accuracy fix (2027-01-01 live run): the old loose cross-row regexes produced three confident lies at
once — silver ₹230.42/g read off an unrelated `230420` cell on `ibjarates.com`, gold 22K/24K `null`
because IBJA labels its rows `916`/`999` purity rather than `22K`/`24K`, and vegetables at All-India
average prices (potato ₹22, rice ₹48, toor dal read as gram dal ₹96) instead of Tamil Nadu retail.
The pages that publish real tables are therefore now parsed as tables, with `html.parser` (stdlib
only): a price can only be taken from a cell in the same `<tr>` row as its commodity label, and for
IBJA only from the purity row/column on the page — never from whatever number happens to follow the
word "Silver" within N characters. Loose regex survives only where a page has no table to parse
(fuel headlines, BankBazaar's Tamil Nadu bullion headline), and there it is anchored to the exact
".../ 1 gram (22K)" / heading-plus-1-gram shapes those pages actually print.

Sources (all public, none of them ours), in the order each item asks them:
  * `bankbazaar.com`            Tamil Nadu (Chennai) retail bullion first when it answers cleanly —
                                ₹/gram incl. the trade's normal quotation (22K ₹11,550/g and silver
                                ₹160/g on 2027-01-01, against IBJA's ex-GST ₹11,343/g and ₹147.9/g) —
                                with `ibjarates.com` structured table parsing as the fallback.
                                `goodreturns.in` was probed the same day and did not answer at all
                                (bot block), so no patterns are guessed for a page that never arrives;
                                IBJA is the fallback that is known to answer from GitHub Actions.
  * `ibjarates.com`             Gold 916 (=22K) / 999 (=24K) per 10 g and Silver 999 per 1 kg, read
                                from the AM/PM purity table row, or — failing that — from the newest
                                dated row of the previous-dates table by column. IBJA publishes on
                                trading weekdays only, while this file publishes ₹ per gram;
                                `per_gram` converts before the range check judges it. Saturday and
                                Sunday are skipped by design, so Friday's numbers simply stay in the
                                file with Friday's date.
  * `vegetablemarketprice.com`  Trichy (Tiruchirappalli, the central-TN benchmark), then Dindigul.
                                Rows are labelled `Onion Big` / `Onion Small` / `Tomato` / `Potato` /
                                `Drumsticks` / `Coconut`, matched as whole labels so big and small
                                onion can never collide. The page prints both a mandi `Price` and a
                                `Retail Price` range; the retail column's first printed number (its
                                lower bound — a published cell, never an invented midpoint) is what
                                this file carries, because the file speaks retail prices.
  * `rates.goldenchennai.com`   Oddanchatram (Dindigul) retail vegetables, third in the chain.
  * `livechennai.com`           Chennai Boiled Rice and Thuvaram (Toor) Dal for rice/dal, by exact
                                row label — never `#`-adjacent variants like Basmathi or gram dal.
  * `fcainfoweb.nic.in`         Government of India (DOCA) All-India averages, now last resort only
                                for the items it carries (it has no small onion, drumstick or
                                coconut at all, which is how small onion published null). Its table
                                is still parsed row-by-row, and its `Tur/Arhar Dal` row specifically
                                — not the gram dal row that precedes it.
  * `livemint.com`,             Petrol and diesel for Tamil Nadu/Chennai, ₹ per litre, revised daily
    `bankbazaar.com`            at 06:00 IST (hence the 06:30 IST schedule). LiveMint is asked first:
                                on the last live Actions run BankBazaar's diesel pattern produced
                                nothing while LiveMint's Chennai/TN rate came through within ±₹1–2
                                of every TN town, so the known-working page goes first.

Each source is fetched independently: one page timing out, moving its markup, or blocking the
request costs that item only, and the next source in its chain is tried. A page's price is also
range-checked before it is used, because a mis-parse (a year, a phone number, a "1,000" that was a
quantity) is exactly what would otherwise be spoken to the owner as a price.

Nothing here identifies anyone. No request carries a cookie, an API key, a device id, a location or
a user agent that differs from a plain browser default, and no user data is read at all — this runs
on a GitHub runner, not on a phone.

Usage:
    python3 tools/fetch_daily_prices.py --output daily-prices.json [--previous OLD.json]
    python3 tools/fetch_daily_prices.py --offline --sample sample.json --output out.json
"""
from __future__ import annotations

import argparse
import datetime as _dt
import json
import pathlib
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import date, datetime, timedelta, timezone
from html.parser import HTMLParser

SCHEMA = "liveguard-daily-prices/1"
IST = timezone(timedelta(hours=5, minutes=30), "Asia/Kolkata")
TIMEOUT_SECONDS = 25
USER_AGENT = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Safari/537.36"

# key -> what the item is, how it is quoted, and which spoken switch owns it.
# `drumstick`/`coconut` (produce) were added 2027-01-01 ahead of Live Guard v3.25: v3.24's reader
# keeps only its own SPEAKABLE_KEYS, so these rows publish now and are silently ignored by the
# current app build until the app learns to speak them. Nothing in `cleaner/` may be touched for this.
CATALOG: dict[str, dict[str, str]] = {
    "petrol":      {"category": "fuel",    "unit": "₹/L",  "label_en": "Petrol (Tamil Nadu)",     "label_ta": "பெட்ரோல் (தமிழ்நாடு)"},
    "diesel":      {"category": "fuel",    "unit": "₹/L",  "label_en": "Diesel (Tamil Nadu)",     "label_ta": "டீசல் (தமிழ்நாடு)"},
    "gold_22k":    {"category": "bullion", "unit": "₹/g",  "label_en": "Gold 22K (916)",          "label_ta": "22 காரட் தங்கம்"},
    "gold_24k":    {"category": "bullion", "unit": "₹/g",  "label_en": "Gold 24K (999)",          "label_ta": "24 காரட் தங்கம்"},
    "silver":      {"category": "bullion", "unit": "₹/g",  "label_en": "Silver 999",              "label_ta": "வெள்ளி"},
    "rice":        {"category": "grocery", "unit": "₹/kg", "label_en": "Rice",                    "label_ta": "அரிசி"},
    "dal":         {"category": "grocery", "unit": "₹/kg", "label_en": "Dal",                     "label_ta": "பருப்பு"},
    "oil":         {"category": "grocery", "unit": "₹/kg", "label_en": "Cooking oil",             "label_ta": "சமையல் எண்ணெய்"},
    "tomato":      {"category": "grocery", "unit": "₹/kg", "label_en": "Tomato",                  "label_ta": "தக்காளி"},
    "onion":       {"category": "grocery", "unit": "₹/kg", "label_en": "Onion",                   "label_ta": "வெங்காயம்"},
    "small_onion": {"category": "grocery", "unit": "₹/kg", "label_en": "Small onion",             "label_ta": "சின்ன வெங்காயம்"},
    "potato":      {"category": "grocery", "unit": "₹/kg", "label_en": "Potato",                  "label_ta": "உருளைக்கிழங்கு"},
    "drumstick":   {"category": "produce", "unit": "₹/kg", "label_en": "Drumstick",               "label_ta": "முருங்கைக்காய்"},
    "coconut":     {"category": "produce", "unit": "₹/kg", "label_en": "Coconut",                 "label_ta": "தேங்காய்"},
}

# Plausible ranges for one unit, used only to reject a mis-parse. They are wide on purpose: a real
# spike must still publish, while "₹2,026 per litre" is never a fuel price.
SANITY = {
    "petrol": (50.0, 200.0), "diesel": (50.0, 200.0),
    "gold_22k": (2_000.0, 30_000.0), "gold_24k": (2_000.0, 30_000.0), "silver": (20.0, 1_000.0),
    "rice": (10.0, 400.0), "dal": (30.0, 500.0), "oil": (50.0, 700.0),
    "tomato": (4.0, 400.0), "onion": (4.0, 300.0), "small_onion": (4.0, 400.0), "potato": (4.0, 300.0),
    "drumstick": (4.0, 400.0), "coconut": (4.0, 400.0),
}

# Bullion pages quote what a buyer actually trades, not what this file publishes. IBJA and its
# mirrors print gold per 10 g (one பவுன் is 8 g, so 10 g is the wholesale step) and silver per
# 1 kg, while `daily-prices.json` carries ₹ per gram — the unit the app speaks ("கிராமுக்கு") and
# the sheet prints. Without this step a correct ₹73,000/10 g gold quote fell outside gold's
# per-gram sanity window and was thrown away as a mis-parse, and gold and silver published as
# null on days the market was genuinely open. The windows below are the *quoted* ranges: a number
# inside one is divided down to per gram, and a number outside one is left alone, because it was
# already per gram. Ranges are wide enough that no real price is rescaled twice or not at all.
BULLION_QUOTED_AS = {
    # key: ((lowest, highest) value as quoted on the page, divisor to reach ₹ per gram)
    "gold_22k": ((20_000.0, 300_000.0), 10.0),
    "gold_24k": ((20_000.0, 300_000.0), 10.0),
    "silver":   ((20_000.0, 1_000_000.0), 1000.0),
}

BULLION_KEYS = ("gold_22k", "gold_24k", "silver")


def per_gram(key: str, value: float | None) -> float | None:
    """Normalise a bullion figure to ₹ per gram, the unit this file publishes."""
    quoted = BULLION_QUOTED_AS.get(key)
    if value is None or quoted is None:
        return value
    (low, high), divisor = quoted
    if low <= value <= high:
        return round(value / divisor, 4)
    return value


# A number as these pages write it. v3.24: both branches used to make the decimal half mandatory, so a
# price without cents — "₹45", "₹73,000" — matched nothing at all and the item published as null. That
# is how a live, correct mandi row for small onion, and every whole-rupee bullion quote, were thrown
# away. The group now reads `digit[,ddd…]` or `digit[.dd]`, bounded so a year or a phone number cannot
# be read as a price, and `sane()` still has to accept whatever comes out of it.
PRICE = r"(?:₹|Rs\.?|INR)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)(?!\d)"

# ---------------------------------------------------------------------------
# Source endpoints.
#
# `TABLE_SOURCES`: key -> [(url, prefer_retail_column)] — pages parsed as HTML tables by
# `table_price()` (or, for ibjarates.com, by the dedicated `parse_ibja_price()`). Tried in order.
# `SOURCES`: key -> [(url, patterns)] — headline pages with no parseable table (fuel, BankBazaar TN
# bullion), read by the bounded `read_price()` patterns. Bullion asks its TN-retail loose patterns
# first and falls back to the IBJA table; every other key asks its tables first and has no loose
# fallback at all, because a loose cross-row regex is precisely what published ₹230.42 silver.
# ---------------------------------------------------------------------------

TRICHY = "https://vegetablemarketprice.com/market/tiruchirappalli/today"
DINDIGUL = "https://vegetablemarketprice.com/market/dindigul/today"
ODDANCHATRAM = "https://rates.goldenchennai.com/vegetable-price/oddanchatram-vegetable-price-today/"
FCAI = "https://fcainfoweb.nic.in/"
LIVECHENNAI_RICE_DAL = "https://www.livechennai.com/Rice_dal_price_chennai.asp"
IBJA = "https://www.ibjarates.com/"
BANKB_GOLD_TN = "https://www.bankbazaar.com/gold-rate-tamil-nadu.html"
BANKB_SILVER_TN = "https://www.bankbazaar.com/silver-rate-tamil-nadu.html"

TABLE_SOURCES: dict[str, list[tuple[str, bool]]] = {
    # Central-TN mandi retail first (Trichy, then Dindigul — same site, same table shape, so the
    # second page is a genuine fallback and not a different guess), Oddanchatram next, and the
    # All-India FCAI average only as last resort for the items it actually carries.
    "tomato":      [(TRICHY, True), (DINDIGUL, True), (ODDANCHATRAM, False), (FCAI, False)],
    "onion":       [(TRICHY, True), (DINDIGUL, True), (ODDANCHATRAM, False), (FCAI, False)],
    # FCAI carries no small onion — that absence is why it published null — so it is not in this chain.
    "small_onion": [(TRICHY, True), (DINDIGUL, True), (ODDANCHATRAM, False)],
    "potato":      [(TRICHY, True), (DINDIGUL, True), (ODDANCHATRAM, False), (FCAI, False)],
    # New v3.25 items. Golden Chennai lists drumstick (singular) but no coconut, and FCAI lists
    # neither; coconut is quoted per kg on the mandi pages, which is the unit this file publishes.
    "drumstick":   [(TRICHY, True), (DINDIGUL, True), (ODDANCHATRAM, False)],
    "coconut":     [(TRICHY, True), (DINDIGUL, True)],
    "rice":        [(LIVECHENNAI_RICE_DAL, False), (FCAI, False)],
    "dal":         [(LIVECHENNAI_RICE_DAL, False), (FCAI, False)],
    "oil":         [(FCAI, False)],
    "gold_22k":    [(IBJA, False)],
    "gold_24k":    [(IBJA, False)],
    "silver":      [(IBJA, False)],
}

# Whole-row commodity labels, as printed, per key. Matching is exact-cell first, then a prefix
# match whose next word is not a different variant's qualifier (see `table_price`), so:
#   * VMP `Onion Big` / `Onion Small` (Tamil gloss in brackets, stripped) never collide;
#   * Golden Chennai `Onion (Small) (Chinna Vengayam)` is small onion, its `Onion (Vengayam)` is not;
#   * IBJA `Gold 916` is 22K even though the page never prints the string "22K" beside the rate.
TABLE_LABELS: dict[str, list[str]] = {
    "tomato":      ["tomato", "bangalore tomato"],
    "onion":       ["onion big", "onion vengayam", "big onion", "onion"],
    "small_onion": ["onion small", "small onion", "sambar onion", "mini onion", "chinna onion", "onion chinna"],
    "potato":      ["potato"],
    "drumstick":   ["drumsticks", "drumstick"],
    "coconut":     ["coconut"],
    "rice":        ["rice boiled", "boiled rice", "rice"],
    "dal":         ["thuvaram paruppu dhal toor", "toor dal", "tur arhar dal", "thuvaram dal", "tur dal", "toor dhal"],
    "oil":         ["groundnut oil", "cooking oil", "oil"],
    "gold_22k":    ["gold 916", "gold 22k", "gold rate 22k", "22k gold", "22 carat gold", "916"],
    "gold_24k":    ["gold 999", "gold 24k", "gold rate 24k", "24k gold", "24 carat gold", "999"],
    "silver":      ["silver 999", "silver"],
}

# Loose, bounded patterns for the headline pages that have no table for the required figure.
# Fuel: LiveMint first (proven working from Actions; its Chennai/TN rate is within ±₹1–2 state-wide),
# BankBazaar second — it answered the probe fetcher but its diesel pattern produced nothing on the
# last live Actions run, so it is a fallback, not the primary.
# Bullion TN retail: patterns anchored to BankBazaar's printed shapes — the "₹11,550/ 1 gram (22K)"
# headline and the "24 Carat Gold Rate in Tamil Nadu … 1 gram ₹12,128" table heading — never a bare
# "22K … some number within 120 chars", which is how unrelated numbers get published as prices.
# `goodreturns.in` is deliberately absent: probed 2027-01-01 it did not respond at all (bot block),
# and a guessed pattern for an unreachable page can only ever be a liability behind the IBJA fallback.
SOURCES: dict[str, list[tuple[str, list[str]]]] = {
    "petrol": [
        ("https://www.livemint.com/fuel-prices/petrol-state-tamil_nadu",
         [r"Tamil Nadu[^0-9]{0,40}" + PRICE, r"Petrol Price in Chennai[^0-9]{0,40}" + PRICE,
          r'"price"\s*:\s*"?' + PRICE]),
        ("https://www.bankbazaar.com/fuel/petrol-price-tamil-nadu.html",
         [r"Petrol Price,?\s*Tamil Nadu[^0-9]{0,40}" + PRICE + r"\s*/\s*1\s*ltr",
          r"Petrol Price in Tamil Nadu[^0-9]{0,60}" + PRICE]),
    ],
    "diesel": [
        ("https://www.livemint.com/fuel-prices/diesel-state-tamil_nadu",
         [r"Tamil Nadu[^0-9]{0,40}" + PRICE, r"Diesel Price in Chennai[^0-9]{0,40}" + PRICE]),
        ("https://www.bankbazaar.com/fuel/diesel-price-tamil-nadu.html",
         [r"Diesel Price,?\s*Tamil Nadu[^0-9]{0,40}" + PRICE + r"\s*/\s*1\s*ltr",
          r"Diesel Price in Tamil Nadu[^0-9]{0,60}" + PRICE]),
    ],
    "gold_22k": [
        (BANKB_GOLD_TN,
         [PRICE + r"\s*/\s*1\s*gram\s*\(\s*22\s*K\s*\)",
          r"22\s*Carat\s*Gold Rate in Tamil Nadu[^0-9]{0,80}1\s*gram[^0-9]{0,20}" + PRICE]),
    ],
    "gold_24k": [
        (BANKB_GOLD_TN,
         [PRICE + r"\s*/\s*1\s*gram\s*\(\s*24\s*K\s*\)",
          r"24\s*Carat\s*Gold Rate in Tamil Nadu[^0-9]{0,80}1\s*gram[^0-9]{0,20}" + PRICE]),
    ],
    "silver": [
        (BANKB_SILVER_TN,
         [r"Silver Rate,?\s*Tamil Nadu[^0-9]{0,40}" + PRICE + r"\s*/\s*1\s*gram\b",
          r"Silver Rate in Tamil Nadu[^0-9]{0,80}" + PRICE + r"\s*/\s*1\s*gram\b"]),
    ],
}

# The pages above are fetched at most once each per run, however many keys read them.
PAGE_CACHE: dict[str, str] = {}


def ist_today(now: datetime | None = None) -> str:
    """The IST calendar date that the app compares against `item.date`."""
    return (now or datetime.now(IST)).astimezone(IST).date().isoformat()


def is_ibja_weekday(day: date) -> bool:
    """IBJA quotes bullion on trading weekdays only; a weekend fetch must not look like a new price."""
    return day.weekday() < 5


def to_number(raw: str) -> float | None:
    try:
        return float(raw.replace(",", ""))
    except (TypeError, ValueError):
        return None


def sane(key: str, value: float | None) -> bool:
    bounds = SANITY.get(key)
    return value is not None and bounds is not None and bounds[0] <= value <= bounds[1]


def fetch(url: str) -> str | None:
    """One page, or None. Any failure is a normal outcome here, never an exception to propagate."""
    if url in PAGE_CACHE:
        return PAGE_CACHE[url]
    body: str | None = None
    try:
        request = urllib.request.Request(url, headers={
            "User-Agent": USER_AGENT,
            "Accept": "text/html,application/xhtml+xml",
            "Accept-Language": "en-IN,en;q=0.9",
        })
        with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS) as response:  # noqa: S310 (https only)
            if 200 <= response.status < 300:
                raw = response.read(2_000_000)
                body = raw.decode("utf-8", errors="replace")
    except (urllib.error.URLError, OSError, ValueError):
        body = None
    PAGE_CACHE[url] = body or ""
    return body or None


def strip_tags(text: str) -> str:
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", text))


def read_price(key: str, page: str, patterns: list[str]) -> float | None:
    """First pattern that yields a plausible price for this key, in this file's own unit.

    Loose/headline pages only (fuel, BankBazaar TN bullion). Table pages must go through
    `table_price()`/`parse_ibja_price()` instead: a pattern here can step over a row boundary,
    which is exactly how an unrelated cell became the published silver price.
    """
    flattened = strip_tags(page)
    for pattern in patterns:
        for match in re.finditer(pattern, page, flags=re.IGNORECASE | re.DOTALL):
            value = per_gram(key, to_number(match.group(1)))
            if sane(key, value):
                return value
        for match in re.finditer(pattern, flattened, flags=re.IGNORECASE | re.DOTALL):
            value = per_gram(key, to_number(match.group(1)))
            if sane(key, value):
                return value
    return None


# ---------------------------------------------------------------------------
# Structured HTML table parsing (stdlib `html.parser` only — no new dependencies).
# ---------------------------------------------------------------------------

class _TableRowParser(HTMLParser):
    """Collects `<tr>` rows as lists of cell texts, tolerating unclosed cells/rows.

    `colspan` is expanded by repeating the cell text, so a header row's column indexes still line
    up with its data rows when a label cell spans columns. Text inside `<script>`/`<style>` is
    dropped: a number in a script blob is not a table cell and must never become a price.
    """

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.rows: list[list[str]] = []
        self._row: list[str] | None = None
        self._cell: list[str] | None = None
        self._colspan = 1
        self._skip = 0

    def _flush_cell(self) -> None:
        if self._cell is not None and self._row is not None:
            text = re.sub(r"\s+", " ", "".join(self._cell)).strip()
            self._row.extend([text] * max(1, self._colspan))
        self._cell = None
        self._colspan = 1

    def _flush_row(self) -> None:
        self._flush_cell()
        if self._row:
            self.rows.append(self._row)
        self._row = None

    def handle_starttag(self, tag: str, attrs) -> None:
        tag = tag.lower()
        if tag in ("script", "style"):
            self._skip += 1
        elif tag == "tr":
            self._flush_row()
            self._row = []
        elif tag in ("td", "th"):
            if self._row is None:
                self._row = []
            self._flush_cell()
            self._cell = []
            for name, value in attrs:
                if name.lower() == "colspan" and value and value.isdigit():
                    self._colspan = int(value)

    def handle_endtag(self, tag: str) -> None:
        tag = tag.lower()
        if tag in ("script", "style"):
            self._skip = max(0, self._skip - 1)
        elif tag in ("td", "th"):
            self._flush_cell()
        elif tag in ("tr", "table"):
            self._flush_row()

    def handle_data(self, data: str) -> None:
        if self._skip == 0 and self._cell is not None:
            self._cell.append(data)

    def close(self) -> None:
        super().close()
        self._flush_row()


def parse_table_rows(page: str) -> list[list[str]]:
    """Every `<tr>` in the page as a list of cell texts, in document order."""
    parser = _TableRowParser()
    try:
        parser.feed(page or "")
        parser.close()
    except Exception:  # a malformed page yields whatever rows were collected, never a crash
        pass
    return parser.rows


_TAMIL = re.compile(r"[\u0b80-\u0bff]+")


def normalize_label(text: str) -> str:
    """A cell/alias reduced to comparable words: lower-case, punctuation and Tamil glosses dropped.

    Brackets are unwrapped, not deleted — `Onion (Small) (Chinna Vengayam)` must stay distinct
    from `Onion (Vengayam)`, while the Tamil gloss in VMP's `Onion Small (சின்ன வெங்காயம்)`
    carries no English distinction and is dropped. `Tur/Arhar Dal` -> `tur arhar dal`.
    """
    cleaned = _TAMIL.sub(" ", (text or "").lower())
    cleaned = re.sub(r"[^a-z0-9]+", " ", cleaned)
    return re.sub(r"\s+", " ", cleaned).strip()


# A following word that turns a generic label into a different variant. A plain `onion` alias must
# never prefix-match an `onion small`/`onion green` row; a `small onion` alias legitimately may
# prefix-match `onion small chinna vengayam` (its own last word is already the qualifier).
_VARIANT_QUALIFIERS = {"big", "small", "green", "mini", "sambar", "chinna", "red"}


def _cell_numbers(text: str) -> list[float]:
    values = []
    for match in re.finditer(PRICE, text or "", flags=re.IGNORECASE):
        value = to_number(match.group(1))
        if value is not None:
            values.append(value)
    return values


def _price_from_cells(key: str, cells: list[str]) -> float | None:
    """First sane number in these cells (per-gram converted for bullion), or None."""
    for cell in cells:
        for number in _cell_numbers(cell):
            value = per_gram(key, number)
            if sane(key, value):
                return value
    return None


def table_price(key: str, page: str, aliases: list[str] | None = None,
                prefer_retail: bool = False) -> float | None:
    """Read `key`'s price from the table row whose own label cell names it — same row only.

    Matching is two-pass: exact label-cell equality across all aliases first (so FCAI's `Onion`
    and VMP's `Onion Big` each find their own row), then prefix matches guarded so a generic
    alias cannot steal a qualified variant's row. The price is the first sane number in a cell
    after the label cell in that same row — the mandi `Price` column on pages without a retail
    column, a `1 Kg` quantity cell being rejected by the range check on the way. When the table
    has a `Retail Price` header and `prefer_retail` is set, that column's first printed number
    (the range's lower bound) is taken first; an empty/insane retail cell falls back to the
    row's other cells rather than to another row.
    """
    rows = parse_table_rows(page)
    if not rows:
        return None
    wanted = [normalize_label(alias) for alias in (aliases or TABLE_LABELS.get(key, []))]
    wanted = [alias for alias in wanted if alias]
    if not wanted:
        return None
    normalized = [[normalize_label(cell) for cell in row] for row in rows]

    retail_idx: int | None = None
    if prefer_retail:
        for norm_row in normalized:
            if "retail price" in norm_row:
                retail_idx = norm_row.index("retail price")
                break

    def row_price(row: list[str], label_idx: int) -> float | None:
        if (retail_idx is not None and retail_idx > label_idx and retail_idx < len(row)):
            retail_value = _price_from_cells(key, [row[retail_idx]])
            if retail_value is not None:
                return retail_value
            rest = [cell for idx, cell in enumerate(row)
                    if idx > label_idx and idx != retail_idx]
            return _price_from_cells(key, rest)
        return _price_from_cells(key, row[label_idx + 1:])

    for prefix_only in (False, True):
        for alias in wanted:
            alias_words = alias.split()
            for row, norm_row in zip(rows, normalized):
                for idx, norm_cell in enumerate(norm_row):
                    if norm_cell == alias:
                        matched = True
                    elif prefix_only and norm_cell.startswith(alias + " "):
                        remainder = norm_cell[len(alias):].split()
                        matched = not (remainder and remainder[0] in _VARIANT_QUALIFIERS
                                       and alias_words[-1] not in _VARIANT_QUALIFIERS)
                    else:
                        matched = False
                    if matched:
                        value = row_price(row, idx)
                        if value is not None:
                            return value
    return None


# ---------------------------------------------------------------------------
# IBJA: purity rows/columns only. No loose fallback exists for this page at all.
# ---------------------------------------------------------------------------

_IBJA_ROW_LABELS = {
    "gold_22k": {"gold 916", "916 purity", "gold 22k"},
    "gold_24k": {"gold 999", "999 purity", "gold 24k"},
    "silver": {"silver 999"},
}
_IBJA_HEADER_LABELS = {
    "gold_22k": {"916"},
    "gold_24k": {"999"},
    "silver": {"silver 999"},
}
_PURE_NUMBER = re.compile(r"^₹?\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s*$")
_DATE_DMY = re.compile(r"^(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})$")
_DATE_YMD = re.compile(r"^(\d{4})-(\d{1,2})-(\d{1,2})$")


def _parse_row_date(text: str) -> _dt.date | None:
    cleaned = re.sub(r"\s+", " ", text or "").strip()
    match = _DATE_DMY.match(cleaned)
    if match:
        day, month, year = (int(part) for part in match.groups())
        if year < 100:
            year += 2000
    else:
        match = _DATE_YMD.match(cleaned)
        if not match:
            return None
        year, month, day = (int(part) for part in match.groups())
    try:
        return _dt.date(year, month, day)
    except ValueError:
        return None


def parse_ibja_price(key: str, page: str) -> float | None:
    """IBJA's rate for `key`, from its purity table row or its newest dated historical row.

    Pass 1 — the current AM/PM table: a row whose own label cell is `Gold 916`/`Gold 999`/
    `Silver 999` (IBJA's printed purities; `916` is 22K and `999` is 24K), priced by the first
    following *pure-number* cell in that same row. A header cell like `Platinum 999` is not a
    pure number, so a historical header row can never masquerade as a price row here.
    Pass 2 — the previous-dates tables: find the header cell naming the purity (`916`, `999`,
    `Silver 999`), then read that column from the newest dated row of that table (tables whose
    header and data row lengths disagree — a spanned header — are skipped, never guessed at).
    Nothing outside a table row/column is ever consulted, so an unrelated `230420` anywhere else
    on the page, or in an older dated row, cannot become silver's price.
    """
    if key not in _IBJA_ROW_LABELS:
        return None
    rows = parse_table_rows(page)
    if not rows:
        return None
    normalized = [[normalize_label(cell) for cell in row] for row in rows]

    # Pass 1: label row -> first pure-number cell after it in the same row.
    for row, norm_row in zip(rows, normalized):
        for idx, norm_cell in enumerate(norm_row):
            if norm_cell not in _IBJA_ROW_LABELS[key]:
                continue
            for cell in row[idx + 1:]:
                if not _PURE_NUMBER.match(cell.strip()):
                    break
                value = per_gram(key, to_number(cell.replace("₹", "").strip()))
                if sane(key, value):
                    return value
                break  # the row's first quoted figure is out of range; the next cell is a different quote

    # Pass 2: purity column of the previous-dates table, newest dated row only.
    best: tuple[_dt.date, float] | None = None
    for header_idx, norm_row in enumerate(normalized):
        for col_idx, norm_cell in enumerate(norm_row):
            if norm_cell not in _IBJA_HEADER_LABELS[key]:
                continue
            for data_row in rows[header_idx + 1:]:
                # Stop at the next table's header row rather than reading across tables.
                if any(normalize_label(cell) in _IBJA_HEADER_LABELS["silver"]
                       or normalize_label(cell) in ("999", "916", "995", "750", "585")
                       for cell in data_row):
                    break
                if len(data_row) != len(norm_row) or col_idx >= len(data_row):
                    continue
                when = _parse_row_date(data_row[0]) if data_row else None
                if when is None:
                    continue
                cell = data_row[col_idx].strip()
                if not _PURE_NUMBER.match(cell):
                    continue
                value = per_gram(key, to_number(cell.replace("₹", "").strip()))
                if sane(key, value) and (best is None or when > best[0]):
                    best = (when, value)
    return best[1] if best else None


def _endpoints(key: str):
    """Ordered (url, mode, payload) chain for one key: TN-retail loose before IBJA for bullion,
    structured tables before any loose pattern for everything else."""
    loose = [(url, "loose", patterns) for url, patterns in SOURCES.get(key, [])]
    tables = [(url, "ibja" if "ibjarates.com" in urllib.parse.urlparse(url).hostname else "table",
               prefer_retail)
              for url, prefer_retail in TABLE_SOURCES.get(key, [])]
    return loose + tables if key in BULLION_KEYS else tables + loose


def collect(observed: dict[str, tuple[float, str]] | None = None) -> dict[str, tuple[float, str]]:
    """{key: (price, source name)} for what could be read today. Missing keys are simply absent."""
    found: dict[str, tuple[float, str]] = dict(observed or {})
    if observed is not None:
        return found
    for key in CATALOG:
        for url, mode, payload in _endpoints(key):
            page = fetch(url)
            if not page:
                continue
            if mode == "table":
                price = table_price(key, page, prefer_retail=bool(payload))
            elif mode == "ibja":
                price = parse_ibja_price(key, page)
            else:
                price = read_price(key, page, payload)
            if price is not None:
                found[key] = (price, urllib.parse.urlparse(url).hostname or url)
                break
    return found


def previous_prices(document: dict | None) -> dict[str, dict]:
    """The last published record per key, with the date it was published on."""
    rows: dict[str, dict] = {}
    for item in (document or {}).get("items", []) or []:
        if not isinstance(item, dict):
            continue
        key = item.get("key")
        if key:
            rows[key] = item
    return rows


def delta_for(price: float | None, previous: float | None) -> dict:
    """`delta` and `delta_pct`, or nulls. An unknown is never written as 0.0."""
    if price is None or previous is None:
        return {"delta": None, "delta_pct": None}
    change = round(price - previous, 4)
    percent = round(change / previous * 100.0, 4) if previous else None
    return {"delta": change, "delta_pct": percent}


def build_document(previous: dict | None, today: str, generated_at: str,
                   read: dict[str, tuple[float, str]], bullion_open: bool) -> dict:
    """
    Merge today's readings onto the last snapshot.

    A key this run could not read keeps its previous `price`, `prev_price` and — the part that matters
    — its previous `date`, so the app treats it as stale. A key it did read compares against the
    previous reading of that same key, even if that reading was days old, and is published as today.
    """
    before = previous_prices(previous)
    items = []
    for key, meta in CATALOG.items():
        prior = before.get(key) or {}
        prior_price = prior.get("price")
        if key in read and not (meta["category"] == "bullion" and not bullion_open):
            price, source = read[key]
            # A same-day second run must not compare today against itself: the last *earlier* day's
            # price is the reference, which is what "changed today" means to the listener.
            if prior.get("date") == today and prior.get("prev_price") is not None:
                prior_price = prior.get("prev_price")
            row = {
                "key": key, "category": meta["category"], "unit": meta["unit"],
                "label_en": meta["label_en"], "label_ta": meta["label_ta"],
                "price": round(price, 2),
                "prev_price": round(prior_price, 2) if isinstance(prior_price, (int, float)) else None,
                "date": today, "source": source,
            }
        else:
            row = {
                "key": key, "category": meta["category"], "unit": meta["unit"],
                "label_en": meta["label_en"], "label_ta": meta["label_ta"],
                "price": prior.get("price"),
                "prev_price": prior.get("prev_price"),
                # Carried forward unchanged, including its date. Never rewritten to look current.
                "date": prior.get("date"), "source": prior.get("source") or "",
            }
        row.update(delta_for(row["price"], row["prev_price"]))
        items.append(row)
    return {
        "schema": SCHEMA,
        "generated_at_utc": generated_at,
        "timezone": "Asia/Kolkata",
        "date_ist": today,
        "items": items,
        "note": "Public price pages, fetched by GitHub Actions. An item keeps the date it was read on, "
                "so a source being down never looks like today's price.",
    }


def validate(document: dict) -> list[str]:
    """Everything the app's reader depends on. Returns problems; empty means the file is publishable."""
    problems = []
    if document.get("schema") != SCHEMA:
        problems.append(f"schema is {document.get('schema')!r}, expected {SCHEMA!r}")
    today = document.get("date_ist")
    if not isinstance(today, str) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}", today):
        problems.append("date_ist is not a YYYY-MM-DD string")
    items = document.get("items")
    if not isinstance(items, list) or not items:
        problems.append("items is missing or empty")
        return problems
    seen = set()
    # {source, price} -> grocery/produce keys read as exactly that today. See the note on the
    # structured parsers above: three items sharing one number is a table read wrong, not a market.
    shared: dict = {}
    for row in items:
        key = row.get("key") if isinstance(row, dict) else None
        if not key or key not in CATALOG:
            problems.append(f"item with unknown key {key!r}")
            continue
        if key in seen:
            problems.append(f"duplicate key {key}")
        seen.add(key)
        stamp = row.get("date")
        if stamp is not None and not re.fullmatch(r"\d{4}-\d{2}-\d{2}", str(stamp)):
            problems.append(f"{key}: date {stamp!r} is not YYYY-MM-DD")
        for field in ("price", "prev_price", "delta", "delta_pct"):
            value = row.get(field)
            if value is not None and not isinstance(value, (int, float)):
                problems.append(f"{key}: {field} is {value!r}, not a number or null")
        price, prior = row.get("price"), row.get("prev_price")
        meta = CATALOG.get(key)
        if (meta and meta["category"] in ("grocery", "produce") and isinstance(price, (int, float))
                and stamp == today):
            shared.setdefault((row.get("source"), price), []).append(key)
        if isinstance(price, (int, float)) and isinstance(prior, (int, float)) and prior:
            expected = round(price - prior, 4)
            if row.get("delta") is None or abs(row["delta"] - expected) > 0.011:
                problems.append(f"{key}: delta {row.get('delta')} does not match price-prev {expected}")
    for (source, price), keys in sorted(shared.items(), key=lambda kv: (-len(kv[1]), str(kv[0]))):
        if len(keys) >= 3:
            problems.append(f"{', '.join(sorted(keys))} all read as {price} from {source}: one table "
                            "cell was read as several prices, which is a mis-parse and not a market")
    return problems


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--output", default="daily-prices.json", help="where to write the JSON file")
    parser.add_argument("--previous", help="last snapshot (defaults to the output path)")
    parser.add_argument("--offline", action="store_true", help="read nothing; merge --sample only")
    parser.add_argument("--sample", help="JSON of {key: price} to treat as freshly read, for tests")
    parser.add_argument("--today", help="override the IST date (tests)")
    parser.add_argument("--weekend", action="store_true", help="pretend bullion markets are closed")
    parser.add_argument("--check", action="store_true",
                        help="validate the file already on disk and exit without writing")
    args = parser.parse_args(argv)

    out = pathlib.Path(args.output)
    if args.check:
        # `--check` reads and judges; it never writes. A flag named check that could replace the file
        # it is checking is how a verification step stops meaning anything.
        try:
            saved = json.loads(out.read_text(encoding="utf-8"))
        except (OSError, ValueError) as error:
            print(f"cannot read {out} for --check: {error}", file=sys.stderr)
            return 1
        problems = validate(saved)
        for problem in problems:
            print(f"invalid: {problem}", file=sys.stderr)
        if problems:
            return 1
        dated = [row for row in saved.get("items", []) if row.get("date") == saved.get("date_ist")]
        print(f"{out}: publishable — {len(dated)} of {len(saved.get('items', []))} items dated "
              f"{saved.get('date_ist')}.")
        return 0

    previous_path = pathlib.Path(args.previous) if args.previous else out
    try:
        previous = json.loads(previous_path.read_text(encoding="utf-8")) if previous_path.exists() else None
    except (ValueError, OSError) as error:
        print(f"previous snapshot unreadable ({error}); starting fresh", file=sys.stderr)
        previous = None

    today = args.today or ist_today()
    generated_at = datetime.now(timezone.utc).isoformat(timespec="seconds").replace("+00:00", "Z")
    sample = json.loads(pathlib.Path(args.sample).read_text(encoding="utf-8")) if args.sample else None
    if sample is not None:
        read = {key: (float(value), "sample") for key, value in sample.items() if key in CATALOG}
    elif args.offline:
        read = {}
    else:
        read = collect()

    bullion_open = not args.weekend and is_ibja_weekday(date.fromisoformat(today))
    document = build_document(previous, today, generated_at, read, bullion_open)
    out.write_text(json.dumps(document, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    fresh = [row for row in document["items"] if row["date"] == today]
    print(f"{out}: {len(fresh)} of {len(document['items'])} items are dated {today}; "
          f"{len(document['items']) - len(fresh)} carried forward with their own dates.")
    for row in fresh:
        change = "" if row["delta"] is None else f" ({row['delta']:+g} {row['unit']})"
        print(f"  {row['key']:12s} {row['price']}{change}  {row['source']}")
    problems = validate(document)
    if problems:
        # Never publish a file this script itself would reject.
        for problem in problems:
            print(f"::error title=daily-prices::{problem}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
