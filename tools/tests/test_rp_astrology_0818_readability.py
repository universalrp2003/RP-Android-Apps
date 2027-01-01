"""RP Astrology 0.8.18: contrast, place-picker de-duplication, Tamil polish.

Owner report (three separate screenshots / complaints):

  * the Date · Time · Place sheet is a permanently dark surface (#0B1633), but
    its text fields and place rows inherited `LocalContentColor` /
    `contentColorFor(...)` from the theme — in LIGHT mode that resolves to the
    navy `onSurface` #1B2A4A, so labels, values and the whole frequent-places
    list were near-invisible;
  * the place picker listed பள்ளப்பட்டி / திண்டுக்கல் two or three times (the
    current place, profile places and frequent cities were concatenated with
    no shared key), the "Frequently used" header had no relationship to the
    list under it, and typing "Alan" left those cities pinned above the
    (empty) result area;
  * the BTR tab header was clipped, and two KP Brain planet names fused into
    "கேதுமற்றும்" because the Tamil conjunction was concatenated without its
    leading space.

These tests pin the structure and the exact colours rather than the rendering,
since the module is compiled and tested only in CI.
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MODULE = ROOT / "rpastrology" / "app" / "src" / "main" / "java" / "com" / "universalrp" / "rpastrology"
UI = MODULE / "ui"
LIVE_SKY = UI / "LiveSkyScreen.kt"
COLORS = UI / "DarkSurfaceColors.kt"
CLOCK = UI / "ClockTimeField.kt"
DATE = UI / "AutoSlashDateField.kt"
KP_BRAIN = UI / "KpBrainScreen.kt"
BTR = UI / "BtrScreen.kt"
RESULTS = UI / "ResultSections.kt"
ATLAS = MODULE / "kp" / "PlaceAtlas.kt"
NARRATOR = MODULE / "kp" / "KpBrainNarrator.kt"
TA_STRINGS = ROOT / "rpastrology" / "app" / "src" / "main" / "res" / "values-ta" / "strings.xml"


def code(path):
    """Source without comments, so prose about an old colour is not a hit."""
    source = path.read_text(encoding="utf-8")
    source = re.sub(r"/\*.*?\*/", "", source, flags=re.S)
    return "\n".join(line.split("//", 1)[0] for line in source.splitlines())


class SheetContrastTest(unittest.TestCase):

    def test_the_shared_palette_holds_the_owner_exact_values(self):
        body = code(COLORS)
        for literal in ("0xFFF4F7FF", "0xFFC2D0E8", "0xFF9EB0D0", "0xFF4D638E"):
            self.assertIn(literal, body, f"{literal} is the owner-specified sheet colour")
        self.assertIn("0xFFFFB4A9", body, "light coral for errors on dark cards")
        self.assertIn("0xFFFFD580", body, "warm amber for warnings on dark cards")

    def test_field_colours_are_explicit_for_every_state(self):
        body = code(COLORS)
        for prop in (
            "focusedTextColor",
            "unfocusedTextColor",
            "focusedLabelColor",
            "unfocusedLabelColor",
            "focusedPlaceholderColor",
            "unfocusedPlaceholderColor",
            "focusedBorderColor",
            "unfocusedBorderColor",
            "cursorColor",
            "errorBorderColor",
            "errorSupportingTextColor",
        ):
            self.assertIn(prop, body, f"{prop} must be pinned, never inherited from the theme")

    def test_every_sky_field_passes_the_dark_palette(self):
        body = code(LIVE_SKY)
        fields = re.findall(r"OutlinedTextField\(", body)
        self.assertEqual(3, len(fields), "search + latitude + longitude")
        blocks = re.findall(r"OutlinedTextField\((.{0,600}?)\n\s*\)", body, re.S)
        self.assertEqual(3, len(blocks), "search + latitude + longitude")
        for block in blocks:
            self.assertIn(
                "colors = skyFieldColors()",
                block,
                "each OutlinedTextField needs its own explicit colours",
            )

    def test_date_and_time_fields_receive_the_same_palette(self):
        sky = code(LIVE_SKY)
        for field in ("AutoSlashDateField(", "ClockTimeField("):
            self.assertIn(field, sky)
        # Both call sites are followed by an explicit colors = skyFieldColors().
        for match in re.finditer(r"(AutoSlashDateField|ClockTimeField)\((.{0,400}?)\n\s*\)", sky, re.S):
            self.assertIn("colors = skyFieldColors()", match.group(2), match.group(1))
        # …and both widgets accept it instead of hard-coding a theme colour.
        for path in (CLOCK, DATE):
            body = code(path)
            self.assertIn("colors: TextFieldColors? = null", body)
            self.assertIn("colors ?: adaptiveFieldColors()", body)
            self.assertNotIn("MaterialTheme.colorScheme.error", body)

    def test_place_rows_have_explicit_light_text(self):
        body = code(LIVE_SKY)
        self.assertIn("color = if (selected) GOLD else ON_DARK_TEXT", body)
        self.assertIn("ON_DARK_LABEL", body)
        self.assertNotIn("Modifier.fillMaxWidth().clickable { onPick(place) }", body)

    def test_dialog_buttons_do_not_use_the_light_theme_bronze(self):
        # TextButton defaults to colorScheme.primary: #9A6200 in the light
        # theme, i.e. 2.9:1 on the dialogs.
        sky = code(LIVE_SKY)
        # Owner 0.8.23 split the sheet into two small dialogs: date/time
        # (Cancel, OK) + place (custom-coordinates toggle, use-coordinates,
        # Cancel, OK) = 6 buttons, every one on the sheet colours.
        self.assertEqual(6, len(re.findall(r"TextButton\(", sky)), "dialog cancel/ok + place custom/use/cancel/ok")
        self.assertEqual(
            6,
            sky.count("colors = skyTextButtonColors()"),
            "every dialog button must carry the sheet colours",
        )
        self.assertIn("fun skyTextButtonColors()", code(COLORS))

    def test_error_copy_uses_the_coral_token(self):
        self.assertIn("WARN_CORAL", code(LIVE_SKY))
        self.assertNotIn("0xFFFF8A65", code(LIVE_SKY))


class PlacePickerTest(unittest.TestCase):

    def test_rows_are_de_duplicated_across_sections(self):
        atlas = code(ATLAS)
        self.assertIn("fun rowKey(", atlas)
        self.assertIn("fun pointKey(", atlas)
        self.assertIn("fun dedupeRows(", atlas)
        sky = code(LIVE_SKY)
        # A single seen-set threaded through current place, saved places and
        # the frequent list is what removes the repeats.
        self.assertIn("val seen = mutableSetOf<String>()", sky)
        self.assertEqual(2, sky.count("PlaceAtlas.dedupeRows("))
        self.assertNotIn("frequent.forEach { p -> PickerRowPlace", sky)

    def test_frequent_header_sits_above_its_list_and_only_without_a_query(self):
        sky = code(LIVE_SKY)
        header = "அடிக்கடி பயன்படுத்தியவை"
        self.assertIn(header, sky)
        guard = sky.index("if (query.isBlank())")
        header_at = sky.index(header)
        frequent_at = sky.index("val frequentRows")
        self.assertLess(guard, header_at, "the whole block is suppressed while typing")
        self.assertLess(frequent_at, header_at, "the header must precede the frequent rows")
        # Results render before (above) any pinned section.
        results_at = sky.index("results.forEach")
        self.assertLess(results_at, guard)

    def test_search_reads_the_whole_atlas(self):
        atlas = code(ATLAS)
        self.assertIn("fun searchIncludingExtended(", atlas)
        self.assertIn("if (!extendedLoaded) loadExtended(context)", atlas)
        sky = code(LIVE_SKY)
        self.assertIn("PlaceAtlas.searchIncludingExtended(context, q, 12)", sky)
        self.assertIn("PlaceAtlas.loadExtended(context)", sky)
        # English query is case-folded, Tamil is matched as-is: both names.
        self.assertIn("place.nameEn.lowercase(Locale.ROOT).contains(q)", atlas)
        self.assertIn("place.nameTa.lowercase(Locale.ROOT).contains(q)", atlas)


class WarningTextTest(unittest.TestCase):

    def test_kp_brain_never_prints_a_fill_colour_as_text(self):
        body = code(KP_BRAIN)
        self.assertNotIn("color = badgeColor", body)
        self.assertNotIn("color = verdictColor", body)
        self.assertIn("warnCoral()", body)
        self.assertIn("warnAmber()", body)
        self.assertIn("onVerdictFill(", body)

    def test_btr_failed_rows_and_negative_rows_use_the_tokens(self):
        body = code(BTR)
        self.assertNotIn("colorScheme.error", body)
        self.assertIn("warnCoral()", body)
        self.assertIn("warnAmber()", body)

    def test_result_sections_drop_the_hardcoded_orange(self):
        self.assertNotIn("0xFFFF5722", code(RESULTS))


class TamilPolishTest(unittest.TestCase):

    def test_btr_tab_header_is_short_enough_for_the_tab_bar(self):
        body = TA_STRINGS.read_text(encoding="utf-8")
        self.assertIn(
            '<string name="btr_title">பிறந்த நேர திருத்தம் (BTR)</string>',
            body,
        )
        self.assertNotIn("துல்லியமான பிறந்த நேரத்தை கண்டறியும் ஆராய்ச்சி", body)

    def test_tamil_conjunction_keeps_its_leading_space(self):
        self.assertNotIn("கேதுமற்றும்", code(NARRATOR))
        offenders = []
        for path in sorted(MODULE.rglob("*.kt")):
            if re.search(r"\}மற்றும்", code(path)):
                offenders.append(path.relative_to(ROOT).as_posix())
        self.assertEqual([], offenders, "'மற்றும்' needs a space before it")
        self.assertIn('"${names[0]} மற்றும் ${names[1]}"', code(NARRATOR))


if __name__ == "__main__":
    unittest.main()
