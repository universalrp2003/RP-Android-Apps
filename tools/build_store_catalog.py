#!/usr/bin/env python3
"""Generate Store's live feed from canonical public GitHub releases, not CI artifacts."""
import argparse
import json
import os
import re
import urllib.request
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
REPO = 'universalrp2003/RP-Android-Apps'
LEGACY_EXCLUDED = frozenset({'dailyvault', 'tvguard', 'appdisabler'})

def generate(snapshot, releases):
    apps = []
    updated = snapshot.get("updated", "")
    for app in snapshot['apps']:
        if app["id"] == "dailycollection" and app["packageName"] != "com.universalrp.dailycollection.preview.notebook":
            raise ValueError("Daily Collection must retain its separate notebook package")
        if app['id'] == 'filemanager' and app['packageName'] != 'com.universalrp.smartfiles':
            raise ValueError('Smart File Manager must keep its package')
        if app['id'] == 'weeklymoney' and app['packageName'] != 'com.universalrp.weeklymoney.preview.notebook':
            raise ValueError('Weekly Money must retain its permanent notebook update package')
        tag = app['releaseUrl'].rsplit('/', 1)[1]
        slug = tag.rsplit('-v', 1)[0]
        prefix = app['url'].rsplit('/', 1)[1].rsplit('-v', 1)[0]
        matches = []
        for release in releases:
            if release.get('draft') or release.get('prerelease'):
                continue
            m = re.fullmatch(re.escape(slug) + r'-v([0-9]+(?:\.[0-9]+){1,3})', release['tag_name'])
            if not m:
                continue
            version = m[1]
            for asset in release.get('assets', []):
                digest = asset.get('digest', '') or ''
                expected = f'https://github.com/{REPO}/releases/download/{release["tag_name"]}/{prefix}-v{version}.apk'
                if asset.get('name') == f'{prefix}-v{version}.apk' and asset.get('browser_download_url') == expected and re.fullmatch(r'sha256:[a-f0-9]{64}', digest) and 0 < asset['size'] <= (270_000_000 if app['id'] == 'speechengine' else 200_000_000):
                    parts = tuple(map(int, version.split('.')))
                    matches.append((parts + (0,) * (4-len(parts)), version, release, asset))
        if not matches:
            raise ValueError(f'No verified public APK metadata for {app["id"]}')
        _, version, release, asset = max(matches, key=lambda x: x[0])
        if release.get("published_at"):
            updated = max(updated, release["published_at"][:10])
        old = tuple(map(int, app['version'].split('.')))
        old = old + (0,) * (4-len(old))
        if tuple(map(int, version.split('.'))) + (0,) * (4-len(version.split('.'))) < old:
            raise ValueError('Refusing catalog rollback')
        entry = dict(app, version=version, url=asset['browser_download_url'], size=asset['size'], sha256=asset['digest'][7:], releaseUrl=f'https://github.com/{REPO}/releases/tag/{release["tag_name"]}')
        # Honest-catalog corrections (owner, 2026-12-29): the frozen bundled snapshot predates
        # these apps' network use, so live feeds must not inherit its offlineOnly flag —
        # Smart File Manager transfers over local Wi-Fi, System App Disabler makes a daily
        # read-only HTTPS update check, PulseEQ checks release metadata daily over
        # INTERNET, Secret Message / Phone to Phone reach each other
        # over the network (relay or direct Wi-Fi) with a daily update check, TV Guard
        # hosts a local web transfer server on the home network, and RP Voice Engine
        # declares INTERNET and downloads voice data (missing override found by the
        # TV Guard 1.5.13 sweep regeneration, 2026-12-29). DailyVault makes a daily
        # foreground release-metadata check over INTERNET (0.6 honest-catalog correction).
        # Voice Notes sends the selected note to the online HD neural voice service and
        # checks for updates automatically (1.3.5 honest-catalog correction). Vocal Remover
        # downloads its AI model over INTERNET, and Smart Gallery / RP Astrology declare
        # INTERNET in their manifests (offlineOnly-truth guardrail correction).
        # Committed site/catalog-v*.json carry the same values; without this override the Pages
        # regeneration silently reverts them to true.
        if app['id'] in ('filemanager', 'appdisabler', 'secretmessage', 'phonetophone', 'tvguard', 'voiceengine', 'pulseeq', 'oorarivippu', 'dailyvault', 'voicenotes', 'vocalremover', 'smartgallery', 'rpastrology'):
            entry['offlineOnly'] = False
        apps.append(entry)
    return dict(snapshot, apps=apps, updated=updated)

