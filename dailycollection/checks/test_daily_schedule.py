"""Source contracts and independently decrypted invented sample; not Android runtime proof."""
import hashlib
import json
from datetime import date, timedelta
from pathlib import Path
import unittest
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / 'app/src/main/java/com/universalrp/dailycollection'

class DailyChecks(unittest.TestCase):
    def test_every_day_and_holidays(self):
        calendar = (MAIN / 'CollectionCalendar.kt').read_text()
        self.assertNotIn('plusWeeks', calendar)
        self.assertNotIn('TemporalAdjusters', calendar)
        self.assertNotIn('dayOfWeek', calendar)
        state = (MAIN / 'NotebookState.kt').read_text()
        self.assertNotIn('event.date.dayOfWeek', state)
        continuation = (MAIN / 'BookContinuation.kt').read_text()
        self.assertNotIn('to.collectionDay !=', continuation)
        self.assertIn('/ 80', continuation)

    def test_eighty_day_pages_and_controls(self):
        ui = (MAIN / 'NotebookComponents.kt').read_text()
        self.assertIn('items((1..80).toList())', ui)
        self.assertIn('repeat(80)', ui)
        self.assertIn('repeat(16)', ui)
        self.assertNotIn('cycle * 10', ui)
        self.assertIn('repeat(8) { section ->', ui)
        self.assertIn('repeat(10) { column ->', ui)
        self.assertIn('val i = section * 10 + column', ui)
        self.assertIn('rowIdentity-${loan.id}-$section', ui)
        rules = (MAIN / 'NotebookRules.kt').read_text()
        self.assertIn('maxWeek % 80', rules)
        self.assertIn('(cycle + 1) * 80', rules)
        self.assertIn('(cycle - 1) * 80 + 1', rules)
        self.assertNotIn('cycle * 10', rules)

    def test_daily_encrypted_sample_has_eighty_dates_and_correct_balances(self):
        sample = (ROOT / 'samples/DailyCollection-DEMO.dvasool').read_bytes()
        self.assertEqual(sample[:4], b'DCB\x01')
        key = hashlib.pbkdf2_hmac('sha256', b'Demo-Daily-2026', sample[4:20], 210000, 32)
        data = json.loads(AESGCM(key).decrypt(sample[20:32], sample[32:], sample[:32]))
        expected = json.loads((ROOT / 'samples/sample-expectations.json').read_text())
        for loan in data['loans']:
            row = next(r for r in expected['loans'] if r['id'] == loan['id'])
            self.assertEqual(80, len(row['dates']))
            day = date.fromisoformat(loan['started'])
            for actual in row['dates']:
                day += timedelta(days=1)
                while any(c['book'] == loan['book'] and c['date'] == day.isoformat() and c['skipped'] for c in data['collectionDays']):
                    day += timedelta(days=1)
                self.assertEqual(day.isoformat(), actual)
            paid = sum(a['after']['amount'] or 0 for a in data['audits'] if a['after']['loan'] == loan['id'])
            self.assertEqual(row['remaining'] * 100, loan['total'] - paid)

    def test_weekly_and_daily_backups_cannot_be_confused(self):
        crypto = (MAIN / 'BackupCrypto.kt').read_text()
        self.assertIn('0x44,0x43,0x42,0x01', crypto)
        activity = (MAIN / 'MainActivity.kt').read_text()
        self.assertNotIn('DayOfWeek.values()', activity)
        self.assertIn('தின வசூல்', activity)
