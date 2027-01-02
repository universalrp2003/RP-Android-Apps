#!/usr/bin/env python3
"""One app per round: a commit that names one app runs only that app's workflows.

Owner rule, 14 December 2026: "if I asked you to build and publish, just do it for that one
application; don't touch anything else". Publishing PulseEQ 1.14 had started Expense Tracker,
SMS Guard, Tamilan Store, Oor Arivippu, Secret Message, Voice Notes, Vasanthi, the launcher,
the podcast player and System App Disabler builds, three times over (branch push, pull request,
merge), because the round also edits files those workflows watch: ``shared/``, ``tools/``,
the website, the Store catalog and the second copy of ``SisterApps.kt``.

The rule
--------
A round names its app in the commit message, and in the pull-request title, with one of:

* ``[<app>-…-only]``   for example ``[pulseeq-115-only]`` or ``[smsguard-1127-only]``
* ``[publish-<app>]``  the publish marker; it scopes the run as well

A workflow that belongs to another app then skips its jobs (shown as "skipped", no runner
starts). Without such a marker the path filters decide, with one exception:

The seven stable release workflows (``RELEASES``) build on a push **only when the round names
their app**. They have no path filter at all, because their publish marker may sit on a commit
that edits nothing but notes. Until 14 December 2026 they carried deny-lists instead
(``paths-ignore``), so a commit that changed one line of ``README.md`` started seven signed
release builds. A candidate of one of these apps is asked for with ``[<app>-…-only]``.

GitHub evaluates the job-level ``if`` before any runner exists, so it cannot call this file.
``guard_expression`` writes the exact expression each guarded workflow carries, ``runs`` is the
same rule in Python, and ``tools/tests/test_ci_scope.py`` pins the two against the workflows.

A merge commit made by ``gh pr merge --merge`` carries the pull-request title as its body, so a
marker in the title also covers the push to ``main``.

Always on, never guarded: Repository checks, the website checks and the Pages deploy. They are
short, and a publication needs the website deploy.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORKFLOWS = ROOT / ".github" / "workflows"

# The text GitHub's expression looks at: the head commit message of a push and the title of a
# pull request. Whichever does not exist for the event is empty.
SUBJECT = "format('{0} {1}', github.event.head_commit.message, github.event.pull_request.title)"

# Workflow file -> the app words that keep it running when a round is scoped.
GUARDS: dict[str, tuple[str, ...]] = {
    "build-apk.yml": ("pulseeq", "equalizer", "liveguard", "cleaner", "cleansweep", "radio", "vocalremover"),
    "app-candidates.yml": ("launcher", "podcast", "vasanthi", "radio", "pulseeq", "equalizer"),
    "radio-candidate.yml": ("radio",),
    "pulseeq-candidate.yml": ("pulseeq", "equalizer"),
    "rp-astrology-candidate.yml": ("rpastrology", "astrology"),
    "rpastrology-desktop.yml": ("rpastrology", "astrology"),
    "appdisabler-candidate.yml": ("appdisabler",),
    "appdisabler-signed-tv-candidate.yml": ("appdisabler",),
    "appdisabler-tv-focus.yml": ("appdisabler",),
    "expensetracker-release.yml": ("expensetracker",),
    "launcher-release.yml": ("launcher",),
    "oorarivippu-release.yml": ("oorarivippu",),
    "oorarivippu-test-apk.yml": ("oorarivippu",),
    "podcast-release.yml": ("podcast",),
    "secret-message-wifi-test.yml": ("secretmessage", "phonetophone"),
    "smsguard-release.yml": ("smsguard",),
    "smsguard-test-apk.yml": ("smsguard",),
    "store-027-candidate.yml": ("tamilanstore",),
    "tamilanstore-preview.yml": ("tamilanstore",),
    "vasanthi-release.yml": ("vasanthi",),
    "voicenotes-preview.yml": ("voicenotes",),
    "voicenotes-release.yml": ("voicenotes",),
    # Each of these lists its own file in its path filter, so an edit to the file starts it.
    "secret-message-preview.yml": ("secretmessage",),
    "secret-message-relay.yml": ("secretmessage",),
    "secret-message-mls-upstream-candidate.yml": ("secretmessage",),
    "dailycollection-candidate.yml": ("dailycollection",),
    "filemanager-candidate.yml": ("filemanager",),
    "smartgallery-candidate.yml": ("smartgallery",),
    "announcer-candidate.yml": ("announcer",),
    "voiceengine-candidate.yml": ("voiceengine",),
    "voiceengine-audition.yml": ("voiceengine",),
    "animalvoice-candidate.yml": ("animalvoice",),
    "sitekanakku-candidate.yml": ("sitekanakku",),
    "site-ledger-desktop.yml": ("sitekanakku", "site-ledger", "ledger"),
}

# The stable release workflows: workflow -> other markers that also start it. A push starts
# one of these only when the commit message names its app; "Run workflow" always works.
RELEASES: dict[str, tuple[str, ...]] = {
    "expensetracker-release.yml": (),
    "launcher-release.yml": (),
    "oorarivippu-release.yml": (),
    "podcast-release.yml": (),
    "smsguard-release.yml": (),
    "vasanthi-release.yml": (),
    "voicenotes-release.yml": ("[candidate-voicenotes]",),
}

# The top folder of every Gradle module in settings.gradle.kts. Build APK builds four of them
# and ignores a push that changes only the others.
APP_FOLDERS = (
    "animalvoice", "appdisabler", "cleaner", "dailyvault", "dailycollection", "equalizer", "expensetracker",
    "filemanager", "smartgallery", "announcer", "speechengine", "voiceengine", "kurippu", "launcher", "oorarivippu", "podcast", "radio", "rpastrology", "secretmessage", "smsguard",
    "tamilanstore", "tamilkeyboard", "tvguard", "vasanthi", "vocalremover", "voicenotes",
    "weeklymoney", "shared", "shared-voice", "sitekanakku",
)
BUILD_APK_FOLDERS = ("cleaner", "equalizer", "radio", "vocalremover")

# Library modules (not apps): every app folder they serve must still trigger
# candidate builds, so their folders stay OUT of build-apk paths-ignore even
# though build-apk never builds them directly.
SHARED_LIBRARY_FOLDERS = ("shared", "shared-voice")

# Workflows another app's round may start and that are left alone, with the reason.
ALWAYS_ON = {
    "repository-checks.yml": "the source gates of the whole repository; short",
    "website-usability.yml": "a publication changes the website",
    "pages.yml": "a publication deploys the website and mirrors the APK",
    "new-apps-public-release.yml": "its job already runs only for its own publish markers",
}

# The matrix of app-candidates.yml: module -> the words that select it.
CANDIDATE_MODULES: dict[str, tuple[str, ...]] = {
    "launcher": ("launcher",),
    "podcast": ("podcast",),
    "vasanthi": ("vasanthi",),
    "radio": ("radio",),
    "equalizer": ("pulseeq", "equalizer"),
}

# Files a release round of any app edits outside its own folder. The test starts every
# workflow these would trigger and requires each one to be guarded or listed in ALWAYS_ON.
ROUND_FILES = (
    "shared/src/main/java/com/universalrp/updates/SisterApps.kt",
    "shared/src/main/java/com/universalrp/updates/AppLanguage.kt",
    "shared/src/main/java/com/universalrp/updates/AppGuides.kt",
    "appdisabler/app/src/main/java/com/universalrp/updates/SisterApps.kt",
    "tamilanstore/src/main/assets/catalog.json",
    "tools/verify_apps_localization.py",
    "tools/verify_continuous_playback.py",
    "tools/crypto_posture_inventory.py",
    "tools/check_repository.sh",
    "tools/new_round_tool.py",
    "tools/tests/test_fresh_install_migration.py",
    "tools/tests/test_website_usability.py",
    "tools/tests/test_release_signing_boundaries.py",
    "tools/tests/test_new_round.py",
    "docs/crypto-posture-inventory.json",
    "docs/published-release-digests.md",
    "docs/candidate-build-digests.md",
    "docs/new-round.md",
    "AGENTS.md",
    "README.md",
    "CHANGELOG.md",
    "PUBLISHING.md",
    "releases/new-round-v1.0.md",
    "site/index.html",
    "site/catalog.json",
    "site/catalog-v8.json",
    "site/catalog-v9.json",
    "site/release-dates.json",
    ".github/workflows/pages.yml",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    "gradle/libs.versions.toml",
)


def guard_expression(words: tuple[str, ...] | list[str]) -> str:
    """The GitHub expression, without ``${{ }}``, that is true when the job may run."""
    scoped = f"contains({SUBJECT}, '-only]') || contains({SUBJECT}, '[publish-')"
    mine = " || ".join(
        f"contains({SUBJECT}, '[{word}-') || contains({SUBJECT}, '[publish-{word}')" for word in words
    )
    return f"!({scoped}) || {mine}"


def runs(words: tuple[str, ...] | list[str], message: str) -> bool:
    """The same rule in Python. GitHub's ``contains`` ignores case, so this does too."""
    text = (message or "").lower()
    scoped = "-only]" in text or "[publish-" in text
    mine = any(f"[{word}-" in text or f"[publish-{word}" in text for word in words)
    return (not scoped) or mine


