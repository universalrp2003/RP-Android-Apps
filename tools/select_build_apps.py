#!/usr/bin/env python3
"""Choose which of the four Build APK apps one workflow run builds.

Build APK used to build Live Guard, Ramesh Radio, PulseEQ and RP Vocal Remover Studio in
every run, so a PulseEQ-only change still produced four apps' artifacts and could be
stopped by a failure in an app that was not touched. This script picks the apps for one
run. The workflow then builds, verifies and uploads only those.

Rules, first match wins:

1. Manual dispatch: the chosen app, or every app for ``all``.
2. A push whose commit subject has exactly one publish marker: that app.
3. A push whose commit subject has a single-app marker such as ``[pulseeq-113-only]`` or
   ``[liveguard-320-only]``: that app. This is the author's statement that the round
   belongs to one app, also when it edits shared Tamil text. When the subject has none, the
   rest of the commit message is read too: a merge commit carries the pull-request title in
   its body, so the push to ``main`` builds the same one app. Publish markers are never read
   from the body.
4. Otherwise the changed files decide. Files inside one app's folder select that app.
   Documentation, release notes, the website, workflows and ``tools/`` select nothing on
   their own. Anything else (``shared/``, the root Gradle files, another module) is code
   that every app may compile, so every app is built.
5. Nothing selected, or the change list is unknown: every app.

The fallback is always "every app". A wrong guess may build too much, never too little.

A commit that names an app outside these four (``[smsguard-…-only]``, ``[publish-tvguard]``)
never reaches this script: the job-level guard from ``tools/ci_scope.py`` skips the whole run.
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

APPS = ("cleaner", "radio", "equalizer", "vocalremover")

PUBLISH_MARKERS = {
    "[publish-liveguard]": "cleaner",
    "[publish-radio]": "radio",
    "[publish-pulseeq]": "equalizer",
    "[publish-vocalremover]": "vocalremover",
}

# The word that starts a single-app marker, e.g. [pulseeq-113-only].
ONLY_PREFIXES = {
    "liveguard": "cleaner",
    "cleaner": "cleaner",
    "cleansweep": "cleaner",
    "radio": "radio",
    "pulseeq": "equalizer",
    "equalizer": "equalizer",
    "vocalremover": "vocalremover",
}
ONLY_MARKER = re.compile(r"\[([a-z]+)(?:-[a-z0-9.]+)*-only\]")

# Paths that cannot change the bytes of any of the four APKs.
NEUTRAL_PREFIXES = ("docs/", "releases/", "site/", ".github/workflows/", "tools/", "store/")
NEUTRAL_NAMES = ("AGENTS.md", "CHANGELOG.md", "PUBLISHING.md", "PRIVACY.md", "LICENSE")


def classify(path: str) -> str:
    """Return an app name, ``neutral`` or ``shared`` for one changed path."""
    path = path.strip()
    if not path:
        return "neutral"
    top = path.split("/", 1)[0]
    if top in APPS and "/" in path:
        return top
    if path.endswith(".md") or path in NEUTRAL_NAMES or path.startswith(NEUTRAL_PREFIXES):
        return "neutral"
    return "shared"


def select(event: str, input_app: str, subject: str, changed: list[str] | None,
           message: str = "") -> tuple[list[str], str]:
    """Return the apps to build, in the fixed order, and the reason in plain words."""
    if event == "workflow_dispatch":
        if input_app in APPS:
            return [input_app], f"manual run for {input_app}"
        if input_app == "all":
            return list(APPS), "manual run for every app"
        raise SystemExit(f"FAIL: unknown app for a manual run: {input_app!r}")

    published = [app for marker, app in PUBLISH_MARKERS.items() if marker in subject]
    if len(published) == 1:
        return published, f"publish marker for {published[0]}"
    if len(published) > 1:
        # The publish step refuses this commit; build everything so nothing is hidden.
        return list(APPS), "more than one publish marker; publication will be refused"

    only = {ONLY_PREFIXES[word] for word in ONLY_MARKER.findall(subject) if word in ONLY_PREFIXES}
    if len(only) == 1:
        app = next(iter(only))
        return [app], f"single-app marker for {app}"
    if not only:
        body = {ONLY_PREFIXES[word] for word in ONLY_MARKER.findall(message) if word in ONLY_PREFIXES}
        if len(body) == 1:
            app = next(iter(body))
            return [app], f"single-app marker for {app} in the commit message"

    if changed is None:
        return list(APPS), "the changed files are unknown"
    kinds = {classify(path) for path in changed}
    if "shared" in kinds:
        return list(APPS), "shared code or another module changed"
    touched = [app for app in APPS if app in kinds]
    if touched:
        return touched, "only these app folders changed"
    return list(APPS), "no app folder changed"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n", 1)[0])
    parser.add_argument("--event", required=True)
    parser.add_argument("--input-app", default="")
    parser.add_argument("--subject", default="")
    parser.add_argument("--message", default="", help="the whole commit message; read for single-app markers only")
    parser.add_argument("--changed-files", help="file with one changed path per line; omit when unknown")
    parser.add_argument("--github-output", help="append step outputs to this file")
    parser.add_argument("--github-env", help="append BUILD_APPS and BUILD_ALL to this file")
    args = parser.parse_args()

    changed = None
    if args.changed_files:
        changed = Path(args.changed_files).read_text(encoding="utf-8").splitlines()
    apps, reason = select(args.event, args.input_app, args.subject, changed, args.message)
    build_all = apps == list(APPS)

    print(f"Apps built in this run: {' '.join(apps)} ({reason})")
    lines = [f"{app}={'true' if app in apps else 'false'}" for app in APPS]
    lines += [f"all={'true' if build_all else 'false'}", f"apps={' '.join(apps)}", f"reason={reason}"]
    if args.github_output:
        with open(args.github_output, "a", encoding="utf-8") as handle:
            handle.write("\n".join(lines) + "\n")
    if args.github_env:
        with open(args.github_env, "a", encoding="utf-8") as handle:
            handle.write(f"BUILD_APPS={' '.join(apps)}\nBUILD_ALL={'true' if build_all else 'false'}\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
