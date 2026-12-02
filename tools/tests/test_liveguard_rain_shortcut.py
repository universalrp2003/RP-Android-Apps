from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]

class RainShortcutTest(unittest.TestCase):
    def test_compact_shortcut_opens_official_page_without_prefilled_message(self):
        src = (ROOT/'cleaner/src/main/java/com/universalrp/cleansweep/ui/SimpleWeatherScreen.kt').read_text()
        card = src.split('internal fun TomOrrowShortcut()', 1)[1].split('private fun PlaceSearch', 1)[0]
        self.assertIn('TomOrrowLink.OFFICIAL_PAGE', card)
        self.assertNotIn('Optional external AI service', card)
        self.assertNotIn('Opens Tomorrow.io\'s page', card)
        link = (ROOT/'cleaner/src/main/java/com/universalrp/cleansweep/ui/TomOrrowLink.kt').read_text()
        self.assertIn('"https://www.tom-orrow.io/"', link)
