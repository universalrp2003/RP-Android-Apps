"""Defer only the baseline app's exact bilingual website-update prompt in the emulator."""
import json
from pathlib import Path
import re

PACKAGE = 'com.universalrp.smsguard'


def published_version():
    # Use the checked-in release catalog, not arbitrary text from the device or network.
    catalog = Path(__file__).resolve().parents[2] / 'site/catalog-v7.json'
    entry, = [a for a in json.loads(catalog.read_text(encoding='utf-8'))['apps']
              if a['id'] == 'smsguard' and a['packageName'] == PACKAGE]
    version = entry['version']
    if not re.fullmatch(r'[0-9]+(?:\.[0-9]+){1,3}', version):
        raise ValueError('Invalid SMS Guard version')
    return version


def notices(version):
    return (
        {'புதுப்பிப்பு உள்ளது',
         f'புதிய பதிப்பு {version} அதிகாரப்பூர்வ இணையதளத்தில் உள்ளது. உலாவியில் பதிவிறக்குங்கள்; இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது.',
         'அதிகாரப்பூர்வ இணையதளத்தைத் திற', 'பிறகு'},
        {'Update available',
         f'Version {version} is available on the official website. Download it in your browser; this app does not download or install APKs.',
         'Open official website', 'Later'},
    )


# Retain exact historical notices for cached catalogs during an in-place upgrade.
NOTICES = tuple(labels for version in dict.fromkeys(('1.1.17', '1.1.18', '1.1.20', '1.1.25', '1.1.26', published_version()))
                for labels in notices(version))


def known_update_later(nodes):
    labelled = [n for n in nodes if n.get('text', '').strip()]
    if len(labelled) != 4 or any(n.get('package') != PACKAGE for n in labelled):
        return None
    if {n.get('text') for n in labelled} not in NOTICES:
        return None
    buttons = [n for n in labelled if n.get('text') in ('பிறகு', 'Later')]
    if len(buttons) != 1 or buttons[0].get('enabled') != 'true':
        return None
    return buttons[0]