def write_catalogs(result, directory):
    directory = Path(directory)
    # Site Ledger joins the current v13 feed and the explicitly published legacy catalog.json
    # endpoint. It is not added to the frozen v2-v12 identity sets used by older Store APKs.
    # Keep it out of the peeling pipeline and reattach it only to those two current outputs.
    site_ledger = [a for a in result['apps'] if a['id'] == 'sitekanakku']
    if len(site_ledger) > 1 or (site_ledger and site_ledger[0]['packageName'] != 'com.universalrp.sitekanakku'):
        raise ValueError('Unexpected Site Ledger catalog identity')
    result = dict(result, apps=[a for a in result['apps'] if a['id'] != 'sitekanakku'])
    speech = [a for a in result['apps'] if a['id'] == 'speechengine']
    if speech:
        astro = [a for a in result['apps'] if a['id'] == 'rpastrology']
        current = dict(result, apps=result['apps'] + site_ledger)
        if len(speech) != 1 or speech[0]['packageName'] != 'com.universalrp.speechengine' or len(current['apps']) != 24 + len(astro) + len(site_ledger):
            raise ValueError('Unexpected speech engine catalog identity')
        directory.joinpath('catalog-v13.json').write_text(json.dumps(current, ensure_ascii=False, indent=2)+'\n')
        result = dict(result, apps=[a for a in result['apps'] if a['id'] != 'speechengine'])
        # RP Astrology joined with the v13 feed (0.8.6); older Store endpoints
        # do not know it (same peel pattern as Smart File Manager at v8), so
        # every older generated feed keeps its frozen identity set.
        if astro:
            if len(astro) != 1 or astro[0]['packageName'] != 'com.universalrp.rpastrology':
                raise ValueError('Unexpected RP Astrology catalog identity')
            result = dict(result, apps=[a for a in result['apps'] if a['id'] != 'rpastrology'])
    voiceengine = [a for a in result['apps'] if a['id'] == 'voiceengine']
    if voiceengine:
        if len(voiceengine) != 1 or voiceengine[0]['packageName'] != 'com.universalrp.voiceengine' or len(result['apps']) != 23:
            raise ValueError('Invalid Store 0.30 catalog')
        directory.joinpath('catalog-v12.json').write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n')
        result = dict(result, apps=[a for a in result['apps'] if a['id'] != 'voiceengine'])
    announcer = [a for a in result['apps'] if a['id'] == 'announcer']
    if announcer:
        if len(announcer) != 1 or announcer[0]['packageName'] != 'com.universalrp.announcer' or len(result['apps']) != 22:
            raise ValueError('Invalid Store 0.29 catalog')
        directory.joinpath('catalog-v11.json').write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n')
        result = dict(result, apps=[a for a in result['apps'] if a['id'] != 'announcer'])
    gallery = [a for a in result["apps"] if a["id"] == "smartgallery"]
    if gallery:
        if len(gallery) != 1 or gallery[0]["packageName"] != "com.universalrp.smartgallery" or len(result["apps"]) != 21:
            raise ValueError("Invalid Gallery catalog identity")
        directory.joinpath("catalog-v10.json").write_text(json.dumps(result, ensure_ascii=False, indent=2)+"\n")
        result = dict(result, apps=[a for a in result["apps"] if a["id"] != "smartgallery"])
    # Only Store 0.27+ knows Smart File Manager. Store 0.26 refuses a feed that names an app it
    # does not know, so its endpoint (v8) keeps exactly the 19 identities it shipped with.
    v8 = dict(result, apps=[a for a in result['apps'] if a['id'] != 'filemanager'])
    if len(result['apps']) != 20 or len(v8['apps']) != 19:
        raise ValueError('Store 0.27 requires exactly one Smart File Manager alongside the 19 v8 apps')
    directory.joinpath('catalog-v9.json').write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n')
    result = v8
    # Only Store 0.26+ knows the separate daily notebook package.
    v7 = dict(result, apps=[a for a in result['apps'] if a['id'] != 'dailycollection'])
    if len(result['apps']) != 19 or len(v7['apps']) != 18:
        raise ValueError('Store 0.26 requires exactly one Daily Collection alongside the 18 v7 apps')
    directory.joinpath('catalog-v8.json').write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n')
    result = v7
    # Store0.21 reads v7 (18 apps after the 2026-12-10 archive delist). Store0.20 stays on the v6 identity set (17 apps);
    # older clients continue receiving the exact identity sets they know how to validate.
    phone = [a for a in result['apps'] if a['id'] == 'phonetophone']
    if len(phone) != 1: raise ValueError('Store0.21 requires exactly one Phone to Phone entry')
    directory.joinpath('catalog-v7.json').write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n')
    v6 = dict(result, apps=[a for a in result['apps'] if a['id'] != 'phonetophone'])
    if len(v6['apps']) != 17: raise ValueError('Store0.20 endpoint must retain its 17 identities')
    directory.joinpath('catalog-v6.json').write_text(json.dumps(v6, ensure_ascii=False, indent=2)+'\n')
    v5 = dict(v6, apps=[a for a in v6['apps'] if a['id'] != 'tamilkeyboard'])
    if len(v5['apps']) != 16: raise ValueError('Store0.18 endpoint must retain its 16 identities')
    directory.joinpath('catalog-v5.json').write_text(json.dumps(v5, ensure_ascii=False, indent=2)+'\n')
    v4 = dict(v5, apps=[a for a in v5['apps'] if a['id'] != 'kurippu'])
    if len(v4['apps']) != 15: raise ValueError('Store0.17 endpoint must retain its 15 identities')
    directory.joinpath('catalog-v4.json').write_text(json.dumps(v4, ensure_ascii=False, indent=2)+'\n')
    v3 = dict(v4, apps=[a for a in v4['apps'] if a['id'] != 'animalvoice'])
    if len(v3['apps']) != 14: raise ValueError('Store0.14 endpoint must retain its 14 identities')
    directory.joinpath('catalog-v3.json').write_text(json.dumps(v3, ensure_ascii=False, indent=2)+'\n')
    v2 = dict(v4, apps=[a for a in v4['apps'] if a['id'] not in ('weeklymoney', 'animalvoice')])
    if len(v2['apps']) != 13: raise ValueError('Store0.13 endpoint must retain its 13 identities')
    directory.joinpath('catalog-v2.json').write_text(json.dumps(v2, ensure_ascii=False, indent=2)+'\n')
    legacy = dict(v4, apps=[a for a in v4['apps'] if a['id'] not in LEGACY_EXCLUDED | {'weeklymoney', 'animalvoice'}])
    # The public catalog.json endpoint is intentionally also the promotion target for Site Ledger.
    # Older snapshots without that entry retain the original ten-entry compatibility contract.
    legacy = dict(legacy, apps=legacy['apps'] + site_ledger)
    if len(legacy['apps']) != 10 + len(site_ledger):
        raise ValueError('Legacy Store endpoint must retain its approved suite entries plus Site Ledger when present')
    directory.joinpath('catalog.json').write_text(json.dumps(legacy, ensure_ascii=False, indent=2)+'\n')

