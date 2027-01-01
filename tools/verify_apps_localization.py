#!/usr/bin/env python3
"""Source-only checks for the shared Tamil-default catalogs in Radio, PulseEQ and Vocal Remover."""
from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "shared/src/main/java/com/universalrp/updates/AppLanguage.kt"
STRING = r'"(?:\\.|[^"\\])*"'
EXPR = rf'{STRING}(?:\s*\+\s*{STRING})*'
PROPER = {"Ramesh Radio", "PulseEQ", "RP VOCAL REMOVER", "STUDIO", "›"}
FORMAT_TEMPLATES = {"%.1f dB", "Preamp %.1f dB", "preamp %.1f dB", "Volume boost: %.0f dB"}
# The legacy per-app path is retained only for a future revert: `InternetRadio` was not mirrored for
# the 19 October 2026 releases, so this set names the newest versions that repository actually has.
EXPECTED_RELEASE_URLS = {
    "https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.46",
    "https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.11",
    "https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.5",
    "https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.11",
}
def decode_expression(expression: str) -> str:
    return "".join(json.loads(part) for part in re.findall(STRING, expression))


def catalog_keys() -> set[str]:
    source = CATALOG.read_text(encoding="utf-8")
    if "TAMIL(\"ta\")" not in source or "?: TAMIL" not in source or "current: AppLanguage by mutableStateOf(AppLanguage.TAMIL)" not in source:
        raise ValueError("Shared language must default to Tamil when no English choice is saved.")
    body = source.split("private val TAMIL = mapOf(", 1)[1].split("\n    )", 1)[0]
    entries = [
        (json.loads(match.group(1)), json.loads(match.group(2)))
        for match in re.finditer(rf'^\s*({STRING})\s+to\s+({STRING})\s*,?\s*$', body, re.M)
    ]
    counts = Counter(key for key, _ in entries)
    duplicates = sorted(key for key, count in counts.items() if count > 1)
    if duplicates:
        raise ValueError("Duplicate shared Tamil keys: " + ", ".join(repr(key) for key in duplicates))
    for english, tamil in entries:
        if not english.strip() or not tamil.strip():
            raise ValueError(f"Empty Tamil catalog value for {english!r}")
    for dynamic_label in ('Regex("^Preamp ', 'Regex("^preamp ', 'Regex("^Volume boost: '):
        if dynamic_label not in source:
            raise ValueError(f"Missing runtime Tamil formatter for {dynamic_label}")
    return set(counts)


def verify_visible_text(module: str, keys: set[str]) -> int:
    source_root = ROOT / module / "src/main/java"
    missing: dict[str, list[str]] = {}
    checked = 0
    for path in sorted(source_root.rglob("*.kt")):
        source = path.read_text(encoding="utf-8")
        for match in re.finditer(rf'\bText\s*\(\s*(?:text\s*=\s*)?({EXPR})', source):
            key = decode_expression(match.group(1))
            after = source[match.end():].lstrip()
            # A concatenated/dynamic suffix is formatted at runtime; its static prefix is
            # not a full catalog key. The relevant user-facing templates are checked below.
            if after.startswith("+") or after.startswith(".") or "$" in key:
                continue
            if key in keys or key in PROPER or key in FORMAT_TEMPLATES or not re.search(r"[A-Za-z]{3}", key):
                checked += 1
                continue
            missing.setdefault(key, []).append(str(path.relative_to(ROOT)))
        if module == "shared":
            for match in re.finditer(rf'\btext\(\s*({EXPR})', source):
                key = decode_expression(match.group(1))
                after = source[match.end():].lstrip()
                if after.startswith("+") or after.startswith(".") or "$" in key:
                    continue
                if key in keys or key in PROPER or not re.search(r"[A-Za-z]{3}", key):
                    checked += 1
                else:
                    missing.setdefault(key, []).append(str(path.relative_to(ROOT)))
    if missing:
        detail = "\n".join(f"- {key!r}: {', '.join(sorted(set(paths)))}" for key, paths in sorted(missing.items()))
        raise ValueError(f"Untranslated explicit Compose labels in {module}:\n{detail}")
    return checked


def verify_appstrings_accessibility_and_toasts(keys: set[str]) -> None:
    missing: dict[str, list[str]] = {}
    for module in ("radio", "equalizer", "vocalremover"):
        source_root = ROOT / module / "src/main/java"
        for path in sorted(source_root.rglob("*.kt")):
            for line_no, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                # Accessibility labels are not visible Text composables, but still part of the
                # bilingual UI. Dynamic exception fragments are handled by explicit formatters.
                if "AppStrings.translate(" in line:
                    for match in re.finditer(STRING, line):
                        key = json.loads(match.group())
                        if "$" not in key and re.search(r"[A-Za-z]{3}", key) and key not in keys:
                            missing.setdefault(key, []).append(f"{path.relative_to(ROOT)}:{line_no}")
                # Toast copy is user-facing but does not pass through the Compose Text audit.
                for match in re.finditer(rf'showToast\(context,\s*({STRING})', line):
                    key = decode_expression(match.group(1))
                    if "$" not in key and re.search(r"[A-Za-z]{3}", key) and key not in keys:
                        missing.setdefault(key, []).append(f"{path.relative_to(ROOT)}:{line_no}")
    if missing:
        detail = "\n".join(f"- {key!r}: {', '.join(paths)}" for key, paths in sorted(missing.items()))
        raise ValueError("Untranslated accessibility labels or Vocal Remover toast messages:\n" + detail)

    dynamic = CATALOG.read_text(encoding="utf-8")
    for formatter in (
        'Regex("^Download failed:',
        'Regex("^Could not control the background queue:',
        r'Regex("^(\\d+) MP3s?',
        'Regex("^Android could not play this audio',
        'Regex("^Could not play the audio:',
    ):
        if formatter not in dynamic:
            raise ValueError("Missing Tamil runtime formatter for user-facing dynamic text: " + formatter)


def verify_oor_bilingual_catalog() -> int:
    path = ROOT / "oorarivippu/src/main/java/com/oorarivippu/voiceannouncer/BilingualStrings.kt"
    source = path.read_text(encoding="utf-8")
    data_class = source.split("data class UiStrings(", 1)[1].split("\n)", 1)[0]
    expected_fields = set(re.findall(r"\bval\s+(\w+)\s*:\s*String", data_class))
    if not expected_fields:
        raise ValueError("Oor Arivippu UiStrings must declare its bilingual fields.")

    for language in ("TAMIL", "ENGLISH"):
        marker = f"val {language} = UiStrings("
        if marker not in source:
            raise ValueError(f"Oor Arivippu is missing the {language} string catalog.")
        body = source.split(marker, 1)[1].split("\n    )", 1)[0]
        assignments = re.findall(r"^\s*(\w+)\s*=\s*(.+?)\s*,?\s*$", body, re.M)
        counts = Counter(name for name, _ in assignments)
        duplicates = sorted(name for name, count in counts.items() if count > 1)
        missing = expected_fields - set(counts)
        extra = set(counts) - expected_fields
        if duplicates or missing or extra:
            raise ValueError(
                f"Oor Arivippu {language} catalog mismatch: missing={sorted(missing)}, "
                f"extra={sorted(extra)}, duplicates={duplicates}"
            )
        for name, expression in assignments:
            if not expression.strip() or expression.strip() in {'""', "\"\"\"\"\"\""}:
                raise ValueError(f"Oor Arivippu {language}.{name} is empty.")

    main_source = (ROOT / "oorarivippu/src/main/java/com/oorarivippu/voiceannouncer/MainActivity.kt").read_text(encoding="utf-8")
    referenced_fields = set(re.findall(r"(?<![.\w])ui\.(\w+)\b", main_source))
    unknown_fields = referenced_fields - expected_fields
    if unknown_fields:
        raise ValueError(f"Oor Arivippu UI references missing bilingual fields: {sorted(unknown_fields)}")
    return len(expected_fields)


