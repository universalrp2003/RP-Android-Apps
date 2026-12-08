"""Keep default PulseEQ text legible against its dark root background."""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]


def rgb_from_source(name):
    theme = (ROOT / "equalizer/src/main/java/com/universalrp/pulseeq/ui/EqTheme.kt").read_text()
    match = re.search(rf"val {name} = Color\(0xFF([0-9A-Fa-f]{{6}})\)", theme)
    if not match:
        raise AssertionError(f"Could not find {name} as an opaque RGB color")
    value = match.group(1)
    return tuple(int(value[i:i + 2], 16) / 255 for i in (0, 2, 4))


def luminance(rgb):
    channels = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in rgb]
    return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2]


class PulseEqThemeContractTest(unittest.TestCase):
    def test_root_provides_light_default_content_color_for_unstyled_text(self):
        root = (ROOT / "equalizer/src/main/java/com/universalrp/pulseeq/ui/EqRoot.kt").read_text()
        self.assertIn("CompositionLocalProvider(LocalContentColor provides TextPrimary)", root)
        self.assertRegex(root, r"CompositionLocalProvider\(LocalContentColor provides TextPrimary\)\s*\{\s*Box\(")

        foreground = luminance(rgb_from_source("TextPrimary"))
        background = luminance(rgb_from_source("Bg"))
        self.assertGreaterEqual((foreground + 0.05) / (background + 0.05), 7.0)

    def test_band_gain_readouts_stay_single_line_in_the_narrow_fader_columns(self):
        screen = (ROOT / "equalizer/src/main/java/com/universalrp/pulseeq/ui/EqualizerScreen.kt").read_text()
        gain_readout = screen.split("// Gain readout", 1)[1].split("// The rail + LED fill", 1)[0]
        self.assertIn("fontSize = 8.sp", gain_readout)
        self.assertIn("maxLines = 1", gain_readout)
        self.assertIn("softWrap = false", gain_readout)
        self.assertIn("modifier = Modifier.fillMaxWidth()", gain_readout)


if __name__ == "__main__":
    unittest.main()