def release_expression(words: tuple[str, ...] | list[str], extra: tuple[str, ...] = ()) -> str:
    """The expression of a stable release workflow: manual run, or a push that names the app."""
    named = [f"contains({SUBJECT}, '[{word}-') || contains({SUBJECT}, '[publish-{word}')" for word in words]
    named += [f"contains({SUBJECT}, '{marker}')" for marker in extra]
    return f"github.event_name == 'workflow_dispatch' || (github.event_name == 'push' && ({' || '.join(named)}))"


def release_runs(words: tuple[str, ...] | list[str], message: str, extra: tuple[str, ...] = (),
                 event: str = "push") -> bool:
    """``release_expression`` in Python."""
    if event == "workflow_dispatch":
        return True
    text = (message or "").lower()
    named = any(f"[{word}-" in text or f"[publish-{word}" in text for word in words)
    return event == "push" and (named or any(marker.lower() in text for marker in extra))


def workflow_expression(workflow: str) -> str:
    """The expression the root jobs of one guarded workflow carry."""
    if workflow in RELEASES:
        return release_expression(GUARDS[workflow], RELEASES[workflow])
    return guard_expression(GUARDS[workflow])


# Workflows that publish and therefore queue one run behind another. GitHub keeps one waiting
# run per group and cancels the older waiting one, so a run whose job is skipped must not join
# the group: it could cancel a publication that is waiting its turn. Value: the group, as a
# GitHub expression, that a run joins when its job really runs.
QUEUES: dict[str, str] = {
    "build-apk.yml": "format('build-apk-{0}', github.ref)",
    "expensetracker-release.yml": "'expensetracker-stable-release'",
    "launcher-release.yml": "'launcher-stable-release'",
    "oorarivippu-release.yml": "'oorarivippu-stable-release'",
    "podcast-release.yml": "'podcast-stable-release'",
    "smsguard-release.yml": "'smsguard-stable-release'",
    "vasanthi-release.yml": "'vasanthi-stable-release'",
    "voicenotes-release.yml": "format('voicenotes-stable-release-{0}', contains(github.event.head_commit.message, "
                              "'[candidate-voicenotes]') && github.sha || 'publish')",
}