def verify_app_guides() -> None:
    """Check that all six apps expose a bilingual guide from their primary screen."""
    guides_path = ROOT / "shared/src/main/java/com/universalrp/updates/AppGuides.kt"
    guides_source = guides_path.read_text(encoding="utf-8")
    guide_sections = (
        ("Live Guard", "liveGuard", "// Ramesh Radio"),
        ("Ramesh Radio", "rameshRadio", "// PulseEQ"),
        ("PulseEQ", "pulseEq", "// RP Vocal Remover Studio"),
        ("RP Vocal Remover Studio", "vocalRemover", "// Oor Arivippu"),
        ("Oor Arivippu", "oorArivippu", "// SMS Guard"),
        ("SMS Guard", "smsGuard", "// Animal Sounds (விலங்கு ஒலிகள்)"),
        ("Animal Sounds", "animalSounds", None),
    )
    for app, field, end_marker in guide_sections:
        start = guides_source.find(f"val {field} = GuideContent(")
        if start < 0:
            raise ValueError(f"The shared {app} guide is missing.")
        end = guides_source.find(end_marker, start) if end_marker else len(guides_source)
        if end < 0:
            raise ValueError(f"Could not delimit the shared {app} guide.")
        block = guides_source[start:end]
        topic_count = len(re.findall(r"^\s*topic\(", block, re.M))
        if "intro =" not in block or "introTa =" not in block or topic_count < 6:
            raise ValueError(
                f"The shared {app} guide needs English and Tamil introductions and at least six topics; "
                f"found {topic_count}."
            )

    shared_screen = (ROOT / "shared/src/main/java/com/universalrp/updates/GuideScreen.kt").read_text(encoding="utf-8")
    for required in ("topic.titleTa", "topic.title", "topic.bodyTa", "topic.body", "content.topics"):
        if required not in shared_screen:
            raise ValueError(f"The shared expandable guide screen is missing bilingual rendering: {required}")

    direct_entry_points = {
        "Live Guard": (
            "cleaner/src/main/java/com/universalrp/cleansweep/ui/HomeScreen.kt",
            ("vm.navigate(Screen.GUIDE)", "Icons.Outlined.MenuBook", 'tr("Guide")'),
        ),
        "Ramesh Radio": (
            "radio/src/main/java/com/universalrp/tamilnadufm/ui/StationsScreens.kt",
            ("AppGuides.rameshRadio", "showGuide", "RadioTopBar(onOpenMenu = onOpenMenu, onHelp = { showGuide = true })"),
        ),
        "PulseEQ": (
            "equalizer/src/main/java/com/universalrp/pulseeq/ui/EqualizerScreen.kt",
            ("onGuide", 'AppStrings.translate("Guide")', "Icons.Outlined.MenuBook"),
        ),
        "RP Vocal Remover Studio": (
            "vocalremover/src/main/java/com/universalrp/vocalremover/MainActivity.kt",
            ("AppGuides.vocalRemover", "onGuide", 'AppStrings.translate("Guide")'),
        ),
        "Oor Arivippu": (
            "oorarivippu/src/main/java/com/oorarivippu/voiceannouncer/MainActivity.kt",
            ("AppGuides.oorArivippu", "onClick = { showGuide = true }", "HelpOutline"),
        ),
        "SMS Guard": (
            "smsguard/src/main/java/com/universalrp/smsguard/MainActivity.kt",
            ("AppGuides.smsGuard", "vm.openGuide(true)", "HelpOutline"),
        ),
        "Secret Message": (
            "secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/ConnectScreen.kt",
            ("onOpenGuide", "HelpOutline", 'tr("Guide")'),
        ),
        "Animal Sounds": (
            "animalvoice/app/src/main/java/com/universalrp/animalvoice/MainActivity.kt",
            ("AppGuides.animalSounds", 'overlay = "guide"', "GuideEntryRow"),
        ),
    }
    radio_topbar = (ROOT / "radio/src/main/java/com/universalrp/tamilnadufm/ui/AppRoot.kt").read_text(encoding="utf-8")
    if "Icons.Filled.HelpOutline" not in radio_topbar or 'AppStrings.translate("Guide")' not in radio_topbar:
        raise ValueError("Ramesh Radio shared top bar must expose the guide button.")

    for app, (relative_path, required_tokens) in direct_entry_points.items():
        source = (ROOT / relative_path).read_text(encoding="utf-8")
        missing = [token for token in required_tokens if token not in source]
        if missing:
            raise ValueError(f"{app} main screen does not expose its guide directly: {missing}")

    secret_path = ROOT / "secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/GuideScreen.kt"
    secret_source = secret_path.read_text(encoding="utf-8")
    english = secret_source.split("private val ENGLISH_GUIDE = listOf(", 1)[1].split(
        "private val TAMIL_GUIDE = listOf(", 1
    )[0]
    tamil = secret_source.split("private val TAMIL_GUIDE = listOf(", 1)[1]
    title_pattern = r'^\s{4}"[^"\\]*(?:\\.[^"\\]*)*"\s+to\s*$'
    english_topics = len(re.findall(title_pattern, english, re.M))
    tamil_topics = len(re.findall(title_pattern, tamil, re.M))
    if english_topics < 7 or english_topics != tamil_topics:
        raise ValueError(
            f"Secret Message needs matching English and Tamil guide topics; found {english_topics} and {tamil_topics}."
        )
    for required in ("IP addresses", "traffic sizes", "safety-code check", "20-digit safety code"):
        if required not in english:
            raise ValueError(f"Secret Message English guide is missing a key privacy/safety detail: {required}")
    for required in ("IP முகவரி", "தரவு அளவு", "குறியீடு ஒப்பிடுவதற்கு முன்", "20 இலக்கப் பாதுகாப்புக்", "குறியீட்டின் ஒவ்வொரு இலக்கத்தையும்"):
        if required not in tamil:
            raise ValueError(f"Secret Message Tamil guide is missing a key privacy/safety detail: {required}")

    root_source = (ROOT / "secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/WifiTestApp.kt").read_text(encoding="utf-8")
    if "GuideScreen(onBack" not in root_source or "onOpenGuide = { showGuide = true }" not in root_source:
        raise ValueError("Secret Message does not route the connection-screen help button to its guide.")


# The release-tag prefix for each app module. The module's own versionName is what the publish
# step builds, so the note that has to be honest is the one for that exact version.
RELEASE_TAG_PREFIX = {
    "cleaner": "live-guard",
    "radio": "ramesh-radio",
    "equalizer": "pulseeq",
    "vocalremover": "rp-vocal-remover-studio",
    "oorarivippu": "oor-arivippu",
    "smsguard": "sms-guard",
    "voicenotes": "voice-notes",
    "vasanthi": "vasanthi-ai",
    "launcher": "elderly-launcher",
    "secretmessage": "secret-message",
    "animalvoice": "animal-sounds",
}

# The Store version in the source tree. While a candidate waits for publication it is one step
# ahead of STORE_PUBLISHED_VERSION (the release the website and the shared directory's
# publishedVersion point at); after publication both carry the same number.
STORE_CANDIDATE_VERSION = "0.35"


def _version_tuple(text):
    """'3.14' -> (3, 14); a trailing letter is ignored so '1.2b' cannot crash the compare."""
    return tuple(int(part) for part in re.findall(r"\d+", text)[:2]) or (0,)
STORE_PUBLISHED_VERSION = "0.33"


def module_version(module: str) -> str:
    path = ROOT / module / "build.gradle.kts"
    if not path.exists():
        # Modules whose Gradle project lives one level deeper (animalvoice/app).
        path = ROOT / module / "app" / "build.gradle.kts"
    if not path.exists():
        return ""
    match = re.search(
        r'versionName\s*=\s*"([^"]+)"', path.read_text(encoding="utf-8")
    )
    return match.group(1) if match else ""


def verify_release_notes_tamil_section() -> int:
    """The note for each app's current version must carry exactly one `## தமிழ்` section, last.

    The in-app update screen calls `localizedReleaseNotes`, which splits the note on that exact
    marker. A note without it makes a Tamil-language owner read the English text instead, because
    `substringBefore` then returns the whole note. That is silent: nothing fails, the screen just
    shows the wrong language.

    Two more failures are equally silent, and both were real:

    * a second `## தமிழ்` heading leaves the Tamil view with the English sections that sat between
      the two copies, because `substringAfter` takes everything to the end of the file;
    * a Tamil section that is not the LAST section makes the *English* view lose everything after
      it, because `substringBefore` stops at the marker.

    So the gate requires exactly one Tamil heading and requires it to be the final section.
    """
    marker = "## தமிழ்"
    checked = 0
    for module, prefix in sorted(RELEASE_TAG_PREFIX.items()):
        version = module_version(module)
        if not version:
            continue
        note = ROOT / "releases" / f"{prefix}-v{version}.md"
        if not note.exists():
            continue
        text = note.read_text(encoding="utf-8")
        rel = note.relative_to(ROOT)
        headings = [line for line in text.split("\n") if line.startswith("## ")]
        tamil_headings = [line for line in headings if line.startswith(marker)]
        if marker not in text:
            raise ValueError(
                f"{rel} has no `{marker}` section, so a Tamil-language owner is shown the English "
                f"text in the in-app update screen. Add the Tamil section."
            )
        if len(tamil_headings) != 1:
            raise ValueError(
                f"{rel} has {len(tamil_headings)} `{marker}` sections. `localizedReleaseNotes` "
                f"takes everything after the first one, so a duplicate drags the English sections "
                f"that sit between the copies into the Tamil view. Keep exactly one."
            )
        if tamil_headings[0] != marker:
            raise ValueError(
                f"{rel}'s Tamil heading is {tamil_headings[0]!r}. `localizedReleaseNotes` returns "
                f"`substringAfter(marker)`, so whatever follows the marker becomes the first line "
                f"of the Tamil release notes in the app - `## {marker[3:]} summary` leaves the word "
                f"\"summary\" sitting on its own at the top of the note. Use the bare marker."
            )
        if not headings or headings[-1] not in tamil_headings:
            raise ValueError(
                f"{rel} has a `{marker}` section that is not the last section. The English view is "
                f"`substringBefore(marker)`, so every section after the Tamil one is dropped for "
                f"an English reader. Move the Tamil section to the end of the note."
            )
        checked += 1
    return checked


