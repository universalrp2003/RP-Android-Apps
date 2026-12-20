"""Regression checks for the Radio 1.33 foreign stations misfiled as Tamil FM."""
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SEED = ROOT / 'radio/src/main/assets/stations_seed.json'
RADIO = ROOT / 'radio/src/main/java/com/universalrp/tamilnadufm'

# Ids are retained so favourites/history (which use stream URLs) and the index-based
# historical audit remain intact. Category correction is not a new availability audit.
CORRECTED_IDS = {
    'f43d2752-f2c0-4338-8bab-4a5c69564a3b',
    '277ce438-620c-4028-ae65-a90aae0fe28d',
    'ba409c5b-effd-4899-bd31-5fd25043ae27',
    'fdeee02a-ff78-4b28-b40c-0d46777140a9',
    '0cda418c-ec40-4f00-a90f-0ac015b5a8c3',
    'c624d938-ede5-4606-9281-0e666bf4c162',
    '68fbb0e1-6084-45c9-87be-2d88979b7703',
    '0846189f-5a1d-44ed-8523-d206b632b111',
    '70282182-bbe9-419e-ad97-e60e91d8a888',
    '3d0f74c9-828c-4aed-8954-9311fa8946cf',
}


class StationCategoryCorrectionTest(unittest.TestCase):
    def test_corrections_preserve_rows_and_audit_positions(self):
        data = json.loads(SEED.read_text(encoding='utf-8'))
        stations = data['stations']
        affected = [s for s in stations if s['id'] in CORRECTED_IDS]
        self.assertEqual({s['id'] for s in affected}, CORRECTED_IDS)
        self.assertEqual(sum(s['country'] == 'Mexico' for s in affected), 9)
        self.assertEqual(sum(s['country'] == 'Greece' for s in affected), 1)
        self.assertTrue(all(s['category'] == 'other' and s['url'] for s in affected))
        self.assertEqual(data['total'], len(stations))
        self.assertEqual(data['verifiedCount'], sum(s.get('verified', True) for s in stations))
        counts = {key: sum(s['category'] == key for s in stations) for key in data['counts']}
        self.assertEqual(data['counts'], counts)
        self.assertEqual(sum(counts.values()), len(stations))
        receipt = json.loads((ROOT / 'tools/radio_reference/catalogue-audit-receipt.json').read_text())
        for row in receipt['shippedResults']:
            self.assertEqual(stations[row['index']]['name'], row['name'])

    def test_live_directory_does_not_treat_unknown_language_as_tamil(self):
        source = (RADIO / 'data/DirectoryClient.kt').read_text()
        self.assertIn('category = categoryFor(station, Category.OTHER)', source)
        self.assertNotIn('category = categoryFor(station, Category.TAMIL)', source)


if __name__ == '__main__':
    unittest.main()