def queue_expression(workflow: str) -> str:
    """The concurrency group: the shared queue when the job runs, a group of its own when skipped."""
    own = f"format('{workflow[:-4]}-skipped-{{0}}', github.run_id)"
    return f"({workflow_expression(workflow)}) && {QUEUES[workflow]} || {own}"


def starts(workflow: str, message: str, event: str = "push") -> bool:
    """Whether the jobs of a workflow run for this commit message or pull-request title.

    A workflow without a guard (Repository checks, the station refresh, ...) always runs
    once its trigger has started it.
    """
    if workflow not in GUARDS:
        return True
    if workflow in RELEASES:
        return release_runs(GUARDS[workflow], message, RELEASES[workflow], event)
    return runs(GUARDS[workflow], message)


def candidate_modules(message: str) -> list[str]:
    """The app-candidates modules one run verifies: all without a marker, else the named ones."""
    return [module for module, words in CANDIDATE_MODULES.items() if runs(words, message)]


def normalise(expression: object) -> str:
    """One line, single spaces, no ``${{ }}`` wrapper, for comparing workflow text."""
    text = " ".join(str(expression).split())
    if text.startswith("${{") and text.endswith("}}"):
        text = text[3:-2].strip()
    return text


# --- which workflows a set of changed files starts (GitHub's path and branch filters) ---------