def verify_release_notes_tamil_words() -> int:
    """No Tamil release note may hide a transliterated English word inside its Tamil section.

    The Tamil sections are written in Tamil, with the product's own technical words left in
    Latin script on purpose (`chip`, `slot`, `Play Protect`, `HD`). What must never appear is a
    Tamil sentence with a whole English or transliterated word dropped into it - the 1.1.9 note
    really did ship `40 vaikkappadum` where `சேமிக்கப்படும்` belonged, and a Tamil reader sees
    that instantly.

    The rule is deliberately self-maintaining: a Latin word of five letters or more is allowed
    when the same word appears in the *English* half of the same note (so every product and
    technical term is fine), and is refused otherwise. A tiny allow-list covers the two words
    whose English form in the note is inflected (`highlight` / `highlighted`).
    """
    marker = "## தமிழ்"
    allowed = {"highlight", "highlights"}
    checked = 0
    for module, prefix in sorted(RELEASE_TAG_PREFIX.items()):
        version = module_version(module)
        if not version:
            continue
        note = ROOT / "releases" / f"{prefix}-v{version}.md"
        if not note.exists():
            continue
        text = note.read_text(encoding="utf-8")
        if marker not in text:
            continue
        tamil = text.split(marker, 1)[1]
        english = text.split(marker, 1)[0].lower()
        rel = note.relative_to(ROOT)
        for match in re.finditer(r"[A-Za-z][A-Za-z\-']*[A-Za-z]|[A-Za-z]", tamil):
            word = match.group(0).strip("-'")
            if len(word) < 5 or word.lower() in allowed:
                continue
            if word.lower() in english:
                continue
            line = tamil[: match.start()].count("\n") + 1
            raise ValueError(
                f"{rel} Tamil section line {line} contains the Latin word {word!r}, which "
                f"appears nowhere in the note's English text. A Tamil sentence with an "
                f"English or transliterated word dropped into it is not Tamil; write the word "
                f"in Tamil script, or add it to the allow-list if it really is a product term."
            )
        checked += 1
    return checked


def _kotlin_when_block(text: str, open_paren: int) -> tuple[str, int]:
    """The `when (...) { ... }` body starting at the '(' at [open_paren], and the offset after it."""
    i = open_paren
    while i < len(text) and text[i] != "{":
        i += 1
    start = i
    depth = 0
    while i < len(text):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return text[start + 1 : i], i + 1
        i += 1
    return text[start + 1 :], len(text)


def verify_kotlin_when_exhaustiveness() -> int:
    """Every `when` *expression* that branches on an enum must cover all of its values.

    A `when` used as an expression has to be exhaustive. A `when` used as a statement does not,
    which is why this only looks at `= when (...)` and `return when (...)` - the expression
    positions - and never at a bare `when (...)`.

    Adding a value to an enum and forgetting one of its `when`s is a compile error nothing else
    here can catch earlier. That is exactly what happened when `ReleaseNoteLineKind.SubBullet` was
    added and the `val content = when (kind) { ... }` that strips a line's prefix was left with
    four of the five branches, which reddened two CI runs.
    """
    checked = 0
    for path in sorted(ROOT.rglob("*.kt")):
        if not path.is_file() or "build" in path.parts:
            continue
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT)
        for enum_match in re.finditer(r"enum\s+class\s+(\w+)\s*\{([^}]*)\}", text):
            name = enum_match.group(1)
            values = [
                item.strip().split("(")[0].split("=")[0].strip()
                for item in enum_match.group(2).split(",")
            ]
            values = [v for v in values if v and v[0].isupper() and " " not in v]
            if len(values) < 2:
                continue
            wanted = {f"{name}.{v}" for v in values}
            # Expression positions only: `= when (...)` or `return when (...)`, on one line.
            # [ \t]* rather than \s*, because a `val x = expr` on the line above must not make
            # the `when` on this line look like the value of an assignment.
            for when_match in re.finditer(r"(?:=[ \t]*|return[ \t]+)when[ \t]*\(", text):
                body, _ = _kotlin_when_block(text, when_match.end() - 1)
                # Only the branch labels count. A `navigate(Screen.HEALTH)` inside some other
                # `when`'s body is not a branch on Screen.
                present = {
                    w for w in wanted
                    if re.search(r"\b" + re.escape(w) + r"\b[ \t]*->", body)
                }
                if not present or len(present) == len(wanted):
                    continue
                if re.search(r"\belse\s*->", body):
                    continue
                missing = sorted(wanted - present)
                raise ValueError(
                    f"{rel}: a `when` expression branches on {name} but only covers "
                    f"{', '.join(sorted(present))}. Missing {', '.join(missing)}. A `when` used as "
                    f"an expression must be exhaustive, so this does not compile; add the branch "
                    f"or an `else ->`."
                )
            checked += 1
    return checked


# Indic blocks that are NOT Tamil. Tamil itself is U+0B80-U+0BFF.
_NON_TAMIL_INDIC = (
    ("Devanagari", "\u0900", "\u097F"),
    ("Bengali", "\u0980", "\u09FF"),
    ("Gurmukhi", "\u0A00", "\u0A7F"),
    ("Gujarati", "\u0A80", "\u0AFF"),
    ("Oriya", "\u0B00", "\u0B7F"),
    ("Telugu", "\u0C00", "\u0C7F"),
    ("Kannada", "\u0C80", "\u0CFF"),
    ("Malayalam", "\u0D00", "\u0D7F"),
    ("Sinhala", "\u0D80", "\u0DFF"),
)


def verify_smsguard_bilingual_catalog() -> int:
    """Every SMS Guard UI string must be declared once and assigned in both languages.

    The catalog is one data class of `val name: String` fields with two value blocks, Tamil and
    English. Nothing compared them, so a field could be declared and assigned in English only,
    or assigned to empty or Latin-only text in the Tamil block, and no gate would notice.

    The owner's 1.1.7 screenshots found exactly that: "9 verified credits" and "11 verified
    debits" were hardcoded English in FinanceTab.kt rather than catalog fields at all, and the
    monthly-spend card's Tamil read "மீதம் நாடகள்" - "remaining dramas".

    This checks the declared field set against both blocks, that no Tamil value is empty or
    Latin-only, and that no Odia or Bengali reaches the Tamil block. Whether the Tamil is *good*
    Tamil is not something a gate can decide.
    """
    catalog = ROOT / "smsguard/src/main/java/com/universalrp/smsguard/ui/BilingualCatalog.kt"
    text = catalog.read_text(encoding="utf-8")
    rel = catalog.relative_to(ROOT)

    declared = set(re.findall(r"^    val (\w+): String,", text, re.M))
    if not declared:
        raise ValueError(f"{rel} declares no String fields")

    # Split on the two object declarations, not on the script of each value. A value that is
    # Latin-only is exactly the defect this gate exists to catch, so it must land in the Tamil
    # block and be reported there - classifying by script would silently move it to English and
    # then complain only that the Tamil block was short a field.
    def block(label: str) -> dict[str, str]:
        start = text.find(f"val {label} = GuardUiStrings(")
        if start < 0:
            raise ValueError(f"{rel} has no `val {label} = GuardUiStrings(` block")
        end = text.find("\n    )", start)
        if end < 0:
            raise ValueError(f"{rel}'s {label} block never closes")
        return dict(re.findall(r'^        (\w+) = "([^"]*)",$', text[start:end], re.M))

    tamil = block("TAMIL")
    english = block("ENGLISH")

    for label, values in (("Tamil", tamil), ("English", english)):
        missing = declared - set(values)
        extra = set(values) - declared
        if missing:
            raise ValueError(
                f"{rel} never assigns these declared fields in the {label} block: {sorted(missing)}"
            )
        if extra:
            raise ValueError(f"{rel} assigns undeclared fields in the {label} block: {sorted(extra)}")

    empty = sorted(name for name, value in tamil.items() if not value.strip())
    if empty:
        raise ValueError(f"{rel} has empty Tamil values for: {empty}")

    latin_only = sorted(
        name for name, value in tamil.items() if not any("\u0B80" <= ch <= "\u0BFF" for ch in value)
    )
    if latin_only:
        raise ValueError(
            f"{rel} has Tamil-block values with no Tamil script at all, which is how "
            f"'verified credits' reached a Tamil screen: {latin_only}"
        )

    # The mirror check, and the one that catches the subtitle swap the owner saw on every screen:
    # the Tamil block named the app "SMS Guard" and the English block named it in Tamil.
    tamil_in_english = sorted(
        name for name, value in english.items() if any("\u0B80" <= ch <= "\u0BFF" for ch in value)
    )
    if tamil_in_english:
        raise ValueError(
            f"{rel} has English-block values written in Tamil, which is how the two app subtitles "
            f"came to be swapped: {tamil_in_english}"
        )

    for name, lo, hi in _NON_TAMIL_INDIC:
        bad = sorted({name for name, value in tamil.items() if any(lo <= ch <= hi for ch in value)})
        if bad:
            raise ValueError(
                f"{rel} has {name} codepoints in the Tamil block for: {bad}. Writing Tamil with "
                f"\\u0b.. escapes straddles the Tamil and Odia blocks; write Tamil literally."
            )
    return len(declared)


def verify_site_tamil_blocks() -> int:
    r"""No Indic script other than Tamil may appear in the published site or the pinned notes.

    Tamil has been written here twice with `\u0b..` escapes, and both attempts were wrong: the
    escapes straddle the Tamil block and the Odia block, so one produced half-Odia text and the
    other picked the wrong vowel signs. Both reached `site/index.html` and were caught by eye
    rather than by a gate.

    This refuses any non-Tamil Indic codepoint in `site/index.html` and in the six pinned release
    notes, so that class of mistake cannot ship again. It cannot catch a wrong-but-valid Tamil
    vowel; only reading the text does that.
    """
    checked = 0
    paths = [ROOT / "site/index.html"]
    for module, prefix in sorted(RELEASE_TAG_PREFIX.items()):
        version = module_version(module)
        if not version:
            continue
        note = ROOT / "releases" / f"{prefix}-v{version}.md"
        if note.exists():
            paths.append(note)
    for path in paths:
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT)
        for name, low, high in _NON_TAMIL_INDIC:
            found = sorted({ch for ch in text if low <= ch <= high})
            if found:
                raise ValueError(
                    f"{rel} contains {len(found)} {name} codepoint(s) "
                    f"({', '.join(hex(ord(c)) for c in found[:6])}). Tamil is the only Indic script "
                    f"these files may use. Writing Tamil with \\u0b.. escapes straddles the Tamil "
                    f"and Odia blocks; write the Tamil characters literally and read them back."
                )
        checked += 1
    return checked


