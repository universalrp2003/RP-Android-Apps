"""The source archive must be easy to find and clearly distinct from APK downloads."""
from html.parser import HTMLParser
from pathlib import Path
import unittest


class HeaderLinks(HTMLParser):
    def __init__(self):
        super().__init__()
        self.in_header = False
        self.current = None
        self.links = []

    def handle_starttag(self, tag, attrs):
        if tag == 'header':
            self.in_header = True
        elif self.in_header and tag == 'a':
            self.current = [dict(attrs).get('href'), '']

    def handle_data(self, data):
        if self.current is not None:
            self.current[1] += data

    def handle_endtag(self, tag):
        if tag == 'a' and self.current is not None:
            self.links.append(self.current)
            self.current = None
        elif tag == 'header':
            self.in_header = False


class SourceDownloadTest(unittest.TestCase):
    def test_visible_header_source_archive_and_repository(self):
        html = (Path(__file__).resolve().parents[2] / 'site/index.html').read_text(encoding='utf-8')
        parser = HeaderLinks()
        parser.feed(html)
        links = dict(parser.links)
        self.assertIn('Source Code', links['https://github.com/universalrp2003/RP-Android-Apps'])
        self.assertIn('Download Source Code ZIP', links['https://github.com/universalrp2003/RP-Android-Apps/archive/refs/heads/main.zip'])
        self.assertIn('not an installable APK', html)
        self.assertIn('may differ from a released version', html)


if __name__ == '__main__':
    unittest.main()
