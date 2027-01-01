#!/usr/bin/env python3
"""Post-deployment read-only proof of the authorized public releases and privacy-reviewed Launcher gallery on Pages.

Only fixed official paths; no owner data, external submissions or release mutation.
Run in main Pages deploy after the checked artifact is actually deployed.
"""
import hashlib
import json
import os
from pathlib import Path
import time
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
BASE = 'https://universalrp2003.github.io/RP-Android-Apps/'


def get_bounded(relative, limit):
    # Caller supplies only checked-in metadata names or pinned canonical APK names.
    assert relative and '..' not in relative and not relative.startswith('/') and ':' not in relative
    url = BASE + relative + '?verified=' + os.environ.get('GITHUB_SHA', 'local-check')
    request = urllib.request.Request(url, headers={'User-Agent': 'RP-Pages-Release-Verification', 'Cache-Control': 'no-cache'})
    # A CDN read can time out mid-body. Retry the same fixed URL a bounded number of times:
    # the bytes are still hash-checked afterwards, so a retry can never weaken verification.
    last = None
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                data = response.read(limit + 1)
            if len(data) > limit:
                raise ValueError('Oversized official response: ' + relative)
            return data
        except (TimeoutError, OSError) as error:
            last = error
            print(f'Retrying {relative} after transport error ({attempt + 1}/4): {error}', flush=True)
            time.sleep(5 * (attempt + 1))
    raise last


def validate_apk(data, size, digest):
    if len(data) != size or hashlib.sha256(data).hexdigest() != digest:
        raise ValueError('Live APK bytes do not match the exact published candidate')


def check_metadata():
    expected_catalog_dir = Path(os.environ.get('EXPECTED_CATALOG_DIR', ROOT / 'site'))
    catalog_names = {f'catalog{suffix}.json' for suffix in ('', '-v2', '-v3', '-v4', '-v5', '-v6', '-v7', '-v8', '-v9', '-v10', '-v11', '-v12', '-v13')}
    for name in ('index.html', 'wifi.html', 'oor-arivippu-guide.html', 'tv-guard-guide.html', 'tamilan-keyboard-guide.html', 'release-dates.json', 'catalog.json', 'catalog-v2.json', 'catalog-v3.json', 'catalog-v4.json', 'catalog-v5.json', 'catalog-v6.json', 'catalog-v7.json', 'catalog-v8.json', 'catalog-v9.json', 'catalog-v10.json', 'catalog-v11.json', 'catalog-v12.json', 'catalog-v13.json', 'phone-to-phone-guide.html', 'weekly-money-guide.html', 'live-guard-guide.html', 'animal-sounds-guide.html', 'images/social-preview-v25.png', 'images/tamilan-keyboard/tamil.png', 'images/tamilan-keyboard/english.png', 'images/tamilan-keyboard/symbols.png', 'images/tamilan-keyboard/settings.png', 'images/tamilan-keyboard/picker.png'):
        data = get_bounded(name, 2_000_000)
        # Catalogs are deliberately regenerated from canonical public release metadata during
        # the build. Compare Pages to that exact generated artifact, not the older checked-in
        # snapshot; all other web assets remain pinned to the reviewed source checkout.
        expected = expected_catalog_dir / name if name in catalog_names else ROOT / 'site' / name
        local = expected.read_bytes()
        matches = data == local if name.endswith(('.html', '.png')) else json.loads(data) == json.loads(local)
        if not matches:
            raise ValueError('Live metadata is not the tested current source: ' + name)
    print('PASS: live HTML, social preview image, release dates and generated catalogs match tested source', flush=True)


