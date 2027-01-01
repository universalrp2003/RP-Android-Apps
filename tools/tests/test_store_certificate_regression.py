import re
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

class StoreCertificateRegression(unittest.TestCase):
    def test_store_pin_matches_release_preparation_not_retired_identity(self):
        prepare = (ROOT/'tools/prepare_release_signing.py').read_text()
        catalog = (ROOT/'tamilanstore/src/main/java/com/universalrp/tamilanstore/Catalog.kt').read_text()
        pin = re.search(r'EXPECTED_SIGNER = "([a-f0-9]{64})"', prepare).group(1)
        self.assertIn(f'const val SIGNER = "{pin}"', catalog)
        self.assertNotIn('9e30f4eab8afce5e4ab444ff9578fec354d6d1414d245253590a9703d5985d55', catalog)

    def test_bundled_fallback_uses_verified_current_release_receipts(self):
        bundled = json.loads((ROOT/"tools/tests/store-027.json").read_text())
        published = json.loads((ROOT/"site/catalog-v6.json").read_text())
        # Candidate fallback uses Keyboard 1.1; the live feed can advance separately.
        old = {a['id']: a for a in bundled['apps']}
        live = {a['id']: a for a in published['apps']}
        self.assertEqual(set(old) - {'phonetophone', 'dailycollection', 'filemanager'}, set(live))
        self.assertNotIn('phonetophone', live)
        for app in old:
            # These advance on the live feed while the shipped fallback stays frozen.
            if app not in ('radio', 'kurippu', 'pulseeq', 'oorarivippu', 'tamilkeyboard', 'tvguard', 'appdisabler', 'secretmessage', 'phonetophone', 'dailycollection', 'filemanager', 'liveguard', 'animalvoice', 'smsguard', 'launcher', 'vasanthi', 'weeklymoney', 'dailyvault', 'voicenotes', 'vocalremover'):
                self.assertEqual(old[app], live[app], app)
        # Animal Sounds 0.26 was published after Store 0.27 shipped: the bundled fallback keeps the
        # 0.22 entry, the live feed names the receipt's exact bytes.
        sounds_receipt = json.loads((ROOT/'docs/animal-sounds-0.26-publication-receipt.json').read_text())
        self.assertEqual(old['animalvoice']['version'], '0.22')
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(old['animalvoice'][key], live['animalvoice'][key])
        for key, field in [('version', 'version'), ('sha256', 'apk_sha256'), ('size', 'bytes'), ('url', 'url')]:
            self.assertEqual(live['animalvoice'][key], sounds_receipt[field])
        phone = old['phonetophone']
        # 0.22 shipped with Phone to Phone 1.3.3 in the bundled fallback, matching the live feed.
        self.assertEqual((phone['packageName'], phone['version'], phone['size'], phone['sha256']),
                         ('com.rpideas.phonetophone', '1.3.3', 78563783, '75f00a88ff8a9a100f3b6a3e5b3b7826ff7cebfc92cdbe3c3fdea255cf839e87'))
        secret_old = old['secretmessage']
        secret_live = live['secretmessage']
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(secret_old[key], secret_live[key])
        self.assertEqual((secret_old['version'], secret_live['version']), ('1.1.3', '1.3.1'))
        self.assertEqual((secret_live['size'], secret_live['sha256']),
                         (40597933, '9b495320492bdc18c7435ee7f03b5226eda4c6e06c1373b3709711008ff02c3d'))
        keyboard_old = json.loads((ROOT/'docs/tamilan-keyboard-0.6-publication-receipt.json').read_text())
        keyboard_new = json.loads((ROOT/'docs/tamilan-keyboard-1.1-publication-receipt.json').read_text())
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(old['tamilkeyboard'][key], live['tamilkeyboard'][key])
        for entry, receipt in ((old['tamilkeyboard'], keyboard_new), (live['tamilkeyboard'], json.loads((ROOT/'docs/tamilan-keyboard-1.23-publication-receipt.json').read_text()))):
            for key, field in [('version','version'), ('sha256','apk_sha256'), ('size','bytes'), ('url','url')]:
                self.assertEqual(entry[key], receipt[field])
        self.assertEqual((keyboard_old['version'], keyboard_new['version']), ('0.6', '1.1'))
        self.assertEqual((old['radio']['version'], old['radio']['sha256']),
                         ('1.31', 'fceac7c50758990eaa33228a3ec375f38fb9a307bca8452566eb84d037a5dc22'))
        self.assertEqual((live['radio']['version'], live['radio']['sha256']),
                         ('1.35', 'f27eb7adb96dc356e63a951e2500a6ddfd8f8c10838bf607b5910f59e578c0f4'))
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(old['radio'][key], live['radio'][key])
        self.assertEqual((old['kurippu']['version'], old['kurippu']['sha256']),
                         ('1.4', 'f2a9665f80ca9fbdd8c42a25c80d4e8d9cc7c1f45276f8f0076b558b7b5d69ec'))
        self.assertEqual((live['kurippu']['version'], live['kurippu']['sha256']),
                         ('1.5', '67f5652bca8291ad3b9530c233afedefb87b76b0af6cb2b5524b4a833658300c'))
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(old['kurippu'][key], live['kurippu'][key])
        self.assertEqual((old['pulseeq']['version'], old['pulseeq']['sha256'], old['pulseeq']['offlineOnly']),
                         ('1.14', '720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b', True))
        self.assertEqual((live['pulseeq']['version'], live['pulseeq']['sha256'], live['pulseeq']['offlineOnly']),
                         ('1.15', '8d7f5317949636fcfee5e5d184036161d1b5f0ee41e5c404de34515ea7af9e70', False))
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(old['pulseeq'][key], live['pulseeq'][key])
        # DailyVault 0.6 / Voice Notes 1.3.5 honest-catalog corrections: the live feed is
        # not-offline-only (daily release check / online HD playback + automatic checks);
        # the shipped fallback keeps its original flag.
        for app_id in ('dailyvault', 'voicenotes', 'vocalremover'):
            self.assertTrue(old[app_id]['offlineOnly'], app_id)
            self.assertFalse(live[app_id]['offlineOnly'], app_id)
            for key in ('id', 'name', 'tamilName', 'packageName'):
                self.assertEqual(old[app_id][key], live[app_id][key])
        historical = json.loads((ROOT/'docs/live-guard-3.05-publication-receipt.json').read_text())
        self.assertEqual((historical['version'], historical['apk_sha256']),
            ('3.05', '304c31b778b4020b136dbb24ba2c96fb6f6172c921ba0da268a69585e4e2c42b'))
        receipt = json.loads((ROOT/'docs/live-guard-3.24-publication-receipt.json').read_text())
        self.assertEqual(live['liveguard']['version'], '3.24')
        self.assertEqual(live['liveguard']['sha256'], receipt['apk_sha256'])
        self.assertEqual(live['liveguard']['size'], receipt['bytes'])
        self.assertEqual(live['liveguard']['url'], receipt['url'])
        oor = json.loads((ROOT/'docs/oor-1.1.27-publication.json').read_text())
        self.assertEqual((old['oorarivippu']['version'], old['oorarivippu']['sha256']),
            ('1.1.26', '96ff45915749f5f1a851ff246ee9ddcd0b83886b3d1017e6ab5f22661d17d22c'))
        self.assertEqual(live['oorarivippu']['version'], '1.1.27')
        for key, field in [('sha256','apk_sha256'),('size','bytes'),('url','url')]:
            self.assertEqual(live['oorarivippu'][key], oor[field])
        ledger = (ROOT/'docs/published-release-digests.md').read_text()
        for app in (old['liveguard'], live['liveguard']): self.assertIn(app['sha256'], ledger)

    def test_previous_store13_publication_receipt_stays_immutable(self):
        receipt = json.loads((ROOT/'docs/tamilan-store-0.13-publication-receipt.json').read_text())
        approved = json.loads((ROOT/'docs/approved-store-0.13-candidate.json').read_text())
        for key, value in approved.items():
            self.assertEqual(receipt[key], value, key)
        self.assertEqual((receipt['release_id'], receipt['asset_id']),
                         (443943792, 742749458))
        self.assertEqual(receipt['publisher_run'], 43387318586)
        self.assertFalse(receipt['rebuilt'])
        self.assertTrue(receipt['prior_public_assets_unchanged'])

    def test_published_store_matches_the_exact_verified_release(self):
        receipt = json.loads((ROOT/'docs/tamilan-store-0.20-publication-receipt.json').read_text())
        old = json.loads((ROOT/'docs/tamilan-store-0.19-publication-receipt.json').read_text())
        text = (ROOT/'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text()
        # 0.22 is published now, so the shared directory must not still advertise 0.20.
        self.assertIn('tagPrefix = "tamilan-store", version = "0.35", publishedVersion = "0.35"', text)
        self.assertNotIn('publishedVersion = "0.20"', text)
        site = (ROOT/'site/index.html').read_text()
        mirrors = (ROOT/'.github/workflows/pages.yml').read_text()
        # The 0.20 receipt stays as publication history; the live page and mirror now carry 0.22.
        self.assertNotIn(receipt['url'], site)
        self.assertNotIn(receipt['apk_sha256'], mirrors)
        self.assertEqual((receipt['release_id'], receipt['asset_id']), (462950127, 811275752))
        self.assertFalse(receipt['rebuilt'])
        self.assertFalse(receipt['physical_device_hash_matched'])
        self.assertEqual((old['release_id'],old['asset_id']), (462237177,807858382))
        self.assertEqual(old['apk_sha256'], '90f6d1a914e5e8180da4f8b4aad93cc65d6db5d0b3ccd35d68cccca046336100')
        dates = json.loads((ROOT/'site/release-dates.json').read_text())
        self.assertEqual(dates['releases']['tamilan-store-v0.35'], '2026-12-30T09:33:38Z')
        self.assertIn('("tamilan-store-v0.35", "Tamilan-Store-v0.35.apk", 1385267, "'
                      '04e61e615360d6fcd46165d49038318d2b76a2820599235c51814999a4322b2c")', mirrors)

    def test_previous_store18_receipt_is_preserved(self):
        receipt = json.loads((ROOT/'docs/tamilan-store-0.18-publication-receipt.json').read_text())
        self.assertEqual((receipt['release_id'],receipt['asset_id']), (459585199,796485890))
        self.assertEqual(receipt['apk_sha256'], 'e7e84269975c2aa0aa3e5e05d01c424c4dc6d515e40deb910231f7ecf06468b4')

    def test_previous_store16_publication_receipt_stays_immutable(self):
        receipt = json.loads((ROOT/'docs/tamilan-store-0.16-publication-receipt.json').read_text())
        approved = json.loads((ROOT/'docs/approved-tamilan-store-0.16.json').read_text())
        entry = approved['publications'][0]
        for key, value in entry.items():
            self.assertEqual(receipt[key], value, key)
        self.assertEqual((receipt['release_id'],receipt['asset_id']), (455683044,783666839))
        self.assertEqual(receipt['publisher_run'],45216512529)
        self.assertFalse(receipt['rebuilt'])
        self.assertTrue(receipt['same_uid'])
        self.assertTrue(receipt['private_file_preserved'])
        self.assertTrue(receipt['prior_public_assets_unchanged'])

    def test_previous_store15_publication_receipt_stays_immutable(self):
        receipt = json.loads((ROOT/'docs/tamilan-store-0.15-publication-receipt.json').read_text())
        approved = json.loads((ROOT/'docs/approved-tamilan-store-0.15.json').read_text())
        entry = approved['publications'][0]
        for key, value in entry.items():
            self.assertEqual(receipt[key], value, key)
        self.assertEqual((receipt['release_id'],receipt['asset_id']), (455341045,782704805))
        self.assertEqual(receipt['publisher_run'],45167094585)
        self.assertFalse(receipt['rebuilt'])
        self.assertTrue(receipt['same_uid'])
        self.assertTrue(receipt['private_file_preserved'])

    def test_previous_store14_publication_receipt_stays_immutable(self):
        receipt = json.loads((ROOT/'docs/tamilan-store-0.14-publication-receipt.json').read_text())
        approved = json.loads((ROOT/'docs/approved-weekly-store-20261116.json').read_text())
        entry = next(p for p in approved['publications'] if p['app'] == 'tamilanstore')
        for key, value in entry.items():
            self.assertEqual(receipt[key], value, key)
        self.assertEqual((receipt['release_id'], receipt['asset_id']), (446868013, 754355208))
        self.assertEqual(receipt['publisher_run'], 43846064166)
        self.assertFalse(receipt['rebuilt'])
        self.assertTrue(receipt['same_uid'])
        self.assertTrue(receipt['private_file_preserved'])

    def test_installer_handoff_keeps_uri_read_only_and_failures_typed(self):
        source = ROOT/'tamilanstore/src/main/java/com/universalrp/tamilanstore'
        ui = (source/'MainActivity.kt').read_text()
        handoff = (source/'InstallerHandoff.kt').read_text()
        self.assertIn('model.verifiedFile(app)', ui)
        self.assertIn('InstallerHandoff.intent', ui)
        self.assertIn('FLAG_GRANT_READ_URI_PERMISSION', handoff)
        self.assertIn('ClipData.newRawUri', handoff)
        self.assertNotIn('FLAG_GRANT_WRITE_URI_PERMISSION', handoff)
        failures = (source/'TransferFailure.kt').read_text()
        for stage in ('HASH', 'SIZE', 'SIGNER', 'INSTALLED_SIGNER', 'DOWNGRADE'):
            self.assertIn(stage, failures)
        self.assertIn('Do not uninstall or clear app data', failures)
