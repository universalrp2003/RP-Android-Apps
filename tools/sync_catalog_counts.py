"""Render the static site totals from the current Store feed (Store excludes itself)."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def render(html, count):
    for pattern, value in [
        (r'(?<=The )\d+(?= apps in the catalogue below)', count + 1),
        (r'\d+(?= non-Store apps \+ 1 optional: Tamilan Store)', count),
        (r'\d+(?= regular apps| regular, non-Store Android apps| public non-Store apps| வழக்கமான செயலிகள்| regular Android applications)', count),
        (r'(?<=data-filter-count="all">)\d+', count + 1),
    ]:
        html = re.sub(pattern, str(value), html)
    return html


if __name__ == '__main__':
    path = ROOT / 'site/index.html'
    apps = json.loads((ROOT / 'site/catalog-v13.json').read_text())['apps']
    path.write_text(render(path.read_text(), len(apps)))
    from render_readme import render_readme
    (ROOT / "README.md").write_text(render_readme())