def verify_release_notes_markdown_subset() -> int:
    """A pinned note may only use the markdown the in-app renderer understands.

    `ReleaseNotesMarkdown.parseReleaseNotes` renders `# title`, `## heading`, `- bullet`,
    `  - sub-bullet`, `**bold**`, `*italic*`, backtick code and `[text](url)` - and nothing else.
    Any other construct would reach the screen as literal markup again, which is exactly the
    defect the renderer was written to end. Checking the notes here turns that into a source-time
    failure instead of something an owner has to spot on a phone.

    One level of sub-bullet is allowed, and it has to be exactly two spaces deep: a deeper one
    would be flattened into its parent's text.
    """
    checked = 0
    for module, prefix in sorted(RELEASE_TAG_PREFIX.items()):
        version = module_version(module)
        if not version:
            continue
        note = ROOT / "releases" / f"{prefix}-v{version}.md"
        if not note.exists():
            continue
        rel = note.relative_to(ROOT)
        for number, raw in enumerate(note.read_text(encoding="utf-8").split("\n"), 1):
            if raw.strip() == "":
                continue
            trimmed = raw.strip()
            indent = len(raw) - len(raw.lstrip())
            problem = None
            if trimmed.startswith("###"):
                problem = "a third-level heading"
            elif trimmed.startswith(">"):
                problem = "a block quote"
            elif re.match(r"^\d+\. ", trimmed):
                problem = "a numbered list item"
            elif trimmed.startswith(("---", "***", "___")):
                problem = "a horizontal rule"
            elif trimmed.startswith("```"):
                problem = "a fenced code block"
            elif trimmed.startswith("!["):
                problem = "an image"
            elif "~~" in trimmed:
                problem = "strikethrough"
            elif "|" in trimmed:
                problem = "a table"
            elif indent > 0 and trimmed.startswith("- ") and indent != 2:
                problem = "a sub-bullet nested deeper than one level"
            elif indent > 0 and trimmed.startswith("#"):
                problem = "an indented heading"
            if problem:
                raise ValueError(
                    f"{rel} line {number} uses {problem}, which the in-app release-note renderer "
                    f"does not understand, so it would reach the screen as literal markup. Use "
                    f"one of: a # title, a ## heading, a - bullet, a two-space - sub-bullet, "
                    f"**bold**, *italic*, backtick code, [text](url), or plain text."
                )
        checked += 1
    return checked


def verify_release_notes_honesty() -> int:
    """The note for each app's current version must state its device-test status.

    The publish step greps the note for one of these phrases and fails closed without it, so a note
    that omits the truth about a physical install cannot be published at all. Checking the *current*
    version of every module here turns a publish-time failure into a source-time one, without
    rewriting notes for versions that are already public.
    """
    # Equivalent honest wordings, in both directions. The publish step's own grep uses a subset
    # of these; the rest are phrasings the notes already use to say the same thing, and refusing
    # them would only push someone into rewriting a published note instead of stating the fact.
    # A note that was really installed on a phone is just as required to say so.
    phrases = (
        "not installed on a phone",
        "has not undergone an android device or emulator installation",
        "not been tested on a physical phone",
        "no physical-device test",
        "no device test",
        "not phone-installed",
        "no phone install",
        "installed on a phone",
        "verified on a phone",
    )
    checked = 0
    for module, prefix in sorted(RELEASE_TAG_PREFIX.items()):
        version = module_version(module)
        if not version:
            continue
        note = ROOT / "releases" / f"{prefix}-v{version}.md"
        if not note.exists():
            continue
        text = note.read_text(encoding="utf-8").lower()
        if not any(phrase in text for phrase in phrases):
            rel = note.relative_to(ROOT)
            raise ValueError(
                f"{rel} does not state whether the published bytes were installed on a phone. "
                f"Every release note must contain one of: {phrases}"
            )
        checked += 1
    return checked


def verify_about_links() -> None:
    about_files = {
        "cleaner": ROOT / "cleaner/src/main/java/com/universalrp/cleansweep/ui/AboutScreen.kt",
        "radio": ROOT / "radio/src/main/java/com/universalrp/tamilnadufm/ui/PlayScreens.kt",
        "equalizer": ROOT / "equalizer/src/main/java/com/universalrp/pulseeq/ui/AboutScreen.kt",
        "vocalremover": ROOT / "vocalremover/src/main/java/com/universalrp/vocalremover/MainActivity.kt",
    }
    sister_apps_path = ROOT / "shared/src/main/java/com/universalrp/updates/SisterApps.kt"
    sister_apps_source = sister_apps_path.read_text(encoding="utf-8") if sister_apps_path.exists() else ""
    SUITE_ABOUT_SOURCE = (ROOT / "shared/src/main/java/com/universalrp/updates/SuiteAbout.kt").read_text(encoding="utf-8")
    shared_links = "fun releaseLinks()" in sister_apps_source
    if shared_links:
        expected_sister_tags = (
            'tagPrefix = "sms-guard"', 'version = "1.1.28"',
            'tagPrefix = "live-guard"', 'publishedVersion = "3.24"',
            'tagPrefix = "ramesh-radio"', 'version = "1.35"',
            'tagPrefix = "pulseeq"', 'version = "1.15"', 'publishedVersion = "1.15"',
            'tagPrefix = "rp-vocal-remover-studio"', 'version = "0.1.17"',
            'tagPrefix = "oor-arivippu"', 'version = "1.1.27"',
            'tagPrefix = "secret-message"', 'version = "1.3.1"',
            'tagPrefix = "voice-notes"', 'version = "1.3.5"',
            'tagPrefix = "vasanthi-ai"', 'version = "1.1.7"',
            'tagPrefix = "elderly-launcher"', 'publishedVersion = "1.9"',
            'OFFICIAL_WEBSITE_URL = "https://universalrp2003.github.io/RP-Android-Apps/"',
        )
        missing_tags = [tag for tag in expected_sister_tags if tag not in sister_apps_source]
        if missing_tags:
            raise ValueError(f"Shared sister-app list is missing current app/version entries: {missing_tags}")

    for app, path in about_files.items():
        source = path.read_text(encoding="utf-8")
        if shared_links:
            if "RpIdeasAboutSection" not in source and ("com.universalrp.updates.SisterApps.releaseLinks()" not in source or "com.universalrp.updates.SisterApps.projectLinks()" not in source):
                raise ValueError(f"{app} About does not render the shared sister-app release list and official project links")
        else:
            urls = set(re.findall(r'https://github\.com/universalrp2003/InternetRadio/releases/tag/[^"\\]+', source))
            missing = EXPECTED_RELEASE_URLS - urls
            if missing:
                raise ValueError(f"{app} About is missing release links: {sorted(missing)}")
        if "RpIdeasAboutSection" not in source and ("universalrp2003@gmail.com" not in source or "Arena.ai Agent Mode" not in source or "Project development" not in source):
            raise ValueError(f"{app} About must include the user contact, project-development credit and Arena.ai Agent Mode credit.")
        if re.search(r'\bAuthor\b', source, re.I):
            raise ValueError(f"{app} About still uses the disallowed 'Author' label.")

    oor_path = ROOT / "oorarivippu/src/main/java/com/oorarivippu/voiceannouncer/MainActivity.kt"
    oor_source = oor_path.read_text(encoding="utf-8")
    oor_strings = (ROOT / "oorarivippu/src/main/java/com/oorarivippu/voiceannouncer/BilingualStrings.kt").read_text(encoding="utf-8")
    # Oor's About renders the shared unified section, so its visible credits/links
    # legitimately live in SuiteAbout.kt; include that source in the checked text.
    oor_about_text = oor_source + "\n" + oor_strings + "\n" + SUITE_ABOUT_SOURCE
    # Oor now renders the shared verified public catalog, not the historical 7-tag list
    # still used by the isolated Secret Message preview below.
    for required in (
        'SisterApps.all.filter { it.id != "oorarivippu" }',
        'RpIdeasAboutSection(',
        'https://universalrp2003.github.io/RP-Android-Apps/oor-arivippu-guide.html',
    ):
        if required not in oor_source:
            raise ValueError(f"Oor Arivippu About must use current public metadata and web guide: {required}")
    if re.search(r'https://github\.com/universalrp2003/RP-Android-Apps/releases/tag/', oor_source):
        raise ValueError("Oor Arivippu About must not duplicate hardcoded release tags")
    guide_source = (ROOT / "shared/src/main/java/com/universalrp/updates/AppGuides.kt").read_text(encoding="utf-8")
    oor_guide = guide_source.split("val oorArivippu = GuideContent(", 1)[1].split("// SMS Guard", 1)[0]
    for required in ("Connecting family", "Remembered sharing", "Received towns", "Family privacy",
                     "குடும்ப இணைப்பு", "குடும்பத் தனியுரிமை", "not a separate always-on"):
        if required not in oor_guide:
            raise ValueError(f"Oor built-in bilingual guide is missing current feature guidance: {required}")
    if "30-minute rain & 24×7 cyclone voice alerts" in oor_guide:
        raise ValueError("Oor guide still promises unconditional 24x7 weather monitoring")
    for required in (
        "https://universalrp2003.github.io/RP-Android-Apps/",
        'SisterApps.GITHUB_REPO_URL',
        "universalrp2003@gmail.com",
        "Arena.ai Agent Mode",
        "Project development",
        'RpIdeasAboutSection(',
        'AppUpdates.Control("Oor-Arivippu", automatic = true)',
    ):
        if required not in oor_about_text:
            raise ValueError(f"Oor Arivippu About/updater is missing required content: {required}")
    if re.search(r'\bAuthor\b', oor_about_text, re.I):
        raise ValueError("Oor Arivippu About still uses the disallowed 'Author' label.")

    # Like Oor Arivippu, Animal Sounds takes its official links from the shared directory and router
    # instead of hardcoding release tags, so the URLs are checked in the shared sources too.
    # Owner choice (November 2026): Links = website + GitHub only; "Our apps" = plain names from
    # SisterApps.all with Tamilan Store and DailyVault first, then one website button.
    animal_about = (ROOT / "animalvoice/app/src/main/java/com/universalrp/animalvoice/MainActivity.kt").read_text(encoding="utf-8")
    animal_about += "\n" + sister_apps_source
    for required in (
        "https://universalrp2003.github.io/RP-Android-Apps/",
        "https://github.com/universalrp2003/RP-Android-Apps",
        "universalrp2003@gmail.com",
        "Arena.ai Agent Mode",
        'SisterApps.byId(id)',
        'listOf("tamilanstore", "dailyvault")',
        'SisterApps.OFFICIAL_WEBSITE_URL',
        'SisterApps.GITHUB_REPO_URL',
        'BrowserReleaseUpdates("Animal-Sounds", tamil)',
        'DailyWebsiteUpdateNotice("animalvoice", tamil)',
        'StoreUpdateRouter.openWebsite(this@MainActivity, "animalvoice")',
    ):
        if required not in animal_about:
            raise ValueError(f"Animal Sounds About/updater is missing required content: {required}")
    if 'SisterApps.projectLinks()' in animal_about or 'SisterApps.releaseLinks(' in animal_about:
        raise ValueError("Animal Sounds About must not bring back per-app download links or the legacy mirror link (owner choice, November 2026).")
    if re.search(r'\bAuthor\b', animal_about, re.I):
        raise ValueError("Animal Sounds About still uses the disallowed 'Author' label.")

    sms_source = (ROOT / "smsguard/src/main/java/com/universalrp/smsguard/ui/ControlsTab.kt").read_text(encoding="utf-8")
    if '1.0.0' in sms_source or "https://universalrp2003.github.io/RP-Android-Apps/" not in sms_source:
        raise ValueError("SMS Guard About must read installed version dynamically and link to the official website.")

    secret_about = (ROOT / "secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/AppSettings.kt").read_text(encoding="utf-8")
    secret_app_ids = set(re.findall(r"RP-Android-Apps/#(app-[a-z0-9-]+)", secret_about))
    site_index = (ROOT / "site/index.html").read_text(encoding="utf-8")
    site_app_ids = set(re.findall(r'<h2 id="(app-[a-z0-9-]+)"', site_index))
    # Owner decision (29 December 2026): the shared Secret Message / Phone to Phone About now
    # links the full current directory instead of the historical 17-app snapshot it froze in
    # 2026; every website app — the holding app included — must be linked, and nothing else.
    if secret_app_ids != site_app_ids:
        raise ValueError("Secret Message / Phone to Phone About must link the full current app directory (every app on the website).")
    for required in (
        "https://universalrp2003.github.io/RP-Android-Apps/#regular-apps-title",
        "All RP Ideas apps, guides and source code",
        "Phone to Phone website and guide",
        "Optional Calculator mode is available in Secret Message Settings.",
    ):
        if required not in secret_about:
            raise ValueError(f"Secret Message About is missing required app/guide/Calculator information: {required}")
    # The shared About screen serves both apps, so it must not name a feature the reader's app does
    # not have. The Calculator disclaimer used to be printed unconditionally in Phone to Phone, and
    # the owner reported it as unrelated text in the About section.
    # Compare against code only: a comment explaining why the line was removed naturally quotes it.
    secret_about_code = "\n".join(
        line for line in secret_about.splitlines() if not line.lstrip().startswith("//")
    )
    if "Calculator mode belongs to Secret Message only" in secret_about_code:
        raise ValueError(
            "About must not carry the Phone to Phone Calculator disclaimer: that app has no Calculator "
            "mode, so the line describes a feature the reader cannot see."
        )