def main():
    headers = {'Accept': 'application/vnd.github+json', 'User-Agent': 'RP-Store-Catalog'}
    if os.environ.get('GH_TOKEN'):
        headers['Authorization'] = 'Bearer ' + os.environ['GH_TOKEN']
    releases = []
    for page in range(1, 21):
        req = urllib.request.Request(f'https://api.github.com/repos/{REPO}/releases?per_page=100&page={page}', headers=headers)
        with urllib.request.urlopen(req, timeout=30) as response:
            batch = json.load(response)
        releases.extend(batch)
        if len(batch) < 100:
            break
    else:
        raise ValueError('Release feed exceeded pagination limit')
    # The snapshot supplies which apps are listed, their package ids and their release-tag
    # prefixes; every version, URL, size and hash below is re-derived from the canonical public
    # release feed. Defaulting to the bundled asset means a stale bundled catalog silently
    # produces a *rolled-back* `updated` date and stale versions, which is exactly how
    # tamilanstore/assets/catalog.json drifted (radio 1.31 vs 1.33, secretmessage 1.1.3 vs
    # 1.2.0, tamilkeyboard 1.1 vs 1.5, tvguard 1.5.3 vs 1.5.6) while every consumer kept
    # reading the live feed. Pass --snapshot site/catalog-v9.json to start from the live one.
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--snapshot', default='tamilanstore/src/main/assets/catalog.json',
                        help='catalog JSON whose app list and identities are authoritative')
    parser.add_argument('--out', default='site', help='directory to write the versioned catalogs')
    parser.add_argument('--also-write-bundled', action='store_true',
                        help='also write tamilanstore/src/main/assets/catalog.json (the shipped '
                             'offline fallback). DANGEROUS: see the freeze note below')
    args = parser.parse_args()

    snapshot = json.loads((ROOT / args.snapshot).read_text())
    result = generate(snapshot, releases)
    write_catalogs(result, ROOT / args.out)
    if args.also_write_bundled:
        # The bundled asset is a deliberately FROZEN fallback, not a stale copy to be refreshed.
        # Store 0.18/0.20 pin it to Keyboard 1.1, Radio 1.31 and Secret Message 1.1.3, and
        # tools/tests/test_store_live_catalog.py + test_store_certificate_regression.py assert
        # that those ids stay behind the live feed. Overwriting it with the live result changes
        # the offline fallback of an already-published Store, so every affected test fails.
        # Only use this together with a version bump of tamilanstore and an updated pin test.
        bundled = ROOT/'tamilanstore/src/main/assets/catalog.json'
        before = json.loads(bundled.read_text())
        before_versions = {a['id']: a['version'] for a in before['apps']}
        after_versions = {a['id']: a['version'] for a in result['apps']}
        changed = sorted(i for i in before_versions if before_versions[i] != after_versions.get(i))
        if changed:
            raise SystemExit(
                'refusing to overwrite the frozen bundled fallback: versions would change for '
                + ', '.join(f'{i} {before_versions[i]}->{after_versions.get(i)}' for i in changed)
                + '. Bump tamilanstore and update the pin tests first, or omit --also-write-bundled.')
        bundled.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n')
        print('wrote', bundled)

if __name__ == '__main__':
    main()
