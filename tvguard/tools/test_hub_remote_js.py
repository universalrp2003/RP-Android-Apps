"""Runs the browser remote's own tests (hub_remote_test.js) as part of the TV Guard tool tests.

The remote page is JavaScript inside an Android app: neither the Kotlin compiler nor the Android
unit tests execute it, so without this a typing mistake in it would reach the TV unnoticed.
"""
import os
import shutil
import subprocess
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent


class HubRemoteJavaScriptTest(unittest.TestCase):
    def test_remote_page_behaviour(self):
        node = shutil.which("node")
        if node is None:
            # A build server must not pass by having nothing to run the page with.
            if os.environ.get("CI"):
                self.fail("node is required to test the browser remote page")
            self.skipTest("node is not installed")
        result = subprocess.run(
            [node, str(HERE / "hub_remote_test.js")],
            capture_output=True, text=True, timeout=120, check=False,
        )
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertRegex(result.stdout, r"\b20 of 20 passed\b")


class HubPageFitsAPhoneTest(unittest.TestCase):
    """The hub page is assembled in Kotlin; these read what it would send.

    On 14 December 2026 the owner's phone showed the page three columns wide in tiny print: the
    browser was in "Desktop site" mode, which lays every page out about 980 px wide. Measured in
    headless Chromium for 1.5.11: before, three columns and 12 px text drawn at under 5 px; after,
    one column and 12 px, the same as a phone in its normal mode. A long file name without spaces
    also made the page 1026 px wide on a 393 px phone; after, 393.
    """

    SERVER = HERE.parent / "app/src/main/java/com/universalrp/tvguard/web/LocalWebTransferServer.kt"
    HUB = HERE.parent / "app/src/main/assets/hub"

    def setUp(self):
        self.server = self.SERVER.read_text(encoding="utf-8")
        self.css = (self.HUB / "remote.css").read_text(encoding="utf-8")

    def test_the_fit_script_is_in_the_page_head_whether_or_not_the_remote_is_on(self):
        line = 'append("<script>").append(hubAsset(context, "fit.js")).append("</script>")'
        self.assertEqual(self.server.count(line), 1)
        self.assertLess(self.server.index(line), self.server.index('append("</style></head><body>")'))
        before = self.server[:self.server.index(line)].rstrip().splitlines()[-2]
        self.assertNotIn("policy.remote", before)
        self.assertTrue((self.HUB / "fit.js").is_file())

    def test_columns_follow_the_room_there_is_not_the_width_the_browser_reports(self):
        # A width media query answers 980 px on a phone in desktop mode, however narrow the phone.
        self.assertNotIn("@media (max-width", self.server)
        self.assertNotIn("@media (max-width", self.css)
        self.assertIn(".grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(300px, 100%), 1fr));", self.server)
        self.assertIn(".rc-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(260px, 100%), 1fr));", self.css)

    def test_a_long_name_cannot_widen_the_page(self):
        self.assertIn("td:first-child { overflow-wrap: anywhere; }", self.server)
        self.assertRegex(self.server, r"header \{ display: flex; flex-wrap: wrap;")
        self.assertRegex(self.server, r"\.card h3 \{[^}]*flex-wrap: wrap;[^}]*overflow-wrap: anywhere;")
        self.assertIn("@container (max-width: 520px)", self.server)
        # The buttons' cell stays a table cell on a wide page: as a flex box it stopped short of the row's line.
        self.assertNotIn("td.action-links { display: flex", self.server)
        self.assertRegex(self.server, r"\.card \{[^}]*container-type: inline-size;")

    def test_the_touch_pad_measures_fingers_in_the_phones_own_units(self):
        script = (self.HUB / "remote.js").read_text(encoding="utf-8")
        touch = script[script.index("pad.addEventListener('touchstart'"):script.index("pad.addEventListener('touchcancel'")]
        self.assertEqual(touch.count("clientX"), 3)
        self.assertEqual(touch.count("finger(t.clientX)") + touch.count("finger(event.touches[0].clientX)"), 3)


if __name__ == "__main__":
    unittest.main()