def verify_kotlin_format_strings() -> int:
    """Every Kotlin string literal that holds a positional format specifier must escape its `$`.

    Kotlin reads `"%1$d"` as the literal `%1` followed by a template reference to a variable named
    `d`, which fails to compile only once the module is built. Escaping it as `%1\$d` keeps the
    specifier intact for String.format.
    """
    pattern = re.compile(r'(?<!\\)%\d+\$[A-Za-z]')
    checked = 0
    for path in sorted(ROOT.rglob("*.kt")):
        if "build" in path.parts:
            continue
        text = path.read_text(encoding="utf-8")
        checked += 1
        for lineno, line in enumerate(text.splitlines(), 1):
            if pattern.search(line):
                rel = path.relative_to(ROOT)
                raise ValueError(
                    f"{rel}:{lineno} has an unescaped positional format specifier in a Kotlin "
                    f"string literal - Kotlin reads `$x` as a template reference, so the `$` must "
                    f"be written as `\$`: {line.strip()}"
                )
    return checked



# Modules that publish a README next to their source. Each one must start with a markdown heading
# that names its own app.
MODULE_READMES = {
    "cleaner": "Live Guard",
    "radio": "Ramesh Radio",
    "equalizer": "PulseEQ",
    "vocalremover": "Vocal Remover",
    "oorarivippu": "Oor Arivippu",
    "smsguard": "SMS Guard",
    "voicenotes": "Voice Notes",
    "expensetracker": "Expense Tracker",
    "vasanthi": "Vasanthi AI",
    "podcast": "Tamil Podcast Player",
    "launcher": "Elderly Launcher",
}


def verify_module_readmes() -> int:
    """Every module README must still be that module's README.

    Commit a1aaf7d meant to add a website entry and instead overwrote
    expensetracker/README.md with the whole of .github/workflows/pages.yml. Nothing caught it: the
    release-note gates read releases/, the sister-app pins read SisterApps.kt, and no check looked
    at the module READMEs at all, so a file that had become a GitHub Actions workflow shipped in a
    commit whose message said it had just recorded a digest.

    A clobbered file is easy to recognise - a README starts with a markdown heading, and a workflow
    starts with a YAML key - so check exactly that, and name the app in the first line so a file
    swapped between two modules cannot pass either.
    """
    checked = 0
    for module, app_name in sorted(MODULE_READMES.items()):
        path = ROOT / module / "README.md"
        if not path.exists():
            continue
        text = path.read_text(encoding="utf-8").lstrip()
        first = text.split("\n", 1)[0]
        if not first.startswith("# "):
            raise ValueError(
                f"{module}/README.md does not start with a markdown heading (it starts with "
                f"{first[:40]!r}), so it is not this module's README. Restore it from git."
            )
        if app_name.lower() not in first.lower():
            raise ValueError(
                f"{module}/README.md is titled {first[:60]!r}, which does not name {app_name}. "
                f"A README belonging to another module has been written here."
            )
        checked += 1
    return checked


def verify_resource_comments() -> int:
    """No XML comment in any module's values/ may contain a double hyphen.

    A release once failed CI on exactly this. Its strings.xml used
    `<!-- ---------------- the two controls -->` as a section divider, and AAPT rejects any
    comment containing `--` with "The string \"--\" is not permitted within comments". The
    message names a line and a column, but the line is the comment, so nothing about it points at
    the divider, and a full Gradle round is spent to learn that a decorative line of hyphens is
    illegal XML.

    The gate reads every module's `res/values/*.xml` and looks at comment *bodies* only, because
    `<!--` and `-->` themselves contain the pair and a naive search would fail on every file.
    """
    checked = 0
    for module in sorted(RELEASE_TAG_PREFIX):
        values = ROOT / module / "src" / "main" / "res" / "values"
        if not values.is_dir():
            continue
        for path in sorted(values.glob("*.xml")):
            text = path.read_text(encoding="utf-8")
            for match in re.finditer(r"<!--(.*?)-->", text, re.S):
                if "--" in match.group(1):
                    line = text.count("\n", 0, match.start()) + 1
                    raise ValueError(
                        f"{path.relative_to(ROOT)}:{line} has an XML comment containing \"--\", "
                        "which AAPT rejects. Use a plain sentence, or `=`, instead of a line of "
                        "hyphens, as a section divider."
                    )
            checked += 1
    return checked



def verify_no_duplicate_resource_names() -> int:
    """No values XML file may declare the same resource name twice.

    AAPT rejects this with "Found item String/<name> more than one time", which is a build failure
    that costs a full CI cycle and says nothing about which file was edited twice. It happened when
    a scripted insert added a `retry` string that already existed. Checking every module here turns
    it into a local failure instead.
    """
    checked = 0
    for values in sorted(ROOT.rglob("src/main/res/values/*.xml")):
        if "build" in values.parts:
            continue
        text = values.read_text(encoding="utf-8")
        checked += 1
        for kind in ("string", "color", "style", "dimen", "integer", "bool", "string-array"):
            names = re.findall(r'<%s name="([^"]+)"' % kind, text)
            for name in sorted({n for n in names if names.count(n) > 1}):
                rel = values.relative_to(ROOT)
                raise ValueError(
                    f"{rel} declares <{kind} name=\"{name}\"> more than once. AAPT rejects this at "
                    "mergeDebugResources, so it fails the build after every test has already passed."
                )
    return checked


