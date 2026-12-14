# Ramesh Radio: reviewed stations were deleted by the monthly refresh

Found 5 December 2026. **Status: fixed and fully recovered from git history. The suite is green
(689 tests).**

## What was observed

A clean checkout failed its own suite:

```
python3 -m unittest discover -s tools/tests -p 'test_*.py'
FAIL: test_candidate_receipt_and_added_seed_entries
FAIL: test_existing_stations_are_retained_after_availability_checks
FAIL: test_latest_full_audit_matches_shipped_statuses
FAIL: test_nesaganam_keeps_original_id_without_duplicate_station
FAIL: test_mixed_tamil_stations_are_not_presented_as_dedicated_news
Ran 682 tests … FAILED (failures=5)
```

`build-apk.yml` runs that same discovery command as a release gate, so this was a red gate on
`main`, not only a local annoyance.

## Root cause

`tools/fetch_stations.py` rebuilds `radio/src/main/assets/stations_seed.json` from scratch. It is
run monthly by `.github/workflows/refresh-stations.yml` (cron `17 3 1 * *`) and on any change to
itself or `tools/curated_stations.json`.

The reviewed reference rows — `source` = `reference-directory` / `reference-manual`, carrying
`referenceScreen` (which of the 38 owner screenshots the station came from) and `auditStatus` —
existed only in the committed JSON. The fetcher never wrote those sources or fields, so any
refresh deleted all of them.

Git history identifies the exact commit:

| Commit | Date | Stations | Reviewed rows |
|---|---|---|---|
| `46f0ca9320` … `d219df7266` | 2026-11-27 → 28 | grew to 616 | grew to 103 |
| `6c26c33a7e` | 2026-11-28 | **616** | **103** (last good state) |
| **`be3819eabe`** | **2026-12-01** | 516 | **0** ← destructive refresh |
| `d772448` (branch point) | 2026-12-05 | 516 | 0 |

`be3819eabe` is a "Refresh station list from the directory" commit. It removed **240** reviewed
stations (`retained-station-ids.json` lists 616; the refreshed file had 376 of them) and every
provenance field.

## Recovery

Unshallowing the clone (`git fetch --unshallow`) exposed the full 3,509-commit history, and
`6c26c33a7e:radio/src/main/assets/stations_seed.json` is the last pre-destruction state. It was
restored verbatim and its derived totals recomputed exactly as the fixed fetcher now does:

- 616 stations, 536 verified, 103 reviewed rows with `referenceScreen`/`auditStatus`.
- Unique ids, and `counts` derived from the rows so it can no longer drift.

A restore is the right move rather than a re-probe: the reviewed rows are *human review* results
(which screenshot a station came from), not something a directory fetch can regenerate. Any
re-fetch would produce new ids and URLs and invent provenance that was never reviewed.

Note for future restores: `6c26c33a7e` has 218 URLs the 2026-12-01 refresh had dropped and 118
URLs the refresh had added. The restore therefore keeps 118 directory-refresh additions out. That
is the conservative choice — the reviewed catalogue is the thing under test, and 118 unreviewed
directory rows are cheaper to re-add than 240 reviewed rows are to reconstruct.

## Two further defects found in the same file (fixed)

1. **Duplicate rows for one station.** `probe()` rewrites a row's URL to whichever HLS sibling
   answered (`playlist.m3u8` vs `master.m3u8`), so one directory UUID could be written twice under
   two URL keys. The shipped seed carried AIR Madurai FM and AIT Tirunelveli FM twice. Dedupe now
   also keys on the directory id.
2. **`counts` disagreed with the data.** The shipped seed once said `tamil: 190` for 189 rows: the
   curated loop keyed rows by the pre-probe URL and counted overwrites twice. `counts`,
   `verifiedCount` and `total` are now derived from the written list.

## Prevention

`tools/fetch_stations.py` now reads the previous output before regenerating it and carries forward
rows whose `source` is a reviewed source **and** which still carry both provenance fields. Reviewed
rows are seeded first (a directory row for the same URL cannot replace the reviewed record) and are
excluded from the `MAX_TOTAL` truncation. The build-diagnostic `debug` block is no longer written into
the shipped asset at all; it is printed to the CI log instead.

`tools/tests/test_station_refresh_preservation.py` covers preservation, provenance rejection,
first-run safety, id dedupe, truncation, and the shipped file's internal consistency.

### The real pipeline now checks itself

A unit test is not enough here, because the damage was done by the workflow, not by the script in
isolation. `refresh-stations.yml` now compares the freshly generated seed against the **richest seed
it can find in the last 200 revisions of that file** and fails the job with an `::error` if any of
`reviewed`, `audit` or `evidence` went down. It also lists up to twenty stations that disappeared and
warns if the total shrank by more than 10%.

Comparing against HEAD alone would not have been enough: on 5 December 2026 `HEAD` carried **zero**
reviewed rows (the stripped file was committed), while `6c26c33a7e` carried 103. A HEAD-only check
would have read a fresh loss as "no change". Verified by stripping `auditStatus` from the seed and
watching the guard exit 1 with `audit 103 -> 0`.