def main():
    assert os.environ.get('GITHUB_ACTIONS') == 'true' and os.environ.get('GITHUB_REF') == 'refs/heads/main'
    assert os.environ['PAGES_URL'].rstrip('/') + '/' == BASE
    expected_catalog_dir = Path(os.environ['EXPECTED_CATALOG_DIR'])
    for suffix in ('', '-v2', '-v3', '-v4', '-v5', '-v6', '-v7', '-v8'):
        if not (expected_catalog_dir / f'catalog{suffix}.json').is_file():
            raise FileNotFoundError('Generated catalog verification artifact is incomplete')
    # Allow bounded CDN propagation; do not accept stale pages or weaken hash checks.
    for attempt in range(8):
        try:
            check_metadata()
            break
        except (OSError, ValueError) as error:
            if attempt == 7:
                raise
            print(f'Waiting for current deployed metadata ({attempt + 1}/8): {error}', flush=True)
            time.sleep(10)
    health = json.loads((ROOT / 'docs/approved-health-candidates.json').read_text())
    checks = [('Oor-Arivippu-v1.1.17.apk', json.loads((ROOT/'docs/oor-trip-1.1.17-publication-receipt.json').read_text())),
              ('SMS-Guard-v1.1.18.apk', json.loads((ROOT/'docs/sms-guard-1.1.18-publication-receipt.json').read_text())),
          ('SMS-Guard-v1.1.19.apk', json.loads((ROOT/'docs/sms-guard-1.1.19-publication-receipt.json').read_text())),
          ('SMS-Guard-v1.1.20.apk', json.loads((ROOT/'docs/sms-guard-1.1.20-publication-receipt.json').read_text())),
              ('SMS-Guard-v1.1.17.apk', json.loads((ROOT/'docs/sms-guard-1.1.17-publication-receipt.json').read_text())),
              ('SMS-Guard-v1.1.16.apk', json.loads((ROOT/'docs/sms-guard-1.1.16-historical-mirror.json').read_text())),
              ('CleanSweep-v2.97.apk', json.loads((ROOT/'docs/live-guard-2.97-publication-receipt.json').read_text())),
              ('Oor-Arivippu-v1.1.16.apk', json.loads((ROOT/'docs/oor-about-guide-1.1.16-publication-receipt.json').read_text())),
              ('Oor-Arivippu-v1.1.15.apk', json.loads((ROOT/'docs/oor-family-1.1.15-publication-receipt.json').read_text())),
              ('Voice-Notes-v1.3.4.apk', health['apps']['voicenotes']),
              ('CleanSweep-v2.82.apk', health['apps']['cleaner']),
              ('Elderly-Launcher-v1.7.apk', json.loads((ROOT/'docs/launcher-1.7-publication.json').read_text()))]
    checks.append(('Oor-Arivippu-v1.1.19.apk', json.loads((ROOT/'docs/oor-location-1.1.19-publication-receipt.json').read_text())))
    checks.append(('Oor-Arivippu-v1.1.20.apk', json.loads((ROOT/'docs/oor-location-1.1.20-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.13.apk', json.loads((ROOT/'docs/tamilan-store-0.13-publication-receipt.json').read_text())))
    checks.append(('Oor-Arivippu-v1.1.21.apk', json.loads((ROOT/'docs/oor-1.1.21-publication.json').read_text())))
    checks.append(('Oor-Arivippu-v1.1.22.apk', json.loads((ROOT/'docs/oor-1.1.22-publication.json').read_text())))
    checks.append(('Oor-Arivippu-v1.1.26.apk', json.loads((ROOT/'docs/oor-1.1.26-publication.json').read_text())))
    checks.append(('Oor-Arivippu-v1.1.27.apk', json.loads((ROOT/'docs/oor-1.1.27-publication.json').read_text())))
    checks.append(('CleanSweep-v2.98.apk', json.loads((ROOT/'docs/live-guard-2.98-publication-receipt.json').read_text())))
    checks.append(('Elderly-Launcher-v1.9.apk', json.loads((ROOT/'docs/launcher-1.9-publication.json').read_text())))
    checks.append(('System-App-Disabler-v0.4.1.apk', json.loads((ROOT/'docs/appdisabler-0.4.1-publication.json').read_text())))
    checks.append(('Android-TV-Guard-v1.5.2.apk', json.loads((ROOT/'docs/tvguard-v1.5.2-publication.json').read_text())))
    checks.append(('Android-TV-Guard-v1.5.3.apk', json.loads((ROOT/'docs/tvguard-v1.5.3-publication.json').read_text())))
    checks.append(('Android-TV-Guard-v1.5.6.apk', json.loads((ROOT/'docs/tvguard-v1.5.6-publication.json').read_text())))
    checks.append(('System-App-Disabler-v0.5.0.apk', json.loads((ROOT/'docs/system-app-disabler-v0.5.0-publication.json').read_text())))
    checks.append(('System-App-Disabler-v0.5.1.apk', json.loads((ROOT/'docs/system-app-disabler-v0.5.1-publication.json').read_text())))
    current_names = {app['url'].rsplit('/', 1)[-1] for app in json.loads((ROOT/'site/catalog-v2.json').read_text())['apps']}
    # Secret Message is a separately managed app with a large signed APK; its page links directly
    # to the immutable GitHub release rather than duplicating the APK on Pages.
    current_names.discard('Secret-Message-v1.3.1.apk')
    checks.append(('Secret-Message-v1.3.1.apk', {'bytes': 40597933, 'apk_sha256': '9b495320492bdc18c7435ee7f03b5226eda4c6e06c1373b3709711008ff02c3d', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.3.1/Secret-Message-v1.3.1.apk'}))
    current_names.add('Phone-to-Phone-v1.3.7.apk')
    checks.append(('Phone-to-Phone-v1.3.7.apk', {'bytes': 74763386, 'apk_sha256': '2b9030082d6e5bffc1de2f61461d2127e111dca9f491663b465af09079587768', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/phone-to-phone-v1.3.7/Phone-to-Phone-v1.3.7.apk'}))
    # Store 0.14, 0.15 and 0.16 stay byte-checked from their immutable GitHub releases; 0.17 is the mirrored current build.
    checks.append(('Tamilan-Store-v0.14.apk', json.loads((ROOT/'docs/tamilan-store-0.14-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.15.apk', json.loads((ROOT/'docs/tamilan-store-0.15-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.16.apk', json.loads((ROOT/'docs/tamilan-store-0.16-publication-receipt.json').read_text())))
    # 0.22 is the mirrored current build; 0.20 stays byte-checked from its immutable GitHub release.
    current_names.add('Daily-Collection-v1.1.apk')
    current_names.add('RP-Voice-Engine-v0.11.apk')
    current_names.add('RP-Smart-Announcer-v0.15.apk')
    checks.append(('RP-Voice-Engine-v0.11.apk', {'bytes': 26910366, 'apk_sha256': '8967ccc19c483af5ecc05ff07ec68966ef1b5158fb9eee0beb20013f1f4a3259', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-voice-engine-v0.11/RP-Voice-Engine-v0.11.apk'}))
    checks.append(('RP-Smart-Announcer-v0.15.apk', {'bytes': 1921868, 'apk_sha256': '9fc81bba7f0bae9e7ddaaae8a87592b1d828ea5970fe4d5ece0a7a1c25e2a123', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-smart-announcer-v0.15/RP-Smart-Announcer-v0.15.apk'}))
    current_names.add('Smart-Gallery-v0.12.apk')
    checks.append(('Smart-Gallery-v0.12.apk', {'bytes': 8795056, 'apk_sha256': '6840ea24867c975f201045eb4dce6237e61836b5a6b6acf11daeacaab39c05d7', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-gallery-v0.12/Smart-Gallery-v0.12.apk'}))
    current_names.add('Smart-File-Manager-v0.11.apk')
    checks.append(('Smart-File-Manager-v0.11.apk', {'bytes': 8881857, 'apk_sha256': 'f10f6006a60d3fea62fd3b162e894c6838c7ce61d9c18d976f0c60ce9365a682', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.11/Smart-File-Manager-v0.11.apk'}))
    checks.append(('Daily-Collection-v1.1.apk', json.loads((ROOT/'docs/daily-collection-1.1-publication-receipt.json').read_text())))
    current_names.add('CleanSweep-v3.24.apk')
    checks.append(('CleanSweep-v3.24.apk', json.loads((ROOT/'docs/live-guard-3.24-publication-receipt.json').read_text())))
    current_names.add('Site-Ledger-v1.0.apk')
    checks.append(('Site-Ledger-v1.0.apk', json.loads((ROOT/'docs/site-ledger-1.0-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.23.apk', json.loads((ROOT/'docs/live-guard-3.23-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.22.apk', json.loads((ROOT/'docs/live-guard-3.22-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.21.apk', json.loads((ROOT/'docs/live-guard-3.21-publication-receipt.json').read_text())))
    checks.append(('Ramesh-Radio-v1.34.apk', json.loads((ROOT/'docs/ramesh-radio-v1.34-publication-receipt.json').read_text())))
    checks.append(('Ramesh-Radio-v1.35.apk', json.loads((ROOT/'docs/ramesh-radio-v1.35-publication-receipt.json').read_text())))
    current_names.add('Tamilan-Store-v0.35.apk')
    checks.append(('Tamilan-Store-v0.35.apk', json.loads((ROOT/'docs/tamilan-store-0.35-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.34.apk', json.loads((ROOT/'docs/tamilan-store-0.34-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.32.apk', json.loads((ROOT/'docs/tamilan-store-0.32-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.28.apk', json.loads((ROOT/'docs/tamilan-store-0.28-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.26.apk', json.loads((ROOT/'docs/tamilan-store-0.26-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.25.apk', json.loads((ROOT/'docs/tamilan-store-0.25-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.24.apk', json.loads((ROOT/'docs/tamilan-store-0.24-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.23.apk', json.loads((ROOT/'docs/tamilan-store-0.23-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.22.apk', json.loads((ROOT/'docs/tamilan-store-0.22-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.20.apk', json.loads((ROOT/'docs/tamilan-store-0.20-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.19.apk', json.loads((ROOT/'docs/tamilan-store-0.19-publication-receipt.json').read_text())))
    current_names.discard('RP-Speech-Recognition-Engine-v0.11.apk')
    checks.append(('RP-Speech-Recognition-Engine-v0.11.apk', json.loads((ROOT/'docs/rp-speech-recognition-engine-v0.11-publication-receipt.json').read_text())))
    checks.append(('RP-Speech-Recognition-Engine-v0.9.apk', json.loads((ROOT/'docs/rp-speech-recognition-engine-v0.9-publication-receipt.json').read_text())))
    current_names.add('Tamilan-Keyboard-v1.23.apk')
    checks.append(('Tamilan-Keyboard-v1.23.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.23-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.20.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.20-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.19.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.19-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.11.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.11-publication-receipt.json').read_text())))
    # 1.10 remains immutable history; it is verified at GitHub, not duplicated on Pages.
    checks.append(('Tamilan-Keyboard-v1.10.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.10-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.5.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.5-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.4.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.4-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.1.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.1-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v1.0.apk', json.loads((ROOT/'docs/tamilan-keyboard-1.0-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Keyboard-v0.6.apk', json.loads((ROOT/'docs/tamilan-keyboard-0.6-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.18.apk', json.loads((ROOT/'docs/tamilan-store-0.18-publication-receipt.json').read_text())))
    checks.append(('Tamilan-Store-v0.17.apk', json.loads((ROOT/'docs/tamilan-store-0.17-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v0.10.apk', json.loads((ROOT/'docs/weekly-money-0.10-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v0.11.apk', json.loads((ROOT/'docs/weekly-money-0.11-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.0.apk', json.loads((ROOT/'docs/weekly-money-1.0-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.1.apk', json.loads((ROOT/'docs/weekly-money-1.1-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.2.apk', json.loads((ROOT/'docs/weekly-money-1.2-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.3.apk', json.loads((ROOT/'docs/weekly-money-1.3-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.4.apk', json.loads((ROOT/'docs/weekly-money-1.4-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.5.apk', json.loads((ROOT/'docs/weekly-money-1.5-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.7.apk', json.loads((ROOT/'docs/weekly-money-1.7-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.8.apk', json.loads((ROOT/'docs/weekly-money-1.8-publication-receipt.json').read_text())))
    checks.append(('Weekly-Money-v1.8.1.apk', json.loads((ROOT/'docs/weekly-money-1.8.1-publication-receipt.json').read_text())))
    current_names.add('Kurippu-v1.5.apk')
    checks.append(('Kurippu-v1.5.apk', json.loads((ROOT/'docs/kurippu/approved-1.5.json').read_text())))
    checks.append(('Kurippu-v1.4.apk', json.loads((ROOT/'docs/kurippu/approved-1.4.json').read_text())))
    checks.append(('Kurippu-v1.3.apk', json.loads((ROOT/'docs/kurippu/approved-1.3.json').read_text())))
    current_names.add('PulseEQ-v1.15.apk')
    checks.append(('PulseEQ-v1.15.apk', json.loads((ROOT/'docs/pulseeq/approved-1.15.json').read_text())))
    checks.append(('PulseEQ-v1.14.apk', {'bytes': 12231329, 'apk_sha256': '720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.14/PulseEQ-v1.14.apk'}))
    current_names.add('Weekly-Money-v1.8.1.apk')
    current_names.add('Animal-Sounds-v0.26.apk')
    checks.append(('Animal-Sounds-v0.26.apk', json.loads((ROOT/'docs/animal-sounds-0.26-publication-receipt.json').read_text())))
    # Voice Notes 1.3.5 is the mirrored current build; 1.3.4 above stays checked as immutable history.
    checks.append(('Voice-Notes-v1.3.5.apk', {'bytes': 1952870, 'apk_sha256': '913c2f27977a5024377a17ae6160bb9730d292f73b375fbb061139b45102b1fe', 'url': 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/voice-notes-v1.3.5/Voice-Notes-v1.3.5.apk'}))
    checks.append(('CleanSweep-v3.00.apk', json.loads((ROOT/'docs/live-guard-3.00-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.01.apk', json.loads((ROOT/'docs/live-guard-3.01-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.02.apk', json.loads((ROOT/'docs/live-guard-3.02-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.04.apk', json.loads((ROOT/'docs/live-guard-3.04-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.05.apk', json.loads((ROOT/'docs/live-guard-3.05-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.12.apk', json.loads((ROOT/'docs/live-guard-3.12-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.17.apk', json.loads((ROOT/'docs/live-guard-3.17-publication-receipt.json').read_text())))
    # 3.15 and 3.16 were published but never mirrored to Pages (3.17 superseded them within a day), so
    # their receipts are recorded while their bytes stay only on GitHub.
    checks.append(('CleanSweep-v3.16.apk', json.loads((ROOT/'docs/live-guard-3.16-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.15.apk', json.loads((ROOT/'docs/live-guard-3.15-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.14.apk', json.loads((ROOT/'docs/live-guard-3.14-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v3.13.apk', json.loads((ROOT/'docs/live-guard-3.13-publication-receipt.json').read_text())))
    checks.append(('CleanSweep-v2.99.apk', json.loads((ROOT/'docs/live-guard-2.99-publication-receipt.json').read_text())))
    for name, pin in checks:
        # 120 MB keeps every post-deploy download bounded while admitting Phone to Phone 1.3.6
        # (113.1 MB) and Animal Sounds (52.8 MB); the pinned size and SHA-256 remain the hard checks.
        assert 0 < pin['bytes'] < (270_000_000 if name.startswith('RP-Speech-Recognition-Engine-') else 120_000_000)
        if name not in current_names:
            # Retain immutable historical releases, but not duplicate Pages mirrors.
            historical_tags = {'Elderly-Launcher-v1.7.apk': 'elderly-launcher-v1.7', 'SMS-Guard-v1.1.19.apk': 'sms-guard-v1.1.19', 'SMS-Guard-v1.1.18.apk': 'sms-guard-v1.1.18', 'SMS-Guard-v1.1.17.apk': 'sms-guard-v1.1.17', 'SMS-Guard-v1.1.16.apk': 'sms-guard-v1.1.16', 'CleanSweep-v2.82.apk': 'live-guard-v2.82', 'CleanSweep-v3.05.apk': 'live-guard-v3.05', 'CleanSweep-v3.14.apk': 'live-guard-v3.14', 'CleanSweep-v3.15.apk': 'live-guard-v3.15', 'CleanSweep-v3.16.apk': 'live-guard-v3.16', 'CleanSweep-v3.17.apk': 'live-guard-v3.17', 'Kurippu-v1.3.apk': 'kurippu-v1.3', 'Kurippu-v1.4.apk': 'kurippu-v1.4', 'Voice-Notes-v1.3.4.apk': 'voice-notes-v1.3.4'}
            url = pin.get('url') or ('https://github.com/universalrp2003/RP-Android-Apps/releases/download/' + historical_tags[name] + '/' + name)
            assert url and url.startswith('https://github.com/universalrp2003/RP-Android-Apps/releases/download/') and url.endswith('/'+name)
            with urllib.request.urlopen(url, timeout=60) as response:
                data = response.read(pin['bytes'] + 1)
            validate_apk(data, pin['bytes'], pin['apk_sha256'])
            print(f'PASS: immutable GitHub APK {name}', flush=True)
            continue
        validate_apk(get_bounded('apks/' + name, pin['bytes']), pin['bytes'], pin['apk_sha256'])
        print(f'PASS: live APK {name}: {pin["bytes"]}B SHA256 {pin["apk_sha256"]}', flush=True)
    gallery = json.loads((ROOT/'docs/launcher-1.7-gallery-review.json').read_text())
    for image in gallery['images']:
        data = get_bounded(image['website'], 1_000_000)
        validate_apk(data, image['bytes'], image['sha256'])
        print('PASS: live privacy-reviewed Launcher screenshot ' + image['website'], flush=True)
    oor_gallery=json.loads((ROOT/'docs/oor-family-1.1.15-gallery-review.json').read_text())
    for image in oor_gallery['images']+[oor_gallery['artwork_archive']]:
        data=get_bounded(image['website'],2_000_000)
        validate_apk(data,image['bytes'],image['sha256'])
    for image in json.loads((ROOT/'docs/oor-compass-1.1.22-gallery-review.json').read_text())['images']:
        validate_apk(get_bounded(image['website'], 1_000_000), image['bytes'], image['sha256'])
    phone_gallery = json.loads((ROOT / 'docs/phone-to-phone-1.3.3-gallery-review.json').read_text())
    for image in phone_gallery['images']:
        validate_apk(get_bounded(image['website'], 1_000_000), image['bytes'], image['sha256'])
    print(f"PASS: {len(phone_gallery['images'])} owner-supplied Phone to Phone 1.3.3 screenshots match pinned bytes on the live website", flush=True)
    animal_gallery = json.loads((ROOT / 'docs/animal-sounds-0.20-gallery-review.json').read_text())
    for image in animal_gallery['images']:
        validate_apk(get_bounded(image['website'], 1_000_000), image['bytes'], image['sha256'])
    print(f"PASS: {len(animal_gallery['images'])} owner-authorized Animal Sounds screenshots match pinned bytes on the live website", flush=True)
    print('::notice title=Live redacted Oor gallery::Four reviewed masked screenshots and artwork ZIP match pinned bytes on the live website; originals are not published.',flush=True)
    print(f'PASS: {len(checks)} exact public APKs verified (current Pages mirrors + immutable GitHub history), safe galleries checked; no APK ZIP mirrors or Google/device clearance claimed', flush=True)


if __name__ == '__main__':
    try:
        main()
    except Exception:
        import traceback
        print('::error title=Live Pages byte verification::'+traceback.format_exc()[-6000:].replace('%','%25').replace('\n','%0A'), flush=True)
        raise
