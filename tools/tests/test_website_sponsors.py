"""Website sponsorship links and privacy-conscious embed contracts."""
from html.parser import HTMLParser
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
PROFILE = 'https://github.com/sponsors/universalrp2003'

class Tags(HTMLParser):
    def __init__(self):
        super().__init__()
        self.tags = []
    def handle_starttag(self, tag, attrs):
        self.tags.append((tag, dict(attrs)))

class SponsorLinksTest(unittest.TestCase):
    def test_home_links_and_embeds_are_correct_and_opt_in(self):
        source = (ROOT/'site/index.html').read_text()
        page = Tags(); page.feed(source)
        self.assertTrue(any(t == 'a' and a.get('href') == PROFILE for t, a in page.tags))
        self.assertTrue(any(t == 'a' and a.get('href') == '#support' for t, a in page.tags))
        frames = [a for t, a in page.tags if t == 'iframe' and a.get('data-sponsor-src')]
        self.assertEqual({a['data-sponsor-src'] for a in frames}, {PROFILE+'/button', PROFILE+'/card'})
        for frame in frames:
            self.assertNotIn('src', frame)  # No third-party request until opened.
            self.assertTrue(frame.get('title'))
        self.assertIn("sponsorEmbeds.addEventListener('toggle'", source)
        self.assertIn('if (!sponsorEmbeds.open) return;', source)
        self.assertIn('GitHub receives the request', source)
        self.assertIn('max-width:100%', next(a['style'] for a in frames if a['data-sponsor-src'].endswith('/card')))
        self.assertIn('<noscript>', source)

    def test_guides_have_direct_sponsor_link(self):
        guides = sorted((ROOT/'site').glob('*-guide.html'))
        self.assertEqual(len(guides), 6)
        for guide in guides:
            page = Tags(); page.feed(guide.read_text())
            self.assertTrue(any(t == 'a' and a.get('href') == PROFILE for t, a in page.tags), guide.name)

    def test_repository_funding_configuration(self):
        self.assertEqual((ROOT/'.github/FUNDING.yml').read_text().strip(), 'github: universalrp2003')

if __name__ == '__main__':
    unittest.main()
