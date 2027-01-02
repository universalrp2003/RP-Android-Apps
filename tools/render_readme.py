"""Render the GitHub directory after syncing published feeds, dates and Store receipt."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SITE = 'https://universalrp2003.github.io/RP-Android-Apps/'
RELEASES = 'https://github.com/universalrp2003/RP-Android-Apps/releases'
GROUPS = {
    'Voice & accessibility · குரலும் அணுகல்தன்மையும்': {
        'tamilkeyboard': 'Type Tamil or English. For voice typing, install the speech engine below.<br>தமிழிலும் ஆங்கிலத்திலும் தட்டச்சு செய்யலாம். குரல் தட்டச்சுக்கு அடுத்த செயலியையும் நிறுவவும்.',
        'speechengine': 'Turn speech into text offline. Choose Tamil or English and allow microphone access.<br>இணையமின்றிப் பேச்சை எழுத்தாக மாற்றலாம்.',
        'voiceengine': 'Read text aloud offline. This is the text-to-speech engine, not the dictation app.<br>எழுத்துகளைக் குரலில் கேட்கலாம்.',
        'announcer': 'Hear spoken alerts without looking at the screen.<br>அறிவிப்புகளைக் குரலில் கேட்கலாம்.',
        'vasanthi': 'Identify nearby sounds, such as a doorbell, in Tamil.<br>சுற்றுப்புற ஒலிகளைத் தமிழில் அறியலாம்.',
        'launcher': 'Use a simpler home screen with large controls.<br>பெரிய பொத்தான்களுடன் எளிய முகப்புத் திரை.',
        'oorarivippu': 'Hear place names and destination alerts as you travel.<br>பயணத்தில் ஊர் பெயர்களையும் இலக்கு எச்சரிக்கைகளையும் கேட்கலாம்.',
    },
    'Security & privacy · பாதுகாப்பும் தனியுரிமையும்': {
        'smsguard': 'Hear incoming messages in Tamil or English and check suspicious SMS.<br>குறுஞ்செய்திகளைக் கேட்கவும் சந்தேகமான செய்திகளைச் சரிபார்க்கவும்.',
        'liveguard': 'Track mobile and Wi-Fi usage and hear daily briefings.<br>இணையப் பயன்பாட்டைக் கண்காணிக்கலாம்.',
        'tvguard': 'Remote-friendly TV launcher and file hub; System App Disabler is a separate optional app.<br>ரிமோட்டால் இயக்கக்கூடிய டிவி முகப்பும் கோப்பு மையமும்; செயலி முடக்கி தனியான விருப்பச் செயலி.',
        'appdisabler': 'Disable selected system apps with Shizuku. Disabling essential services can break your device.<br>முக்கிய அமைப்புச் செயலிகளை முடக்கினால் சாதனம் செயலிழக்கலாம்.',
        'secretmessage': 'Exchange private messages. No independent security review: do not rely on it for personal safety.<br>சுயாதீனப் பாதுகாப்பு ஆய்வு செய்யப்படவில்லை. பாதுகாப்புக்கு இதை நம்ப வேண்டாம்.',
        'phonetophone': 'Connect two phones directly for communication.<br>இரு கைபேசிகளை இணைத்துத் தொடர்புகொள்ளலாம்.',
    },
    'Finance · வரவு செலவு': {
        'dailycollection': 'Record daily collections. This separate ledger cannot import Weekly Money backups.<br>தினசரி வசூலைப் பதிவிடலாம். வார வசூல் காப்புப் பிரதியைப் பயன்படுத்த முடியாது.',
        'weeklymoney': 'Track weekly collections offline. Keep both your master password and an external encrypted backup.<br>முதன்மைக் கடவுச்சொல்லையும் வெளிப்புறக் காப்புப் பிரதியையும் பாதுகாக்கவும்.',
        'dailyvault': 'Log spending and keep notes offline.<br>செலவுகளையும் குறிப்புகளையும் இணையமின்றிப் பதிவிடலாம்.',
        'sitekanakku': 'Offline construction-site attendance and wage ledger with Tamil/English setup, settlements, PDF reports and manual JSON backup.<br>கட்டுமான சைட் வருகை மற்றும் கூலி கணக்கு; தமிழ்/ஆங்கில அமைப்பு, கணக்குத் தீர்வு, PDF அறிக்கை மற்றும் கைமுறை JSON காப்பு.',
    },
    'Music & sound · இசையும் ஒலியும்': {
        'radio': 'Listen to online radio stations.<br>இணைய வானொலி கேட்கலாம்.',
        'pulseeq': 'Adjust the equalizer for music playback.<br>இசையின் ஒலியமைப்பை மாற்றலாம்.',
        'vocalremover': 'Separate vocals from instrumental music.<br>பாடலில் குரலையும் இசையையும் பிரிக்கலாம்.',
        'animalvoice': 'Explore animal calls and sounds.<br>விலங்குகளின் ஒலிகளைக் கேட்கலாம்.',
    },
    'Everyday tools · அன்றாடக் கருவிகள்': {
        'kurippu': 'Write and organize notes.<br>குறிப்புகளை எழுதி ஒழுங்குபடுத்தலாம்.',
        'voicenotes': 'Dictate a note in Tamil or English and hear it read back.<br>குறிப்பைப் பேசி எழுதி மீண்டும் கேட்கலாம்.',
        'smartgallery': 'Browse local photos and videos. Save edits as a copy.<br>படங்களையும் காணொளிகளையும் பார்க்கலாம். திருத்திய படத்தை நகலாகச் சேமிக்கவும்.',
        'filemanager': 'Browse files, inspect storage and find duplicates.<br>கோப்புகளை நிர்வகிக்கவும் நகல்களைக் கண்டறியவும்.',
        'rpastrology': 'Offline Tamil/English astrology: birth charts, KP Brain answers, Panchangam, Porutham, Muhurtham, Hora and a Live 3D Sky with a full-360° compass.<br>இணையமின்றி தமிழ்/ஆங்கில ஜோதிடம்: பிறப்பு ஜாதகம், KP Brain பதில்கள், பஞ்சாங்கம், பொருத்தம், முகூர்த்தம், ஹோரை மற்றும் முழு 360° திசைகாட்டியுடன் நேரலை 3D வானம்.<br><details><summary>Full feature list · முழு அம்சங்கள்</summary><br>• 100% ஆஃப்லைன் · Swiss Ephemeris துல்லியம் · KP New ayanamsa + Placidus · தமிழ்/ஆங்கிலம் · Light/Dark theme.<br>• Live 3D Sky 360°: ஒரே பொத்தானில் Dome/Horizon/Top/Orbit சுழற்சி, லக்ன வரி, போன் திசைகாட்டி, தேதி/நேரம் மற்றும் இடம் தனி உரையாடல்களில் திருத்தம், நேர இயந்திரம் (1 hr/sec, 1 day/sec), கோளைத் தட்டினால் KP விவரங்கள்; 0.8.16: நிலையான 3D கேமரா, விடியல்–இரவு வான வண்ணம், நகரும் மேகங்கள்; 0.8.17: முகப்புத் திரை வானத்தை மையமாகக் கொண்டது, விழச்செய்த பழைய தேதி/நேரக் கட்டுப்பாடுகளுக்குப் பதிலாக ஒரே Compose தாள்; 0.8.18: இருண்ட தாளிலும் அட்டைகளிலும் தெளிவான நிறங்கள், ஒரு இடம் ஒரே வரி + தேடல் முடிவுகள் பெட்டிக்கு நேரடியாகக் கீழே, சுருக்கமான BTR தாவல்; 0.8.24–0.8.27: முழுத்திரை இரட்டைப் பார்வை (வானக் குவிமாடம் + ஊடாடும் 3D சூரிய குடும்பம், KP ராசி வளையம், குவி/பின்தொடர் கேமரா, யதார்த்த கிரக விரிவாக்கம்).<br>• KP Brain ஆஃப்லைன் Q&A (35+ தலைப்புகள்): திருமணம், காதல்/வரன் பொருத்தம், புனர்பூ தோஷம், வேலை/தொழில், சிறந்த துறைகள், அரசு வேலை, பணம்/கடன், வீடு/வாகனம், வெளிநாடு, பிள்ளைகள், கல்வி, ஆரோக்கியம், வழக்கு, தற்போதைய தசை, கோச்சாரம். எளிய மொழி பதில் முதலில் + அருகில்/உச்ச சாதக காலங்கள் + விரிக்கக்கூடிய KP சான்றுகள். சுதந்திர உரைக் கேள்வி (தமிழ்/ஆங்கிலம்).<br>• முழு KP ஜாதகம்: D1 + D9/D10 … D144 பிரிவு ஜாதகங்கள் (தென்னிந்திய பாணி), KP பாவ கஸ்ப்கள் + Devaraj/Bhaskaran கஸ்ப் இணைப்புகள், ஒவ்வொரு கோளுக்கும்/பாவத்திற்கும் A–D காரகர்கள், விம்சோத்தரி தசா–புக்தி–அந்தர–சூட்சுமம், கோச்சார கஸ்ப் இணைப்புகள், தாராபலம், சர்வாஷ்டகவர்கம்/பின்னாஷ்டகவர்கம், ஷட்பலம், பாவ பலம், முழு KP பலன்.<br>• BTR — பிறப்பு நேரத் திருத்தம்: கடந்த நிகழ்வுகளைத் தானாகக் கணித்து சரி/தேதி மாற்று/இல்லை சரிபார்ப்பு (14 நிகழ்வு வகைகள், 10+ உள்ளீடுகள்), ±1வி/±10வி/±1நி நுண் திருத்தம்.<br>• தினசரி பஞ்சாங்கம்: திதி/நட்சத்திரம்/யோகம்/கரணம், சூரிய உதயம்–அஸ்தமனம், பிரம்ம முகூர்த்தம், ராகு/எமகண்டம்/குளிகை, 24 ஹோரைகள். மாதாந்த நல்ல நாட்கள் — பச்சை/அம்பர்/சிவப்பு (சந்திராஷ்டமம் & நிதான தரம்). நிகழ்வுக்கேற்ப KP சப்-லார்டு முகூர்த்தத் தேர்வு.<br>• KP திருமணப் பொருத்தம்: 7/5/11 பாவ சப்-லார்டுகள், புனர்பூ தோஷம், தசா-சந்தி சோதனை + நேரலை Ruling Planets.<br>• 27-பக்க PDF அறிக்கை (சேமி/பகிர்) + ஒரு-பக்க PDF, ஒரே தட்டில் Share-to-AI முழு KP டாசியர், 18,000+ நகரங்கள், Google Maps இடத் தேர்வு, dd/MM/yyyy தானியங்கி தேதி உள்ளீடு, பல சேமித்த ஜாதகங்கள், JSON ஏற்றுமதி/இறக்குமதி, உள்ளமை தமிழ்/ஆங்கில வழிகாட்டி.<br></details>',
    },
}
SOURCES = dict(liveguard='cleaner', pulseeq='equalizer', dailycollection='dailycollection',
               phonetophone='secretmessage/phone-to-phone', secretmessage='secretmessage/wifi-test')
ANCHORS = dict(tvguard='tv-guard', speechengine='speechengine', announcer='announcer', voiceengine='voiceengine', rpastrology='rpastrology')


def render_readme():
    site = ROOT / 'site'
    feed = max(site.glob('catalog-v*.json'), key=lambda p: int(p.stem.split('-v')[1]))
    apps = {a['id']: a for a in json.loads(feed.read_text())['apps']}
    dates = json.loads((site / 'release-dates.json').read_text())['releases']
    store_tag, = [tag for tag in dates if tag.startswith('tamilan-store-v')]
    receipt = ROOT / 'docs' / (store_tag.replace('-v', '-') + '-publication-receipt.json')
    store = json.loads(receipt.read_text())
    ids = [key for group in GROUPS.values() for key in group]
    if sorted(ids) != sorted(apps):
        raise ValueError('Assign each regular app to exactly one README category')
    apps['tamilanstore'] = dict(name='Tamilan Store', version=store['version'], url=store['url'],
                               releaseUrl=store['release_url'], size=store['bytes'])
    html = (site / 'index.html').read_text()
    for key, app in apps.items():
        tag = app['releaseUrl'].split('/')[-1]
        anchor = ANCHORS.get(key, tag.rsplit('-v', 1)[0])
        if f'id="app-{anchor}"' not in html or not app['url'].startswith(f'{RELEASES}/download/{tag}/'):
            raise ValueError(f'Check website and APK links for {key}')
        app.update(date=dates[tag], anchor=anchor, title=app['name'].split(' (')[0])

    lines = [f'''<!-- Generated by tools/render_readme.py via tools/sync_catalog_counts.py -->
![RP IDEAS — Android apps](docs/rp-ideas.svg)

# {len(apps)} free, open-source Android apps

**தமிழிலும் ஆங்கிலத்திலும் இலவச ஆண்ட்ராய்டு செயலிகள்**

[Website · இணையதளம்]({SITE}) · [All releases]({RELEASES}) · [Privacy · தனியுரிமை](PRIVACY.md)

## தமிழன் ஸ்டோர் · Tamilan Store

Browse and update all {len(ids)} regular apps in one place. Prefer a single APK? Choose a category below.<br>
ஸ்டோர் கட்டாயமில்லை. கீழே ஒரு பிரிவைத் திறந்து செயலியை நேரடியாகப் பதிவிறக்கலாம்.

**[Download Tamilan Store {store['version']} APK]({store['url']})** · {store['bytes']/1e6:.1f} MB · Android 8.0+<br>
[Release notes]({store['release_url']}) · [Preview]({SITE}#app-tamilan-store) · [Source](tamilanstore/)

<a id="current-releases-and-updates"></a>

## Latest updates · புதிய பதிப்புகள்
''']
    for a in sorted(apps.values(), key=lambda a: a['date'], reverse=True)[:3]:
        lines.append(f"- [{a['title']} {a['version']}]({a['releaseUrl']}) · {a['date'][:10]}")
    lines.append('\n## Download an app · செயலியைத் தேர்ந்தெடுக்கவும்\n')
    for label, group in GROUPS.items():
        lines.append(f'<details>\n<summary><strong>{label}</strong> ({len(group)})</summary>\n')
        for key, description in group.items():
            a = apps[key]
            source = SOURCES.get(key, key)
            if not (ROOT / source).is_dir():
                raise ValueError(source)
            requirement = 'Android 10+' if key in ('vocalremover', 'phonetophone') else 'Android 8.0+'
            if key in ('speechengine', 'voiceengine'):
                requirement += ' · ARM64'
            if key == 'tvguard':
                requirement = 'Android TV 8.0+'
            guide = a['anchor'] + '-guide.html'
            links = f"[Preview]({SITE}#app-{a['anchor']}) · [Notes]({a['releaseUrl']}) · [Source]({source}/)"
            if (site / guide).exists():
                links += f' · [Guide]({SITE}{guide})'
            lines.append(f'''### {a['title']} ({a['tamilName']})

{description}

**[Download APK · {a['version']}]({a['url']})** · {a['size']/1e6:.1f} MB · {requirement}<br>
{links}
''')
        lines.append('</details>\n')
    lines.append('''## Install and update · நிறுவலும் புதுப்பிப்பும்

- Download from this repository or the official website. Check the [APK hashes](docs/published-release-digests.md). A matching hash is not a safety guarantee. **Stop if Play Protect warns you.**
- Update in place. Uninstalling can erase local data. If signatures differ, export a backup first and follow the [signing migration guide](docs/fresh-install-signing-migration.md).
- செயலியை நீக்கினால் தரவு அழியலாம். முதலில் காப்புப் பிரதி எடுக்கவும். Play Protect எச்சரித்தால் நிறுவ வேண்டாம்.
- [Secret Message security limits](docs/secret-message-security-design.md): the relay sees IP addresses, timing and traffic volume.

[About the apps](docs/apps-about.md) · [Build instructions](PROJECT-NOTES.md#build) · [History & device tests](PROJECT-NOTES.md) · [License](LICENSE)

Developed by **Rameshprathap R (@universalrp2003)** with shared project contributions, including software assistance from **Arena.ai Agent Mode**.
''')
    return '\n'.join(lines)