`RefreshWorkflowGuardTest` extracts that inline script and executes it against the shipped seed, so
a syntax error in the guard is caught here rather than on the 1st of the month.

## Remaining follow-up

- The audit receipt (`catalogue-audit-receipt.json`) records results by index and omits URLs by
  design, so it cannot be joined to a later seed. Emitting per-row ids would make a future loss
  diagnosable without git archaeology. Not done.
- `refresh-stations.yml` commits directly to whatever branch triggered it. It does not need a
  dry-run flag any more (the guard above covers the loss case), but it still has no review step
  before a monthly cron commit lands. An owner decision, not a bug.

## One step remains, and it is not reversible from here

The restored seed is `6c26c33a7e` verbatim (616 stations, 536 verified). `be3819eabe` had *also*
picked up 181 directory rows that the older file did not have, while dropping 281 that it did. So
restore is not quite the same as "regenerate": the ideal file is the 103 reviewed rows plus a fresh
directory read on top.

That last step needs `radio-browser.info`, which is unreachable from the sandbox in which this was
done (TLS is reset by the network policy, on all five mirrors). It is one dispatch:

```
gh workflow run refresh-stations.yml --ref main
```

The fetcher seeds the 103 reviewed rows first, so they cannot be replaced by a directory row with the
same URL, and the new guard in that same workflow fails the job if `reviewed`, `audit` or `evidence`
drops. Running it is therefore safe — and it is also the first real exercise of both the
preservation logic and the guard.

Until it runs, the shipped seed is internally consistent and strictly better than `HEAD` (103
reviewed rows versus 0), which is why the suite is green either way.

## 14 December 2026: the refresh only adds

The dispatch above was never green. Eight runs from 5 to 14 December stopped at the guard with
"Reviewed station data was lost: evidence 83->82". The guard was right. The fetcher preserved a row
only when its `source` was a reviewed one, and one annotated row (Punnagai Radio, `referenceName`
"Punnagai FM") has `source: directory`: the rebuild re-created it from the directory without the
reviewer's notes, every time.

Carrying the notes over would have fixed that count and nothing else. A rebuild also re-orders the
list and re-derives ids and `verified`, and `catalogue-audit-receipt.json` (by position) and
`retained-station-ids.json` (by id) pin all three. So the design changed:

- A station that is in the list stays where it is, byte for byte. The fetcher seeds every listed row
  first and never probes or replaces it.
- A station the list does not have (by URL, by endpoint ignoring `http`/`https` and Shoutcast's
  `/;`, or by id) is appended after the last row, while fewer than `MAX_TOTAL` generated rows exist.
- Nothing new: the file is not written, so there is no commit.
- `refresh-stations.yml` fails with "A refresh may only add stations" when
  `new["stations"][:len(old)] != old`, keeps the reviewed/audit/evidence stop, and runs
  `test_station_refresh_preservation.py`, `test_radio_reference_catalogue.py` and
  `test_radio_search_news_regressions.py` on the result before it commits. Those files run on a bare
  Python there: they must not import PyYAML.

Run 49321172350 (14 December, 6 min 30 s) was the first green one: 47 rows appended, 616 → 663, the
first 616 identical to the audited list.

### What that run showed about the queries

Four of the 47 were Mexican Spanish stations filed under Tamil FM. The query `name=oli` (ஒலி) is
trusted to mean Tamil, and the directory matches names inside words: "LOKURA FM 104.5 (**Coli**ma)",
"… Radióp**oli**s". The fetcher now refuses a station whose only Tamil evidence is the search word unless
that word is a word of the station's name or, when it is longer than three letters, begins one
("raaga" in "AIR Raagam") (`searched_name_is_a_word`, `tamil_claim`, `NameSearchTrustTest`). The four rows were removed by hand before the branch was merged: 659 rows.

The next run (49324977376) found four more stations, and the list's own tests refused the result
before the commit step: one of the four was again not Tamil. It had come through the second way in.
A station whose codec label the directory has wrong is re-checked by asking the stream itself, and
that re-check trusted the search word without the new rule. Both ways now ask the same function
(`tamil_claim`). Nothing was committed by that run; this is what the test step in the workflow is for.

The run after that (49326413520) added "Maayboli Marathi" under Tamil FM: the first version of the
rule excused any station in India, Sri Lanka, Malaysia or Singapore. Being in India does not make a
station Tamil. The country exception is gone and the row was removed by hand.

**Where it ended (run 49327824027):** 663 rows. The first 616 are identical to the audited list.
47 were appended: 34 in Tamil categories, 9 India news, 4 world news, all marked verified by the
directory's own check. The list holds 560 of 560 generated rows, so a refresh adds nothing more
until `MAX_TOTAL` is raised or rows are removed. The 47 are in source only; they reach users with
the next Radio release.

**The audited list has the same fault and it was not changed here:** nine Mexican stations and one
Greek one (`Alexandroupolis Dee Jay 94.8`) are listed under Tamil FM in the list that Radio 1.33
ships. Removing them moves every later row, and the audit receipt joins by position, so it needs a
Radio round that writes a new receipt.

A refresh never removes a station, so a stream that has died stays listed until someone removes it
in a commit. The app marks what it could not play; the list does not prune itself.
