#!/usr/bin/env python3
"""Add one candidate-build digest section to ``docs/candidate-build-digests.md``.

``.github/workflows/build-apk.yml`` used to write this ledger with ``{ ... } > "$RECORD"``, which
threw away every run that came before: each candidate build left exactly its own rows in the
repository's copy. That is not a harmless refresh. The file is the only place a candidate's exact
bytes are recorded in Git, and the step's own comment says the record exists "so a device test can
be tied to one APK digest instead of 'roughly this version'" — once a later run overwrote it, the
digest a phone test was performed against could no longer be looked up anywhere.

So this appends instead. It keeps the newest ``--keep`` sections (default 8) and is idempotent per
run: a section already written for the same workflow run is replaced rather than duplicated, so a
retried job cannot grow the file.

Legacy files are converted, not discarded. Before this change the file had no ``## Run`` headers at
all — a title, a bare metadata block and one table — so a first run against an untouched checkout
would otherwise leave that pre-change table orphaned above the new sections.

Usage::

    python3 tools/merge_candidate_digests.py --record RECORD.md --section NEW.md --keep 8

The section file is the block this run produced; its first line must be ``## Run <id>``.
"""

from __future__ import annotations

import argparse
import pathlib
import re
import sys

TITLE = "# Candidate build digests"
INTRO = (
    "One section per candidate build run, newest first. Written by\n"
    "`.github/workflows/build-apk.yml` (step \"Record candidate APK digests\") through\n"
    "`tools/merge_candidate_digests.py`, which appends a run's rows and replaces only that run's\n"
    "own previous section, and prunes older ones past the newest {keep} — a pruned run's rows\n"
    "stay in that run's job summary and its APK sidecars. The appdisabler candidate\n"
    "workflow records its own APK digest in a separate single-run file and does not touch this one.\n"
    "\n"
    "These are candidate build outputs. GitHub publication and Play Protect approval are separate\n"
    "claims; a published release carries GitHub's own asset digests in\n"
    "`docs/published-release-digests.md`, with the receipt beside it.\n"
)

RUN_HEADER = re.compile(r"^## Run (\d+)\b")
MARKER = "<!-- candidate-run: {run_id} -->"
# The metadata lines the pre-append step wrote straight under the title.
LEGACY_FIELD = re.compile(r"^- (Source commit|Ref|Apps built in this run|Note): ")


def split_sections(text: str) -> tuple[str, list[tuple[str, str]]]:
    """Split the ledger into (preamble, [(run_id or "", section markdown), ...]) in file order."""
    blocks = re.split(r"(?m)^(?=## )", text)
    preamble, sections = blocks[0], blocks[1:]
    pairs: list[tuple[str, str]] = []
    for block in sections:
        match = RUN_HEADER.match(block.split("\n", 1)[0])
        pairs.append((match.group(1) if match else "", block.rstrip("\n") + "\n"))
    return preamble, pairs


def convert_legacy(preamble: str) -> str | None:
    """Wrap the pre-change metadata block and table into one ``## Run`` section, if present."""
    run = re.search(r"(?m)^- Workflow run: (\d+)\s*$", preamble)
    if not run or "| File | Bytes | SHA-256 |" not in preamble:
        return None
    run_id = run.group(1)
    stamp = re.search(r"(?m)^- Built \(UTC\): (\S+)\s*$", preamble)
    lines = [line for line in preamble.splitlines() if line.strip()]
    metadata = [line for line in lines if LEGACY_FIELD.match(line)]
    table = lines[lines.index("| File | Bytes | SHA-256 |"):]
    body = [
        f"## Run {run_id} · {stamp.group(1) if stamp else 'timestamp not recorded'}",
        "",
        MARKER.format(run_id=run_id),
        "",
        *metadata,
        "- Note: recorded by this step before it appended; converted on the next write.",
        "",
        *table,
    ]
    return "\n".join(body) + "\n"


def merge(record: str, section: str, run_id: str, keep: int = 8) -> str:
    """Return the whole new ledger: fixed header, this run, then the newest retained survivors."""
    if keep < 1:
        raise ValueError("--keep must be at least 1")
    section = section.strip("\n") + "\n"
    first = section.split("\n", 1)[0]
    header = RUN_HEADER.match(first)
    if not header:
        raise ValueError(f"section must start with '## Run <id>', got {first!r}")
    if header.group(1) != str(run_id):
        raise ValueError(f"section header names run {header.group(1)} but run_id is {run_id}")
    if MARKER.format(run_id=run_id) not in section:
        title, rest = section.split("\n", 1)
        section = f"{title}\n\n{MARKER.format(run_id=run_id)}\n{rest}"

    preamble, existing = split_sections(record)
    survivors = [body for run, body in existing if run != str(run_id)]
    if not survivors and record.strip():
        legacy = convert_legacy(preamble)
        survivors = [legacy] if legacy else []

    # `section` is first, so the newest run reads first; only whole sections are counted, and the
    # header prose never holds a row that a later merge could mistake for one.
    kept = survivors[: keep - 1]
    text = f"{TITLE}\n\n{INTRO.format(keep=keep)}\n{section}"
    return text + "".join("\n" + body for body in kept)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--record", required=True, help="path to docs/candidate-build-digests.md")
    parser.add_argument("--section", required=True, help="path to the section this run produced")
    parser.add_argument("--run-id", default=None, help="workflow run id (default: the section header)")
    parser.add_argument("--keep", type=int, default=8, help="newest run sections to retain")
    args = parser.parse_args(argv)

    path = pathlib.Path(args.record)
    record = path.read_text(encoding="utf-8") if path.exists() else ""
    section = pathlib.Path(args.section).read_text(encoding="utf-8")
    match = RUN_HEADER.match(section.strip().split("\n", 1)[0])
    if not match:
        parser.error("--section must start with '## Run <id>', or pass --run-id with such a header")
    run_id = args.run_id or match.group(1)

    merged = merge(record, section, run_id, args.keep)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(merged, encoding="utf-8")
    runs = len(re.findall(r"(?m)^## Run ", merged))
    rows = len(re.findall(r"(?m)^\| `", merged))
    print(f"candidate digest ledger: {runs} run section(s), {rows} file row(s), {len(merged)} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