def verify_readme_app_table() -> int:
    """The README's release table must have exactly one row per published app.

    A duplicated row is not cosmetic. The owner reads this table to find the current version of each
    app, and two rows for one app is the exact confusion this repository has already had with stale
    links. This gate exists because a scripted insert during a rebase landed the Elderly Launcher row
    twice on `main`, and every other gate passed.
    """
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    names = []
    for row in readme.splitlines():
        if row.startswith("### "):
            names.append(row[4:].strip())
    duplicates = sorted({n for n in names if names.count(n) > 1})
    if duplicates:
        raise ValueError(
            "README.md lists %s more than once in its release table. A duplicated row tells the "
            "reader two different current versions for one app." % ", ".join(duplicates)
        )
    # The legacy module-release gates above cover twelve core apps. DailyVault, the Android TV Guard
    # and the System App Disabler are normal non-Store apps; Store has its own download section.
    if "DailyVault (தினக்கணக்கு)" not in names or any("Tamilan Store" in n for n in names):
        raise ValueError("README must list DailyVault among regular apps, with Store separate.")
    if not any("Android TV Guard" in n for n in names):
        raise ValueError("README must list the Android TV Guard among the regular apps.")
    if not any("System App Disabler" in n for n in names):
        raise ValueError("README must list the System App Disabler among the regular apps.")
    if not any("Tamilan Keyboard" in n for n in names) or not any("Kurippu" in n for n in names):
        raise ValueError("README must include the published Keyboard and Kurippu entries.")
    # Derive the regular-app total from the shared directory rather than another
    # hand-maintained number. The optional Store is listed in its own section.
    sister_source = (ROOT / "shared/src/main/java/com/universalrp/updates/SisterApps.kt").read_text(encoding="utf-8")
    sister_ids = re.findall(r'SisterApp\(\s*id = "([^"]+)"', sister_source)
    expected = len([app_id for app_id in sister_ids if app_id != "tamilanstore"])
    if not any("Smart Gallery" in n for n in names):
        raise ValueError("README must include Smart Gallery.")
    if len(names) != expected:
        raise ValueError(
            "README.md release table has %d rows but %d apps have published releases. A missing row "
            "is an app a reader cannot find the current version of." % (len(names), expected)
        )
    return len(names)


def verify_module_versions_match_sister_apps() -> int:
    """Every module's versionName must equal the version its SisterApps entry advertises.

    The sister-app list is the only place an app learns a sibling's version, and it is hand-maintained
    next to twelve other entries. It went stale twice in one afternoon while both modules were being
    bumped, and nothing caught it: the site gate reads the HTML, the README gate reads the README, and
    neither looks here. A stale entry points every app's "our other apps" screen at the previous
    release, which is the same "old info" defect the owner reported on the website.

    The guard against a vacuous pass is explicit: the tree must contain at least ten versioned modules.
    """
    txt = Path("shared/src/main/java/com/universalrp/updates/SisterApps.kt").read_text(encoding="utf-8")
    # Split on the constructor rather than matching to a close paren: several names carry parentheses
    # of their own ("SMS Guard (குறுஞ்செய்தி காவலன்)"), which truncates a lazy .*?\) match.
    chunks = txt.split("SisterApp(")[1:]
    sisters = {}
    for chunk in chunks:
        block = chunk.split("\n        ),")[0]
        mid = re.search(r'id = "([^"]+)"', block)
        ver = re.search(r'version = "([^"]+)"', block)
        if mid and ver:
            sisters[mid.group(1)] = ver.group(1)
    if len(sisters) < 10:
        raise ValueError(
            "only %d SisterApp entries parsed - this gate would verify almost nothing" % len(sisters)
        )

    # A module directory is not a sister-app id: the directory is `cleaner` and the app is `liveguard`,
    # `equalizer` and `pulseeq`. The package name is the identifier both sides actually agree on, so it
    # is what joins them.
    by_package = {}
    for chunk in chunks:
        block = chunk.split("\n        ),")[0]
        pkg = re.search(r'packageName = "([^"]+)"', block)
        ver = re.search(r'version = "([^"]+)"', block)
        if pkg and ver:
            by_package[pkg.group(1)] = ver.group(1)
    if len(by_package) < 10:
        raise ValueError(
            "only %d SisterApp package names parsed - this gate would verify almost nothing"
            % len(by_package)
        )

    checked = 0
    for gradle in sorted(ROOT.glob("*/build.gradle.kts")):
        body = gradle.read_text(encoding="utf-8")
        ver = re.search(r'versionName = "([^"]+)"', body)
        pkg = re.search(r'namespace = "([^"]+)"', body)
        if not ver or not pkg:
            continue
        # Standalone releases do not use the shared SisterApps directory.
        standalone = {"speechengine": "rp-speech-recognition-engine", "voiceengine": "rp-voice-engine", "announcer": "rp-smart-announcer"}
        if gradle.parent.name in standalone:
            slug = standalone[gradle.parent.name]
            # A candidate can be newer than the public APK. Resolve public identity through
            # the live catalog, never by inventing publication pins for an unreleased version.
            feed = json.loads((ROOT / "site/catalog-v13.json").read_text())
            entries = [a for a in feed["apps"] if a["id"] == gradle.parent.name]
            if len(entries) != 1:
                raise ValueError(f"{slug} needs exactly one public catalog entry")
            published = entries[0]["version"]
            pin = json.loads((ROOT / f"docs/{slug}-v{published}-publication-pins.json").read_text())
            def version_tuple(value):
                if not re.fullmatch(r"[0-9]+(?:\.[0-9]+)*", value):
                    raise ValueError(f"Invalid version: {value}")
                return tuple(int(part) for part in value.split("."))
            if (pkg.group(1), published) != (pin["package"], pin["version"]) or pkg.group(1) != "com.universalrp." + gradle.parent.name or version_tuple(ver.group(1)) < version_tuple(published):
                raise ValueError(f"{slug} identity or version differs from publication pins")
            checked += 1
            continue
        if gradle.parent.name in ("expensetracker", "podcast"):
            # Archived apps: delisted from the README, website and Store listings, and removed
            # from SisterApps on purpose. Their gradle stays only so past tags still build.
            checked += 1
            continue
        if gradle.parent.name == "dailyvault":
            if pkg.group(1) != "com.universalrp.dailyvault" or ver.group(1) != "0.6":
                raise ValueError("Daily Vault 0.6 identity/version changed; review publication gates")
            if by_package.get(pkg.group(1)) != ver.group(1):
                raise ValueError("DailyVault directory candidate version differs from source")
            continue
        if gradle.parent.name == "cleaner":
            # Candidate can advance while publishedVersion remains the verified public release, so
            # the module must be at least the published number, never below it and never a stranger.
            published = by_package.get(pkg.group(1))
            if pkg.group(1) != "com.universalrp.cleansweep" or published is None:
                raise ValueError("Live Guard candidate/public versions need review")
            if _version_tuple(ver.group(1)) < _version_tuple(published):
                raise ValueError(
                    "Live Guard source is %s but the shared sister-app list advertises %s"
                    % (ver.group(1), published))
            checked += 1
            continue
        # Published directory versions must match exact promoted releases.
        if gradle.parent.name == "tamilanstore":
            # Candidate version may advance independently of the verified public directory pin.
            if pkg.group(1) != "com.universalrp.tamilanstore" or ver.group(1) != STORE_CANDIDATE_VERSION:
                raise ValueError("Tamilan stable candidate identity/version changed; review publication gates")
            if by_package.get(pkg.group(1)) != STORE_CANDIDATE_VERSION:
                raise ValueError("Tamilan Store candidate directory must match its candidate source version")
            continue
        checked += 1
        if pkg.group(1) not in by_package:
            raise ValueError(
                "module %s (namespace %s) has a versionName but no SisterApps entry"
                % (gradle.parent.name, pkg.group(1))
            )
        if by_package[pkg.group(1)] != ver.group(1):
            raise ValueError(
                "module %s is version %s but SisterApps advertises %s for %s"
                % (gradle.parent.name, ver.group(1), by_package[pkg.group(1)], pkg.group(1))
            )
    if checked < 10:
        raise ValueError("only %d modules checked - the gate is not covering the tree" % checked)
    return checked



