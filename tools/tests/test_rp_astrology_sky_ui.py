"""RP Astrology 0.8.17 sky UI contract: no platform dialogs, one editor.

Owner report: tapping the date/time controls on the Live 3D Sky crashed with
`WindowManager$BadTokenException`, because LiveSkyScreen built
`android.app.DatePickerDialog` / `android.app.TimePickerDialog` from
`LocalContext.current` — which is a `ContextWrapper` (no Activity window token)
inside the app's Compose host, and is always token-less on some MIUI/Android 16
builds.

The fix was structural, so these tests pin the structure rather than the crash:

  * no platform date/time dialog anywhere in the module (Compose dialogs own
    their own window and cannot hit a dead token);
  * the sky has exactly TWO small editors (owner 0.8.23 split): a compact
    date/time `AlertDialog` (shared dd/MM/yyyy + hh:mm fields, AM/PM toggle,
    Now reset) and a compact place `AlertDialog` (search, saved/frequent
    places, collapsed custom coordinates) — replacing the one giant
    combined sheet, which buried every control under the Panchangam Pulse
    card and quick-action chips;
  * the old duplicated bottom controls stay gone (four camera pills,
    Live/Now, 1h/s, 1d/s, a second Play/Pause and a clouds row), and the dome
    is centred from the measured header/dock insets instead of a screen
    constant.
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MODULE = ROOT / "rpastrology" / "app" / "src" / "main" / "java" / "com" / "universalrp" / "rpastrology"
LIVE_SKY = MODULE / "ui" / "LiveSkyScreen.kt"


def strip_comments(source):
    """Drops // and /* */ comments so prose about a removed API is not a hit."""
    source = re.sub(r"/\*.*?\*/", "", source, flags=re.S)
    return "\n".join(line.split("//", 1)[0] for line in source.splitlines())


def kotlin_sources():
    return sorted(MODULE.rglob("*.kt"))


