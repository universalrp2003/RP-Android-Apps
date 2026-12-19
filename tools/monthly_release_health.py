"""Read-only release metadata check; no builds, APK transfers or credential writes."""
import json
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]


def main():
    dates = json.loads((ROOT / 'site/release-dates.json').read_text())['releases']
    feed = max((ROOT / 'site').glob('catalog-v*.json'), key=lambda p: int(p.stem.split('-v')[1]))
    apps = json.loads(feed.read_text())['apps']
    store_tag, = [tag for tag in dates if tag.startswith('tamilan-store-v')]
    receipt = json.loads((ROOT / ('docs/' + store_tag.replace('-v', '-') + '-publication-receipt.json')).read_text())
    apps.append(dict(url=receipt['url'], size=receipt['bytes'], sha256=receipt['apk_sha256']))
    tags = [app['url'].split('/')[-2] for app in apps]
    if len(set(tags)) != len(apps) or set(tags) != set(dates):
        raise ValueError('Release dates and catalog disagree')
    report = ['## Public APK metadata', '', '| Release | Bytes | URL, size, digest and date |', '|---|---:|---|']
    failed = []
    for tag, app in zip(tags, apps):
        if not re.fullmatch(r'[a-z0-9.-]+', tag):
            raise ValueError('Invalid release tag')
        try:
            release = json.loads(subprocess.check_output(['gh', 'api', 'repos/{owner}/{repo}/releases/tags/' + tag], cwd=ROOT, timeout=30))
            ok = (not release['draft'] and not release['prerelease'] and release['published_at'] == dates[tag]
                  and any(a['browser_download_url'] == app['url'] and a['size'] == app['size']
                          and a['digest'] == 'sha256:' + app['sha256'] for a in release['assets']))
        except (subprocess.SubprocessError, KeyError, ValueError):
            ok = False
        if not ok:
            failed.append(tag)
        report.append(f"| {tag} | {app['size']:,} | {'OK' if ok else 'CHECK'} |")
    text = '\n'.join(report)
    print(text)
    if os.getenv('GITHUB_STEP_SUMMARY'):
        with open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8') as out:
            print(text, file=out)
    if failed:
        raise SystemExit('Review: ' + ', '.join(failed))


if __name__ == '__main__':
    main()
