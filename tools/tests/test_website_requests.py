from pathlib import Path
import json
import re
import sys
import tempfile
import unittest
from html.parser import HTMLParser
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
import verify_apps_localization as localization  # noqa: E402

class PageParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.elements = []
    def handle_starttag(self, tag, attrs):
        self.elements.append((tag, dict(attrs)))

class WebsiteRequestsTest(unittest.TestCase):
    def setUp(self):
        self.source = (ROOT / 'site/index.html').read_text()
        self.parser = PageParser()
        self.parser.feed(self.source)

    def test_request_form_routes_to_public_github_issue_draft(self):
        form = next(a for tag, a in self.parser.elements if tag == 'form' and a.get('id') == 'app-request-form')
        self.assertEqual(form['action'], 'https://github.com/universalrp2003/RP-Android-Apps/issues/new')
        self.assertEqual(form['method'], 'get')
        fields = {a.get('name'): a for tag, a in self.parser.elements if tag in ('input', 'textarea')}
        for name in ('title', 'body'):
            self.assertIn('required', fields[name])
            self.assertIn('maxlength', fields[name])
        self.assertIn('Sign in to GitHub', self.source)
        self.assertIn('Requests and replies are public', self.source)
        self.assertIn('does not save or send the form itself', self.source)

    def test_social_metadata_covers_all_apps_and_favicon_exists(self):
        tags = {a.get('name', a.get('property')): a for tag, a in self.parser.elements if tag == 'meta'}
        description = tags['twitter:description']['content']
        keywords = tags['keywords']['content']
        for key in ('description', 'og:description', 'twitter:description'):
            with self.subTest(metadata=key):
                content = tags[key]['content']
                self.assertIn('Phone to Phone 1.3.7', content)
                self.assertNotIn('Phone to Phone 1.0.0', content)
        for app_name in ('DailyVault', 'Tamilan Store'):
            self.assertIn(app_name, description)
            self.assertIn(app_name, keywords)
        for tamil_name in ('கைபேசி காவலன்', 'தமிழன் வானொலி', 'இசை மட்டும் வேண்டும்'):
            self.assertIn(tamil_name, description)
        favicon = next(a for tag, a in self.parser.elements if tag == 'link' and a.get('rel') == 'icon')
        self.assertTrue((ROOT / 'site' / favicon['href']).is_file())

    def test_evidence_is_collapsed_after_app_cards(self):
        details = next(a for tag, a in self.parser.elements if tag == 'details' and a.get('class') == 'trust release-status')
        self.assertNotIn('open', details)
        self.assertGreater(self.source.index('class="trust release-status"'), self.source.index('id="request-app"'))
        self.assertGreater(self.source.index('id="request-app"'), self.source.index('<!-- Voice Notes -->'))

    def test_secret_message_uses_its_immutable_github_apk_without_a_pages_mirror(self):
        source = self.source
        release_apk = 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.3.1/Secret-Message-v1.3.1.apk'
        self.assertIn(f'"downloadUrl": "{release_apk}"', source)
        self.assertIn(f'data-apk="{release_apk}"', source)
        self.assertNotIn('apks/Secret-Message-v1.3.1.apk', source)
        self.assertNotIn('apks/Secret-Message-v1.3.1.zip', source)

    def test_suite_counts_hashes_and_sizes_match_across_header_table_and_cards(self):
        import re
        sister_source = (ROOT / 'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text()
        expected_total = len(json.loads((ROOT / 'site/catalog-v13.json').read_text())['apps']) + 1
        expected_optional = 1
        expected_non_store = expected_total - expected_optional
        self.assertEqual(expected_total, 26)
        self.assertEqual(expected_non_store, 25)

        self.assertIn(f'The 26 apps in the catalogue below ({expected_non_store} non-Store apps + {expected_optional} optional: Tamilan Store)', self.source)
        self.assertNotIn('13 non-Store + optional Tamilan Store', self.source)
        self.assertNotIn('13 non-Store apps + optional Tamilan Store', self.source)

        en_counts = [int(n) for n in re.findall(r'\ball (\d+) RP Ideas apps\b', self.source)]
        ta_counts = [int(n) for n in re.findall(r'அனைத்து (\d+) RP Ideas செயலிகள்', self.source)]
        hyphen_counts = [int(n) for n in re.findall(r'\b(\d+)-app\b', self.source)]
        self.assertEqual(en_counts, [17, 17])
        self.assertEqual(ta_counts, [17, 17])
        self.assertTrue(all(n in (17, expected_total) for n in hyphen_counts), hyphen_counts)
        self.assertNotIn('blob/arena/', self.source)
        self.assertNotIn('Android8.0+', self.source)

    def test_json_ld_table_and_cards_cover_the_same_fifteen_releases(self):
        data = json.loads(re.search(
            r'<script type="application/ld\+json">(.*?)</script>', self.source, re.S
        ).group(1))
        items = data['mainEntity']['itemListElement']
        self.assertEqual([item['position'] for item in items], list(range(1, len(items) + 1)))
        ld_assets = {item['item']['downloadUrl'].rsplit('/', 1)[-1] for item in items}
        ld_tags = {item['item']['url'].rsplit('/', 1)[-1] for item in items}
        table = re.findall(
            r'<td class="ldl"><a class="btn btn-primary" data-apk="(?:apks/|https://github\.com/universalrp2003/RP-Android-Apps/releases/download/[a-z0-9.-]+/)([A-Za-z0-9._-]+\.apk)"'
            r'[^>]*href="https://github\.com/universalrp2003/RP-Android-Apps/releases/download/([a-z0-9.-]+)/\1"',
            self.source,
        )
        cards = re.findall(
            r'<article class="card"[^>]*>.*?data-apk="(?:apks/|https://github\.com/universalrp2003/RP-Android-Apps/releases/download/[a-z0-9.-]+/)([A-Za-z0-9._-]+\.apk)"'
            r'[^>]*href="https://github\.com/universalrp2003/RP-Android-Apps/releases/download/([a-z0-9.-]+)/\1"',
            self.source, re.S,
        )
        self.assertEqual(len(items), 26)
        self.assertEqual(len(table), 26)
        self.assertEqual(len(cards), 26)
        self.assertEqual({asset for asset, _ in table}, ld_assets)
        self.assertEqual({asset for asset, _ in cards}, ld_assets)
        self.assertEqual({tag for _, tag in table}, ld_tags)
        self.assertEqual({tag for _, tag in cards}, ld_tags)
        self.assertIn('Tamilan-Store-v0.35.apk', ld_assets)
        self.assertIn('DailyVault-v0.6.apk', ld_assets)
        self.assertIn('Kurippu-v1.5.apk', ld_assets)
        self.assertIn('kurippu-v1.5', ld_tags)
        optional_tags = {'tamilan-store-v0.35'}
        self.assertTrue(optional_tags.issubset(ld_tags))
        self.assertEqual(len(optional_tags), 1)
        self.assertEqual(len(ld_tags - optional_tags), 25)
        self.assertEqual(localization.verify_site_versions_match_downloads(), (78, 26))

    def assert_site_rejected(self, source):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / 'site').mkdir()
            (root / 'site/index.html').write_text(source)
            (root / 'site/catalog-v13.json').write_text((ROOT / 'site/catalog-v13.json').read_text())
            sister = root / 'shared/src/main/java/com/universalrp/updates/SisterApps.kt'
            sister.parent.mkdir(parents=True)
            sister.write_text((ROOT / 'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text())
            with mock.patch.object(localization, 'ROOT', root):
                with self.assertRaises(ValueError):
                    localization.verify_site_versions_match_downloads()

    def test_owner_promise_ticker_is_prominent_bilingual_and_pausable(self):
        tickers = [a for tag, a in self.parser.elements if tag == 'section' and 'data-trust-ticker' in a]
        self.assertEqual(len(tickers), 1)
        first = self.source.index('<section class="trust-ticker" data-trust-ticker')
        heading = self.source.index('<h1>')
        self.assertLess(first, heading)
        self.assertNotIn('Open-Source Android Suite · 14 apps', self.source)
        self.assertNotIn('<section class="migration-notice"', self.source)
        self.assertNotIn('class="trust-ticker trust-ticker--hero"', self.source)

        english = (
            '100% open source — every line is public on GitHub for anyone to audit.',
            'No ads · no tracking · no analytics · no accounts — ever.',
        )
        for text in english:
            self.assertGreaterEqual(self.source.count(text), 2)
        self.assertGreaterEqual(self.source.count('lang="ta"'), 4)
        self.assertIn('100% திறந்த மூலம்', self.source)
        self.assertIn('விளம்பரம் இல்லை · கண்காணிப்பு இல்லை · பயன்பாட்டுப் பகுப்பாய்வு இல்லை · பயனர் கணக்கு தேவையில்லை', self.source)

        pause_buttons = [a for tag, a in self.parser.elements if tag == 'button' and 'data-trust-pause' in a]
        self.assertEqual(len(pause_buttons), 1)
        for attrs in pause_buttons:
            self.assertEqual(attrs.get('type'), 'button')
            self.assertEqual(attrs.get('aria-pressed'), 'false')
        self.assertIn('prefers-reduced-motion: reduce', self.source)
        self.assertIn('.trust-ticker.is-paused .trust-ticker__track', self.source)
        self.assertIn("ticker.classList.toggle('is-paused')", self.source)
        self.assertIn('.trust-promise--source { color: #ffd166; }', self.source)
        self.assertIn('.trust-promise--privacy { color: #86efac; }', self.source)
        self.assertIn('.trust-promise--ta { color: #f5d0fe;', self.source)
        self.assertNotIn('<marquee', self.source)

    def test_parity_gate_rejects_missing_apps_duplicates_and_stale_metadata(self):
        missing_json_ld = self.source.replace('"position": 16,', '"position": 13,')
        self.assert_site_rejected(missing_json_ld)
        duplicate_card = self.source.replace('data-name="DailyVault-v0.6.apk"',
                                             'data-name="Tamilan-Store-v0.35.apk"', 1)
        self.assert_site_rejected(duplicate_card)
        stale_sha = self.source.replace(
            'SHA-256: a264b39d39f59227a41906fdde692051c97b147bc1f3cda7da335f8bbb96e0d3',
            'SHA-256: ' + '0' * 64,
        )
        self.assertNotEqual(stale_sha, self.source)
        self.assert_site_rejected(stale_sha)
        # Derive the newest card's size label from the site itself: pinning a literal here meant
        # every release that reordered the top card silently turned this gate into a no-op.
        first_mini = re.search(r'<div class="mini">\d+\.\d MB', self.source)
        self.assertIsNotNone(first_mini)
        stale_size = (self.source[:first_mini.start()] + '<div class="mini">0.1 MB'
                      + self.source[first_mini.end():])
        self.assertNotEqual(stale_size, self.source)
        self.assert_site_rejected(stale_size)
        missing_card_size = self.source.replace('<div class="mini">1.3 MB · <strong>SHA-256 verified ✓</strong></div>', '', 1)
        self.assertNotEqual(missing_card_size, self.source)
        self.assert_site_rejected(missing_card_size)
        stale_tamil_count = self.source.replace('அனைத்து 17 RP Ideas செயலிகள்',
                                                'அனைத்து 7 RP Ideas செயலிகள்', 1)
        self.assert_site_rejected(stale_tamil_count)
        stale_intro = self.source.replace(
            '(25 non-Store apps + 1 optional: Tamilan Store)',
            '(13 non-Store apps + 2 optional: Tamilan Store and DailyVault)',
        )
        self.assertNotEqual(stale_intro, self.source)
        self.assert_site_rejected(stale_intro)
        missing_optional_name = self.source.replace(
            '1 optional: Tamilan Store',
            '1 optional: DailyVault',
        )
        self.assert_site_rejected(missing_optional_name)
        temporary_link = self.source.replace(
            'blob/main/docs/2026-10-27-pulseeq-device-review.md',
            'blob/arena/example/docs/2026-10-27-pulseeq-device-review.md',
        )
        self.assert_site_rejected(temporary_link)


if __name__ == '__main__':
    unittest.main()


class RealApplicationImageCoverageTest(unittest.TestCase):
    def test_all_fifteen_app_cards_have_real_local_images(self):
        site=(ROOT/'site/index.html').read_text()
        cards=re.findall(r'<article class="card"[^>]*>(.*?)</article>',site,re.S)
        app_cards=[c for c in cards if re.search(r'<h2[^>]+id="app-',c)]
        self.assertEqual(len(app_cards),26)
        for card in app_cards:
            sources=re.findall(r'<img[^>]+src="(images/[^"]+)"',card)
            self.assertTrue(sources)
            self.assertNotIn('Concept illustration',card)
            for src in sources:
                self.assertTrue((ROOT/'site'/src).is_file(),src)

class ApkButtonVersionTest(unittest.TestCase):
    def test_all_table_and_card_apk_buttons_show_their_exact_link_version(self):
        source=(ROOT/'site/index.html').read_text()
        buttons=re.findall(r'(<a\b[^>]*data-apk="[^"]+"[^>]*>)([^<]*)</a>',source)
        self.assertEqual(len(buttons),52)
        for opening,label in buttons:
            version=re.search(r'-v([0-9.]+)\.apk',opening).group(1)
            self.assertEqual(label,f'APK · v{version}')
        self.assertIn('a[data-apk] { white-space: nowrap; flex-shrink: 0; }',source)
        self.assertIn('href="site-controls.css?v=20261202-sponsors"',source)

    def test_store_owner_block_is_not_misrepresented_as_google_clearance(self):
        source=(ROOT/'site/index.html').read_text()
        card=source.split('<h2 id="app-tamilan-store"',1)[1].split('</article>',1)[0]
        self.assertIn('Harmful app blocked',card)
        self.assertIn('does not establish that Google cleared',card)
        self.assertIn('do not bypass',card)
        self.assertIn('docs/tamilan-store-play-protect.md',card)