def verify_newest_first(site: str, regular_ids: list[str]) -> None:
    """The listing opens with the most recently released app.

    Each card links to its own release tag; the latest-releases table carries the ISO
    release timestamp for that tag. Both the card list and the table are checked,
    because a stale order is worse than no order at all.
    """
    table = dict(
        (tag, when)
        for when, tag in re.findall(
            r'<time datetime="([^"]+)" data-release-tag="([^"]+)"', site
        )
    )
    if len(table) != len(re.findall(r'data-release-tag="[^"]+"', site.split("<tbody>", 1)[1].split("</tbody>", 1)[0])) or len(set(table.values())) != len(table):
        raise ValueError("Every release-table row needs its own ISO release timestamp.")

    stamps = {}
    for chunk in site.split('<h2 id="app-')[1:]:
        card = "app-" + chunk.split('"', 1)[0]
        # Stop at the card's own closing tag so a duplicated block cannot borrow a
        # neighbour's release link, and so one card cannot supply two dates.
        if "</article>" in chunk:
            chunk = chunk[: chunk.index("</article>")]
        tags = [t for t in re.findall(r"/releases/download/([a-z0-9.-]+)/", chunk) if t in table]
        if len(set(tags)) != 1:
            raise ValueError(f"{card} must name exactly one release tag, found {sorted(set(tags))}.")
        stamps[card] = table[tags[0]]
    missing = [card for card in regular_ids if card not in stamps]
    if missing:
        raise ValueError(f"Cards without a release date: {missing}")

    by_card = [stamps[card] for card in regular_ids]
    if by_card != sorted(by_card, reverse=True):
        raise ValueError(
            "The regular apps section must list the most recently released app first. "
            f"Newest-first order is {sorted(by_card, reverse=True)}; found {by_card}."
        )

    tbody = site.split("<tbody>", 1)[1].split("</tbody>", 1)[0]
    row_order = re.findall(r'data-release-tag="([^"]+)"', tbody)
    if len(row_order) != len(table):
        raise ValueError(f"The latest-releases table must name {len(table)} releases, found {len(row_order)}.")
    if row_order != sorted(row_order, key=lambda tag: table[tag], reverse=True):
        raise ValueError(
            "The latest-releases table must list the newest release first. "
            f"Newest-first is {sorted(row_order, key=lambda tag: table[tag], reverse=True)}."
        )


def verify_site_versions_match_downloads() -> int:
    """Every version the website states must be the version it actually downloads.

    The owner's complaint about this page was that it showed old information, and he was right in
    three places that had nothing to do with any release: the Live Guard card offered 2.72 when
    2.73 was current, the Ramesh Radio card offered 1.25 when 1.26 was current, and the JSON-LD
    `softwareVersion` values lagged their own `downloadUrl` by a release or two.

    The download link is the thing that matters - it is what a visitor clicks - so it is the source
    of truth and every other version string is checked against it. That direction is deliberate: a
    card whose badge says 2.73 but links to 2.72 is a broken download, while the reverse is only a
    cosmetic mismatch, and only one of those can be caught by comparing to the link.
    """
    site = (ROOT / "site" / "index.html").read_text(encoding="utf-8")

    # The JSON-LD block: softwareVersion and downloadUrl sit on adjacent lines in one entry.
    entries = re.findall(
        r'"softwareVersion": "([^"]+)",\s*\n\s*"downloadUrl": "[^"]*/(?:apks/|releases/download/[a-z0-9.-]+/)[A-Za-z0-9._-]*?-v([0-9][0-9A-Za-z.]*)\.apk"',
        site,
    )
    if not entries:
        raise ValueError(
            "site/index.html has no JSON-LD softwareVersion/downloadUrl pairs, so this gate would "
            "check nothing."
        )
    mismatched = [
        f"{stated} vs {linked}"
        for stated, linked in entries
        if stated != linked
    ]
    if mismatched:
        raise ValueError(
            "site/index.html states a version its own download link does not match: "
            + ", ".join(mismatched)
        )

    # The download buttons, both in the latest-releases table and in the app cards: the asset name,
    # the release tag it points at and the stated version must all name the same file.
    buttons = re.findall(
        r'data-apk="[^"]+" data-name="([A-Za-z0-9._-]+)\.apk" '
        r'data-sha="[0-9a-f]{64}" data-status="[a-z][a-z-]*" '
        r'href="https://github\.com/universalrp2003/RP-Android-Apps/releases/download/([a-z0-9.-]+)/\1\.apk"',
        site,
    )
    if not buttons:
        raise ValueError(
            "site/index.html has no verified download buttons, so this gate would check nothing."
        )
    broken = [
        f"{asset} at {tag}"
        for asset, tag in buttons
        if not tag.endswith("-v" + asset_tag(asset))
    ]
    if broken:
        raise ValueError(
            "site/index.html has download buttons whose asset and release tag disagree: "
            + ", ".join(broken)
        )

    # The latest-releases table must offer exactly one row per published app, and the version it
    # prints must be the version its own button downloads. A table that lists nine of the ten apps,
    # or that names a version the button does not serve, is the "old info" the owner reported.
    rows = re.findall(
        r'<td class="lver">v([0-9][0-9A-Za-z.]*)</td>\s*\n\s*'
        r'<td class="lsize">[^<]*</td>\s*\n\s*'
        r'<td class="ldl"><a class="btn btn-primary"[^>]*data-name="([A-Za-z0-9._-]+\.apk)"',
        site,
    )
    if not rows:
        raise ValueError(
            "site/index.html has no latest-releases table rows, so the table is missing or empty."
        )
    row_mismatch = [
        f"row says {stated} but downloads {asset_tag(asset.removesuffix('.apk'))}"
        for stated, asset in rows
        if stated != asset_tag(asset.removesuffix('.apk'))
    ]
    if row_mismatch:
        raise ValueError(
            "site/index.html latest-releases table: " + ", ".join(row_mismatch)
        )

    # The current Store catalog includes newer apps not yet in the baked-in sister directory.
    # Use its release identities plus the separately listed optional Store for website parity.
    sister_source = (ROOT / "shared" / "src" / "main" / "java" / "com" / "universalrp" / "updates" / "SisterApps.kt").read_text(encoding="utf-8")
    sister_count = len(re.findall(r'^\s+SisterApp\(', sister_source, re.M))
    catalog_apps = json.loads((ROOT / "site/catalog-v13.json").read_text(encoding="utf-8"))["apps"]
    expected_apps = len(catalog_apps) + 1
    if len(rows) != expected_apps:
        raise ValueError(
            f"site/index.html latest-releases table has {len(rows)} rows, but the current catalog plus Store lists "
            f"{expected_apps} apps. A missing row is an app a visitor cannot find from the top of "
            "the page."
        )
    if len(entries) != expected_apps:
        raise ValueError(
            f"site/index.html JSON-LD ItemList has {len(entries)} entries, but the current catalog plus Store lists "
            f"{expected_apps} apps."
        )

    # Count parity alone can hide a duplicated app and a missing app. Compare the
    # actual release identities and asset names across all three public lists.
    sister_entries = re.findall(r"SisterApp\((.*?)\n\s*\),", sister_source, re.S)
    expected_tags = set()
    sister_id_tags = {}
    for entry in sister_entries:
        app_id = re.search(r'\bid\s*=\s*"([^"]+)"', entry)
        tag_prefix = re.search(r'tagPrefix\s*=\s*"([^"]+)"', entry)
        version = re.search(r'publishedVersion\s*=\s*"([^"]+)"', entry)
        if not version:
            version = re.search(r'\bversion\s*=\s*"([^"]+)"', entry)
        if not app_id or not tag_prefix or not version:
            raise ValueError("SisterApps.kt entry lacks an id or public release tag/version.")
        tag = f"{tag_prefix.group(1)}-v{version.group(1)}"
        expected_tags.add(tag)
        sister_id_tags[app_id.group(1)] = tag
    if len(sister_entries) != sister_count or len(expected_tags) != sister_count or len(sister_id_tags) != sister_count:
        raise ValueError("SisterApps.kt does not contain one unique public release per app.")
    catalog_tags = {entry["releaseUrl"].rsplit("/", 1)[-1] for entry in catalog_apps}
    if len(catalog_tags) != len(catalog_apps):
        raise ValueError("Current catalog must contain unique release identities.")
    store_tag = sister_id_tags["tamilanstore"]
    if expected_tags - {store_tag} - catalog_tags or store_tag in catalog_tags:
        raise ValueError("Current catalog and sister-app releases disagree.")
    website_only_tags = catalog_tags - (expected_tags - {store_tag})
    if website_only_tags:
        raise ValueError("Unexpected standalone releases outside the shared directory.")
    expected_tags = catalog_tags | {store_tag}

    ld_blocks = [json.loads(block) for block in re.findall(
        r'<script type="application/ld\+json">(.*?)</script>', site, re.S
    )]
    item_lists = [data["mainEntity"] for data in ld_blocks
                  if data.get("mainEntity", {}).get("@type") == "ItemList"]
    if len(item_lists) != 1:
        raise ValueError("site/index.html must have exactly one JSON-LD ItemList.")
    items = item_lists[0]["itemListElement"]
    if [item["position"] for item in items] != list(range(1, expected_apps + 1)):
        raise ValueError("JSON-LD ItemList positions must cover every app exactly once.")
    ld_assets, ld_tags = set(), set()
    for item in items:
        app = item["item"]
        asset = app["downloadUrl"].rsplit("/", 1)[-1]
        tag = app["url"].rsplit("/", 1)[-1]
        ld_assets.add(asset)
        ld_tags.add(tag)
        if app["softwareVersion"] != asset_tag(asset.removesuffix(".apk")) or not tag.endswith("-v" + app["softwareVersion"]):
            raise ValueError(f"JSON-LD version/download mismatch for {asset}.")
    if len(ld_assets) != expected_apps or len(ld_tags) != expected_apps or ld_tags != expected_tags:
        raise ValueError("JSON-LD ItemList does not match the current catalog and optional Store.")

    table_downloads = re.findall(
        r'<td class="lsize">([0-9]+\.[0-9]+ MB)</td>\s*\n\s*'
        r'<td class="ldl"><a class="btn btn-primary"[^>]*data-name="([A-Za-z0-9._-]+\.apk)" '
        r'data-sha="([0-9a-f]{64})"[^>]* '
        r'href="https://github\.com/universalrp2003/RP-Android-Apps/releases/download/([a-z0-9.-]+)/\2"',
        site,
    )
    if len(table_downloads) != expected_apps:
        raise ValueError("Latest Releases table lacks a size, SHA-256 and release link for every app.")
    table_sizes = {asset: size for size, asset, _, _ in table_downloads}
    table_shas = {asset: sha for _, asset, sha, _ in table_downloads}
    table_assets = set(table_sizes)
    table_tags = {tag for _, _, _, tag in table_downloads}
    if len(table_assets) != expected_apps or table_assets != ld_assets or table_tags != expected_tags:
        raise ValueError("Latest Releases table and JSON-LD do not list the same unique app releases.")

    cards = re.split(r'(?=<article class="card"[ >])', site)[1:]
    cards = [card for card in cards if card.startswith('<article class="card"')]
    if len(cards) != expected_apps:
        raise ValueError(
            f"site/index.html has {len(cards)} app cards, but the current catalog plus Store lists {expected_apps} apps."
        )
    card_assets, card_tags = set(), set()
    for card in cards:
        btn = re.search(
            r'data-name="([A-Za-z0-9._-]+\.apk)"[^>]*data-sha="([0-9a-f]{64})"[^>]* '
            r'href="https://github\.com/universalrp2003/RP-Android-Apps/releases/download/([a-z0-9.-]+)/\1"',
            card,
        )
        if not btn:
            raise ValueError("site/index.html has an app card without a verified APK release link.")
        asset_name, btn_sha, release_tag = btn.groups()
        card_assets.add(asset_name)
        card_tags.add(release_tag)
        printed_shas = re.findall(r"SHA-256:\s*([0-9a-f]{64})", card)
        if not printed_shas or any(s != btn_sha for s in printed_shas) or table_shas[asset_name] != btn_sha:
            raise ValueError(
                f"site/index.html card for {asset_name} prints SHA-256 {printed_shas} "
                f"that disagrees with card/table data-sha {btn_sha}/{table_shas[asset_name]}."
            )
        badge = re.search(r'<span class="ver">v([0-9][0-9A-Za-z.]*)\s*·', card)
        if not badge or badge.group(1) != asset_tag(asset_name.removesuffix(".apk")):
            raise ValueError(f"site/index.html card version badge disagrees with {asset_name}.")
        mini_size = re.search(r'<div class="mini">([0-9]+\.[0-9]+ MB)\b', card)
        if not mini_size:
            raise ValueError(f"site/index.html card for {asset_name} does not show its APK size.")
        if mini_size.group(1) != table_sizes[asset_name]:
            raise ValueError(
                f"site/index.html card for {asset_name} prints {mini_size.group(1)} "
                f"while the latest-releases table says {table_sizes[asset_name]}."
            )
    if len(card_assets) != expected_apps or card_assets != table_assets or card_tags != expected_tags:
        raise ValueError("App cards, Latest Releases table and JSON-LD do not list the same unique releases.")

    english_counts = [int(n) for n in re.findall(r"\ball (\d+) RP Ideas apps\b", site)]
    tamil_counts = [int(n) for n in re.findall(r"அனைத்து (\d+) RP Ideas செயலிகள்", site)]
    hyphen_counts = [int(n) for n in re.findall(r"\b(\d+)-app\b", site)]
    if english_counts != [17, 17] or tamil_counts != [17, 17]:
        raise ValueError("Both PulseEQ/Vocal Remover cards must use the current English and Tamil suite counts.")
    if not hyphen_counts or any(n not in (17, expected_apps) for n in hyphen_counts):
        raise ValueError(f"site/index.html suite counts {hyphen_counts} disagree with SisterApps.kt ({expected_apps}).")
    # Owner-authorized grouping: thirteen normal non-Store apps (including DailyVault)
    # and the separate optional Store. DailyVault retains browser-only updates.
    optional_ids = ("tamilanstore",)
    if not set(optional_ids).issubset(sister_id_tags):
        raise ValueError("SisterApps.kt does not identify the website's optional companions.")
    optional_count = len(optional_ids)
    non_store_count = expected_apps - optional_count
    optional_tags = {sister_id_tags[app_id] for app_id in optional_ids}
    if len(table_tags & optional_tags) != optional_count or len(table_tags - optional_tags) != non_store_count:
        raise ValueError("Latest Releases table does not match the website's non-Store/optional grouping.")
    expected_intro = (
        f"({non_store_count} non-Store apps + {optional_count} optional: "
        "Tamilan Store)"
    )
    if expected_intro not in site:
        raise ValueError("Website intro must match the header grouping and keep DailyVault among regular apps.")

    regular = re.search(
        rf'<section class="grid" aria-label="{non_store_count} regular Android applications">(.*?)</section>',
        site, re.S,
    )
    optional = re.search(r'<section class="grid" aria-label="Optional Tamilan Store">(.*?)</section>', site, re.S)
    if not regular or not optional:
        raise ValueError(f"Website must separate the {non_store_count} regular app cards from optional Store.")
    ids = re.findall(r'<h2 id="(app-[^"]+)"', regular[1])
    if len(ids) != non_store_count or "app-tamilan-store" in ids:
        raise ValueError(
            f"The regular apps section must hold exactly {non_store_count} non-Store cards."
        )
    # Order is a promise to the reader, so it is checked rather than trusted.
    verify_newest_first(site, ids)
    if re.findall(r'<h2 id="(app-[^"]+)"', optional[1]) != ["app-tamilan-store"]:
        raise ValueError("Only Tamilan Store belongs in the separate optional section.")

    if re.search(r"https://github\.com/universalrp2003/RP-Android-Apps/(?:blob|tree)/arena/", site):
        raise ValueError("site/index.html links to a temporary arena/* branch instead of main.")

    return len(entries) + len(buttons), expected_apps


