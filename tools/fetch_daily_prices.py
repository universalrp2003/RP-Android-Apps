#!/usr/bin/env python3
"""Writes Live Guard's daily essential-price file, from public price pages, to `daily-prices.json`.

Live Guard can speak a price change, and speaking one that is wrong is worse than speaking none. This
script therefore never guesses a number: every value it publishes was read off a named public page on
a named date, and every value it could not read is carried forward with the date it was actually
published. That last point is the whole design. The app's reader only speaks an item whose own
`date` is today in IST, so a source that is down for a day silently produces no announcement for
that item instead of a confident lie about "today's" gold price.

Sources (all public, none of them ours):
  * `ibjarates.com`             Gold 22K / 24K and silver. IBJA publishes on trading weekdays and
                                quotes gold per 10 g and silver per 1 kg, while this file publishes
                                ₹ per gram; `per_gram` converts before the range check judges it.
                                Saturday and Sunday are skipped by design, so Friday's numbers simply
                                stay in the file with Friday's date.
  * `bankbazaar.com`            Tamil Nadu gold and silver for the weekdays IBJA fails to answer
                                (a holiday, a page redesign), and Chennai fuel. Consulted only when a
                                market is open, so a fallback never puts a weekend date on a number
                                nobody quoted this weekend.
  * `livemint.com`,
    `bankbazaar.com`            Petrol and diesel for Tamil Nadu / Chennai, ₹ per litre. Revised
                                daily at 06:00 IST, hence the 06:30 IST schedule.
  * `vegetablemarketprice.com`,
    `fcainfoweb.nic.in`,
    `livechennai.com`           Rice, dal, cooking oil and the vegetables. Two or three pages per item
                                where the mandi spells the item more than one way (small onion has
                                four spellings and now has a second page).
  * `fcainfoweb.nic.in`         Government of India (DOCA) retail prices for rice, dal, oil, onion,
                                potato, tomato.
  * `vegetablemarketprice.com`  Koyambedu (Chennai) market vegetables: tomato, onion, small onion,
                                potato.

Each source is fetched independently: one page timing out, moving its markup, or blocking the
request costs that item only. A page's price is also range-checked before it is used, because a
mis-parse (a year, a phone number, a "1,000" that was a quantity) is exactly what would otherwise be
spoken to the owner as a price.

Nothing here identifies anyone. No request carries a cookie, an API key, a device id, a location or
a user agent that differs from a plain browser default, and no user data is read at all — this runs
on a GitHub runner, not on a phone.

Usage:
    python3 tools/fetch_daily_prices.py --output daily-prices.json [--previous OLD.json]
    python3 tools/fetch_daily_prices.py --offline --sample sample.json --output out.json
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import date, datetime, timedelta, timezone

SCHEMA = "liveguard-daily-prices/1"
IST = timezone(timedelta(hours=5, minutes=30), "Asia/Kolkata")
TIMEOUT_SECONDS = 25
USER_AGENT = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Safari/537.36"

# key -> what the item is, how it is quoted, and which spoken switch owns it.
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
}

# Plausible ranges for one unit, used only to reject a mis-parse. They are wide on purpose: a real
# spike must still publish, while "₹2,026 per litre" is never a fuel price.
SANITY = {
    "petrol": (50.0, 200.0), "diesel": (50.0, 200.0),
    "gold_22k": (2_000.0, 30_000.0), "gold_24k": (2_000.0, 30_000.0), "silver": (20.0, 1_000.0),
    "rice": (10.0, 400.0), "dal": (30.0, 500.0), "oil": (50.0, 700.0),
    "tomato": (4.0, 400.0), "onion": (4.0, 300.0), "small_onion": (4.0, 400.0), "potato": (4.0, 300.0),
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

# The tail a bullion figure must be followed by, so a stray "22K" in a sentence cannot become a price.
# v3.24 widened it: the old tail accepted only "per g", which rejected a page's correct per-10 g figure
# before `per_gram` ever got the chance to convert it.
GOLD_UNIT = r"\s*(?:per\s+|/|in\s+)?[0-9]{0,4}\s*(?:g|gm|grams?|kg|kilograms?)(?![a-z])"

# Grocery order matters, and 1 January 2027 is the evidence. The FCAI table is the government's own
# commodity feed — one row per item, price with paise. Koyambedu publishes a mandi *range* table
# (min · max · modal in adjacent cells), and once `PRICE` could read a whole number the loose
# "item name, then some digits" pattern started landing on a neighbouring cell: the same ₹64 came
# back for tomato, onion *and* potato in one run. Three vegetables do not share a modal price; a
# market day does not look like that, a mis-read does. So the authority page is asked first, the
# mandi's row form (a cell whose own text is the item name) is the fallback, and `validate()` now
# refuses to publish a price that three grocery items share from one source.
# (url, patterns) per key. Patterns are tried in order and the first sane capture wins, so a page
# redesign costs one item and not the whole file.
SOURCES: dict[str, list[tuple[str, list[str]]]] = {
    "petrol": [
        ("https://www.livemint.com/fuel-prices/petrol-state-tamil_nadu",
         [r"Tamil Nadu[^0-9]{0,40}" + PRICE, r"Petrol Price in Chennai[^0-9]{0,40}" + PRICE,
          r'"price"\s*:\s*"?' + PRICE]),
        ("https://www.bankbazaar.com/fuel/petrol-price-tamil-nadu.html",
         [r"Petrol Price in Tamil Nadu[^0-9]{0,60}" + PRICE, r"today[^0-9]{0,40}" + PRICE]),
    ],
    "diesel": [
        ("https://www.bankbazaar.com/fuel/diesel-price-tamil-nadu.html",
         [r"Diesel Price in Tamil Nadu[^0-9]{0,60}" + PRICE, r"today[^0-9]{0,40}" + PRICE]),
        ("https://www.livemint.com/fuel-prices/diesel-state-tamil_nadu",
         [r"Tamil Nadu[^0-9]{0,40}" + PRICE, r"Diesel Price in Chennai[^0-9]{0,40}" + PRICE]),
    ],
    # IBJA is the authority, but it publishes on trading weekdays only and its page is the only
    # thing these patterns have ever matched. BankBazaar quotes the same Chennai/Tamil Nadu rates
    # every day, so it is a fallback rather than a substitute: when IBJA is shut or its markup moves,
    # the item still gets a real number with today's date instead of a stale carried-forward row.
    "gold_22k": [("https://www.ibjarates.com/",
                  [r"22\s*(?:K|Carat|Karat|916)(?:\s*\(\s*(?:916|999|925)\s*\))?[^0-9]{0,80}" + PRICE + GOLD_UNIT,
                   r"Gold\s*Rate\s*22K[^0-9]{0,40}" + PRICE]),
                 ("https://www.bankbazaar.com/gold-rate-tamil-nadu.html",
                  [r"22\s*(?:K|Carat|Karat|916)[^0-9]{0,120}" + PRICE,
                   r"Gold\s*Rate\s*(?:in\s*)?(?:Tamil\s*Nadu|Chennai)[^0-9]{0,80}" + PRICE])],
    "gold_24k": [("https://www.ibjarates.com/",
                  [r"24\s*(?:K|Carat|Karat|999)(?:\s*\(\s*(?:916|999|925)\s*\))?[^0-9]{0,80}" + PRICE + GOLD_UNIT,
                   r"Gold\s*Rate\s*24K[^0-9]{0,40}" + PRICE]),
                 ("https://www.bankbazaar.com/gold-rate-tamil-nadu.html",
                  [r"24\s*(?:K|Carat|Karat|999)[^0-9]{0,120}" + PRICE,
                   r"Gold\s*Rate\s*(?:in\s*)?(?:Tamil\s*Nadu|Chennai)[^0-9]{0,80}" + PRICE])],
    "silver": [("https://www.ibjarates.com/",
                [r"Silver[^0-9]{0,60}" + PRICE + GOLD_UNIT,
                 r"Silver\s*Rate[^0-9]{0,40}" + PRICE]),
               ("https://www.bankbazaar.com/silver-rate-tamil-nadu.html",
                [r"Silver\s*Rate\s*(?:in\s*)?(?:Tamil\s*Nadu|Chennai)[^0-9]{0,120}" + PRICE,
                 r"Silver[^0-9]{0,60}" + PRICE])],
    "rice": [("https://fcainfoweb.nic.in/", [r"Rice[^0-9<]{0,60}" + PRICE])],
    "dal": [("https://fcainfoweb.nic.in/", [r"(?:Tur|Arhar|Toor)?\s*Dal[^0-9<]{0,60}" + PRICE])],
    "oil": [("https://fcainfoweb.nic.in/", [r"(?:Cooking\s*)?Oil[^0-9<]{0,60}" + PRICE])],
    "onion": [
        ("https://fcainfoweb.nic.in/", [r"Onion[^0-9<]{0,60}" + PRICE]),
        ("https://vegetablemarketprice.com/market/koyambedu/today",
         [r">\s*Onion\s*<[^0-9]{0,40}" + PRICE, r"Onion[^0-9<]{0,40}" + PRICE]),
    ],
    # Small onion is the one item that had exactly one page and two spellings, and it came back
    # null. Koyambedu lists it as "Small Onion", "Mini Onion", "Sambar Onion" or "Chinna Onion"
    # depending on the mandi entry, so all four are tried, the row-form pattern goes first, and
    # Live Chennai's vegetable table is a second source rather than a second guess.
    "small_onion": [
        ("https://vegetablemarketprice.com/market/koyambedu/today",
         [r">\s*(?:Small|Mini|Sambar|Chinna)\s*Onion\s*<[^0-9]{0,40}" + PRICE,
          r"(?:Small|Mini|Sambar|Chinna)\s*Onion[^0-9<]{0,40}" + PRICE,
          r"Onion\s*\((?:Small|Sambar|Mini)\)[^0-9<]{0,40}" + PRICE]),
        ("https://www.livechennai.com/Vegetable_price_chennai.asp",
         [r"(?:Small|Sambar|Chinna)\s*Onion[^0-9<]{0,60}" + PRICE,
          r"Onion\s*\((?:Small|Sambar)\)[^0-9<]{0,60}" + PRICE]),
    ],
    "potato": [("https://fcainfoweb.nic.in/", [r"Potato[^0-9<]{0,60}" + PRICE]),
               ("https://vegetablemarketprice.com/market/koyambedu/today",
                [r">\s*Potato\s*<[^0-9]{0,40}" + PRICE, r"Potato[^0-9<]{0,40}" + PRICE])],
    "tomato": [("https://fcainfoweb.nic.in/", [r"Tomato[^0-9<]{0,60}" + PRICE]),
               ("https://vegetablemarketprice.com/market/koyambedu/today",
                [r">\s*Tomato\s*<[^0-9]{0,40}" + PRICE, r"Tomato[^0-9<]{0,40}" + PRICE])],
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
    """First pattern that yields a plausible price for this key, in this file's own unit."""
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


def collect(observed: dict[str, tuple[float, str]] | None = None) -> dict[str, tuple[float, str]]:
    """{key: (price, source name)} for what could be read today. Missing keys are simply absent."""
    found: dict[str, tuple[float, str]] = dict(observed or {})
    if observed is not None:
        return found
    for key, endpoints in SOURCES.items():
        for url, patterns in endpoints:
            page = fetch(url)
            if not page:
                continue
            price = read_price(key, page, patterns)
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
    # {source, price} -> grocery keys read as exactly that today. See the note above `SOURCES`:
    # three items sharing one number is a table read wrong, not a market.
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
        if (meta and meta["category"] == "grocery" and isinstance(price, (int, float))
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