def _pattern(glob: str) -> re.Pattern[str]:
    out, index = "", 0
    while index < len(glob):
        if glob.startswith("**/", index):
            out += "(?:.*/)?"
            index += 3
        elif glob.startswith("**", index):
            out += ".*"
            index += 2
        elif glob[index] == "*":
            out += "[^/]*"
            index += 1
        elif glob[index] == "?":
            out += "[^/]"
            index += 1
        else:
            out += re.escape(glob[index])
            index += 1
    return re.compile("^" + out + "$")


def _paths_match(event: dict, files: list[str]) -> bool:
    if "paths" in event:
        for name in files:
            matched = False
            for glob in event["paths"]:
                if glob.startswith("!"):
                    if _pattern(glob[1:]).match(name):
                        matched = False
                elif _pattern(glob).match(name):
                    matched = True
            if matched:
                return True
        return False
    if "paths-ignore" in event:
        ignored = [_pattern(glob) for glob in event["paths-ignore"]]
        return any(not any(pattern.match(name) for pattern in ignored) for name in files)
    return True


def triggered(files: list[str], event_name: str, branch: str) -> list[str]:
    """Workflow file names that a push or pull request with these changed files starts."""
    started = []
    for name, triggers in _triggers().items():
        if event_name not in triggers:
            continue
        event = triggers[event_name] or {}
        branches = event.get("branches")
        if branches is not None and not any(_pattern(glob).match(branch) for glob in branches):
            continue
        if _paths_match(event, files):
            started.append(name)
    return started


_TRIGGERS: dict[str, dict] = {}


def _triggers() -> dict[str, dict]:
    """The ``on:`` section of every workflow, read once."""
    if not _TRIGGERS:
        import yaml

        for path in sorted(WORKFLOWS.glob("*.yml")):
            document = yaml.safe_load(path.read_text(encoding="utf-8"))
            triggers = document.get(True, document.get("on"))
            _TRIGGERS[path.name] = triggers if isinstance(triggers, dict) else {}
    return _TRIGGERS


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n", 1)[0])
    commands = parser.add_subparsers(dest="command", required=True)

    modules = commands.add_parser("modules", help="print the app-candidates matrix for one message")
    modules.add_argument("--message", default="")
    modules.add_argument("--github-output", help="append modules=<json> to this file")

    expression = commands.add_parser("expression", help="print the guard expression of a workflow")
    expression.add_argument("workflow", choices=sorted(GUARDS))

    args = parser.parse_args()
    if args.command == "modules":
        chosen = candidate_modules(args.message)
        print(f"Modules verified in this run: {' '.join(chosen) or 'none'}")
        if args.github_output:
            with open(args.github_output, "a", encoding="utf-8") as handle:
                handle.write(f"modules={json.dumps(chosen)}\n")
        return 0
    print(workflow_expression(args.workflow))
    return 0


if __name__ == "__main__":
    sys.exit(main())