def asset_tag(asset: str) -> str:
    """The version half of an asset name, with or without its extension.

    `CleanSweep-v2.73.apk` -> `2.73`, and `CleanSweep-v2.73` -> `2.73`, because the JSON-LD block
    carries the full filename while the download-button regex captures the name without it.
    """
    match = re.search(r"-v([0-9][0-9A-Za-z.]*)(?:\.apk)?$", asset)
    if not match:
        raise ValueError(f"cannot read a version out of the asset name {asset!r}")
    return match.group(1)



def main() -> int:
    try:
        keys = catalog_keys()
        checked = sum(verify_visible_text(module, keys) for module in ("radio", "equalizer", "vocalremover", "shared"))
        oor_fields = verify_oor_bilingual_catalog()
        verify_app_guides()
        verify_about_links()
        verify_appstrings_accessibility_and_toasts(keys)
        kotlin_files = verify_kotlin_format_strings()
        notes_checked = verify_release_notes_honesty()
        tamil_notes = verify_release_notes_tamil_section()
        tamil_words = verify_release_notes_tamil_words()
        tamil_blocks = verify_site_tamil_blocks()
        smsguard_catalog = verify_smsguard_bilingual_catalog()
        exhaustive_whens = verify_kotlin_when_exhaustiveness()
        markdown_notes = verify_release_notes_markdown_subset()
        module_readmes = verify_module_readmes()
        resource_comments = verify_resource_comments()
        site_versions, expected_apps = verify_site_versions_match_downloads()
        readme_rows = verify_readme_app_table()
        value_files = verify_no_duplicate_resource_names()
        sister_app_versions = verify_module_versions_match_sister_apps()
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    print(f"PASS: {len(keys)} unique shared Tamil catalog entries; {checked} explicit Compose labels are covered.")
    print(f"PASS: all {oor_fields} Oor Arivippu UI fields have Tamil and English strings and are referenced consistently.")
    print("PASS: all seven apps have bilingual, expandable guides and direct entry points.")
    print(f"PASS: {kotlin_files} Kotlin sources have no unescaped positional format specifiers in string literals.")
    print(f"PASS: {notes_checked} pinned release notes each state their device-test status.")
    print(f"PASS: {tamil_notes} pinned release notes each carry exactly one Tamil section, last, for the in-app update screen.")
    print(f"PASS: {tamil_words} pinned release notes keep their Tamil sections free of stray Latin words.")
    print(f"PASS: {tamil_blocks} published files use Tamil and no other Indic script.")
    print(f"PASS: {smsguard_catalog} SMS Guard UI fields are assigned in both languages.")
    print(f"PASS: {exhaustive_whens} Kotlin enums have no `when` that misses a branch.")
    print(f"PASS: {markdown_notes} pinned release notes use only the markdown the in-app update screen can render.")
    print(f"PASS: {module_readmes} module READMEs are still their own module's README.")
    print(f"PASS: {resource_comments} values XML files have no comment containing a double hyphen.")
    print(f"PASS: README.md lists {readme_rows} published apps exactly once each.")
    print(f"PASS: {value_files} values XML files declare no resource name twice.")
    print(f"PASS: all {sister_app_versions} versioned modules agree with their SisterApps entries.")
    print(f"PASS: every version the website states is the version its own download link serves ({site_versions} download links, all {expected_apps} apps in the latest-releases table).")
    print("PASS: all four legacy About sections and the Oor Arivippu About/update screen have their required release links and contributor credits.")
    print("Source-only check; translated meaning, Kotlin compilation, runtime layout and device behavior still require their own checks.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