class SkyUiContractTest(unittest.TestCase):

    def test_no_platform_date_or_time_dialog_in_the_module(self):
        offenders = []
        for path in kotlin_sources():
            body = strip_comments(path.read_text(encoding="utf-8"))
            for needle in ("android.app.DatePickerDialog", "android.app.TimePickerDialog"):
                if needle in body:
                    offenders.append(f"{path.relative_to(ROOT)}: {needle}")
        self.assertEqual([], offenders, "platform date/time dialogs crash without an Activity token")

    def test_live_sky_uses_two_small_compose_dialogs(self):
        body = LIVE_SKY.read_text(encoding="utf-8")
        code = strip_comments(body)
        # Owner 0.8.23: the giant combined sheet is gone; two small dialogs.
        self.assertNotIn("ModalBottomSheet(", code)
        self.assertNotIn("fun SkyDateTimePlaceSheet(", code)
        self.assertEqual(2, code.count("AlertDialog("), "one date/time dialog + one place dialog")
        self.assertIn("fun SkyDateTimeDialog(", code)
        self.assertIn("fun SkyPlaceDialog(", code)
        self.assertIn("AutoSlashDateField(", code, "dd/MM/yyyy field must be reused")
        self.assertIn("ClockTimeField(", code, "hh:mm field must be reused")
        self.assertNotIn("fun SkyPlacePicker(", code)
        self.assertNotIn("fun SkyTimePlaceBar(", code)

    def test_duplicate_bottom_controls_stay_removed(self):
        code = strip_comments(LIVE_SKY.read_text(encoding="utf-8"))
        for gone in ("fun SkyTimePlaceBar(", "Live (Now)"):
            self.assertNotIn(gone, code, f"{gone} duplicated a control that now has one home")
        # Exactly three mini-bar pills above the dock — no fourth row.
        self.assertEqual(1, code.count("fun SkyMiniBar("))
        bar = code.split("fun SkyMiniBar(", 1)[1]
        bar = bar.split("\n}\n", 1)[0]
        self.assertEqual(3, bar.count("SkyChip("), "the mini-bar is exactly three pills")
        self.assertNotIn('"1h/s"', bar)
        self.assertNotIn('"1d/s"', bar)
        # Four camera modes cycle behind ONE pill.
        for mode in ("DOME(", "HORIZON(", "TOP(", "ORBIT("):
            self.assertIn(mode, code)
        self.assertIn("cameraMode.next()", code)

    def test_header_is_two_lines_and_never_repeats_the_place(self):
        raw = LIVE_SKY.read_text(encoding="utf-8")
        code = strip_comments(raw)
        self.assertIn("SkyIconToggle(", code)
        # Owner 0.8.24 polish: seconds dropped from BOTH clock chips
        # (dd/MM/yyyy hh:mm a) so AM/PM never ellipsizes; one shared
        # no-seconds formatter feeds the normal + full-screen pills.
        self.assertEqual(0, code.count("SlashClock.stampText("))
        self.assertEqual(2, code.count("skyClockChipText(shownDate, shownTime)"))
        self.assertIn("%02d:%02d %s", code)
        self.assertNotIn("%02d:%02d:%02d", code)
        # Coordinates belong to the place dialog only; the header never prints them.
        header = raw.split("Slim glass top header", 1)[1].split("Floating bottom HUD", 1)[0]
        self.assertNotIn("%.4f", header)
        self.assertNotIn("%.2f", header)
        self.assertNotIn("place.lat", header)
        self.assertNotIn("place.lon", header)

    def test_dome_is_centred_from_measured_insets(self):
        code = strip_comments(LIVE_SKY.read_text(encoding="utf-8"))
        self.assertIn("onSizeChanged { headerHeightPx = it.height }", code)
        self.assertIn("onSizeChanged { footerHeightPx = it.height }", code)
        self.assertIn("SkyProjectionEngine.skyViewport(", code)
        self.assertIn("SkyProjectionEngine.domeScalePx(", code)
        self.assertNotIn("h * 0.48f", code, "raw screen-height centring must not come back")

    def test_fullscreen_top_hud_is_two_rows(self):
        # Owner 0.8.24 polish: the full-screen HUD stopped cramming five
        # items onto one row (the date/place chips ellipsized). Row 1 =
        # view switch left + Exit right; row 2 = clock + place chips
        # full-width over a subtle scrim.
        raw = LIVE_SKY.read_text(encoding="utf-8")
        hud = raw.split("Full-screen top HUD", 1)[1].split("Full-screen bottom HUD", 1)[0]
        self.assertIn("SpaceBetween", hud, "row 1: switch left, Exit right")
        self.assertGreaterEqual(hud.count("Row("), 3, "row 1 + switch segment + row 2")
        self.assertIn("skyClockChipText(shownDate, shownTime)", hud)
        self.assertIn('"✕"', hud)

    def test_solar_label_collision_gates_are_pinned(self):
        # Owner 0.8.24 polish: Moon label zoom gate (1.6 compact / 1.8
        # true), true-scale inner labels hidden below 1.8, compact 25°
        # nudge alternation — the rules live in the pure engine (covered
        # by SolarSystemEngineTest); the canvas must call them. Saturn's
        # orbit sits ~0.84 inside the ring-inner radius, label inward.
        code = strip_comments(LIVE_SKY.read_text(encoding="utf-8"))
        self.assertIn("SolarSystemEngine.labelVisible(", code)
        self.assertIn("SolarSystemEngine.compactNudgedLabels(", code)
        engine = (MODULE / "engine" / "SolarSystemEngine.kt").read_text(encoding="utf-8")
        self.assertIn("fun labelVisible(", engine)
        self.assertIn("fun compactNudgedLabels(", engine)
        # Ring geometry now lives in AU in the engine (owner upgrade):
        # RING_INNER_AU = AU_MAX / 0.851 keeps Saturn's aphelion at the
        # same ~0.84 of the ring-inner radius as the old ringInnerR pin.
        self.assertIn("RING_INNER_AU", code)
        self.assertIn("AU_MAX / 0.851", engine)
        self.assertIn("body == SolarBody.SATURN ||", code)

    def test_solar_camera_upgrade_is_pinned(self):
        # Owner upgrade: 0.7-16 pinch (+deep while following), free pan,
        # Focus/Follow (re-tap chip, double-tap body, info-strip pill),
        # Reset glide, 2D/3D perspective tilt with depth-sorted layers,
        # and the shared procedural planet renderer in both views.
        code = strip_comments(LIVE_SKY.read_text(encoding="utf-8"))
        engine = (MODULE / "engine" / "SolarSystemEngine.kt").read_text(encoding="utf-8")
        self.assertIn("fun pinchZoom(", engine)
        self.assertIn("fun focusZoomFor(", engine)
        self.assertIn("fun projectTilted(", engine)
        self.assertIn("fun discRadiusPx(", engine)
        self.assertIn("fun detailForZoom(", engine)
        self.assertIn("SolarSystemEngine.pinchZoom(", code)
        self.assertIn("SolarSystemEngine.focusZoomFor(", code)
        self.assertIn("solarFocusBody(body)", code)
        self.assertIn("onDoubleTapBody", code)
        self.assertIn("solarResetView()", code)
        self.assertIn("fsSolar3D", code)
        self.assertIn("drawProceduralBody(", code)
        self.assertIn("drawProceduralSun(", code)
        self.assertIn("drawSaturnRings(", code)
        self.assertIn("drawTerminatorShell(", code)
        # Sky telescope zoom range pinned in the full-screen handler.
        self.assertIn("coerceIn(1f, 10f)", code)

    def test_gesture_controller_is_pinned(self):
        # Owner gesture fix: 1 finger rotates, 2 fingers pan + pinch
        # only (no twist/tilt), centroid-anchored zoom, and the
        # hadMultiTouch latch suppressing the leftover finger after a
        # 2-to-1 lift. The mode/anchor math lives in the pure engines
        # (covered by SolarSystemEngineTest).
        code = strip_comments(LIVE_SKY.read_text(encoding="utf-8"))
        engine = (MODULE / "engine" / "SolarSystemEngine.kt").read_text(encoding="utf-8")
        sky_engine = (MODULE / "engine" / "SkyProjectionEngine.kt").read_text(encoding="utf-8")
        self.assertIn("enum class TouchMode", engine)
        self.assertIn("fun touchMode(", engine)
        self.assertIn("fun anchoredPan(", engine)
        self.assertIn("fun anchoredSkyRotation(", sky_engine)
        self.assertIn("hadMultiTouch", code)
        self.assertIn("TouchMode.ROTATE", code)
        self.assertIn("TouchMode.PINCH_PAN", code)
        self.assertIn("TouchMode.SUPPRESSED", code)
        self.assertIn("onPinchZoom", code)
        self.assertIn("anchoredPan(", code)
        self.assertIn("anchoredSkyRotation(", code)
        self.assertNotIn("detectTransformGestures", code)
        self.assertNotIn("onTransform", code)
        # Full-screen telescope zoom needs dome-scale headroom past 2.6x.
        self.assertIn("coerceIn(0.6f, 12f)", sky_engine)
        # Chip rows carry in-scroll start padding so the first chip is
        # never clipped at the left edge (owner fix).
        self.assertGreaterEqual(code.count(".padding(horizontal = 10.dp)"), 2)

    def test_clock_field_reuses_the_shared_parsers(self):
        field = (MODULE / "ui" / "ClockTimeField.kt").read_text(encoding="utf-8")
        self.assertIn("SlashClock.digitsOf", field)
        self.assertIn("SlashClock.parse", field)
        self.assertIn("ClockColonVisualTransformation", field)


if __name__ == "__main__":
    unittest.main()
