# RP Astrology 0.8.20 — ஆர்.பி. ஜோதிடம்

- **Moon readout polish.** The Tamil Moon line uses the short `சந்:` prefix at 10.5sp with tighter padding, so Tithi and illumination fit on one line. The planet inspector shows `ஒளி` (Illumination) in Tamil.
- **Sky Soundscape, off by default.** Tap the 🔊 / 🔇 icon in the Sky View's top bar to turn on a procedural soundscape made on the device: a breeze and a Tanpura Sa-Pa drone by day, a warm shimmer at dusk and dawn, a deep cosmic hum at night. Each quick-jump tap plays a short graha chime (Sa-Re-Ga-Ma-Pa-Dha-Ni). No audio files, no permission, no background playback.
- **Conjunctions and eclipses.** A faint gold arc links two grahas within 5°. The planet card lists its conjunct (இணைவு) and any Sun or Moon within 12° of Rahu or Ketu (கிரகணம்).
- **Panchangam Pulse.** The Date, Time and Place sheet shows sunrise and sunset, the current hora lord, and a Rahu Kalam or Yamagandam warning when the chosen time falls inside it.
- Still 100% offline, same package, zero new permissions, bilingual Tamil/English.

**APK:** `RP-Astrology-v0.8.20.apk` · 12,304,062 bytes · SHA-256 `9b9377746c532286c62504de06263c122cd695aee11ef8e13418981e3de57097`

**Build and test:** CI ran the unit suite (new `SkySoundAndConjunctionTest`), release lint, the signed release build, the package, version and signer checks, and then published the APK it built. **Not installed on a phone**: no physical-device test of these exact bytes is recorded. The sound and the Panchangam card should be tried on a real device before relying on them.

## தமிழ்

- **சந்திர வரி மெருகு.** தமிழ் சந்திர வரி குறுகிய `சந்:` முன்னொட்டுடன், 10.5sp அளவில், குறைந்த இட இடைவெளியுடன்; திதியும் ஒளி சதவீதமும் ஒரே வரியில் பொருந்தும். கோள் விவரத்தில் `ஒளி` காட்டப்படுகிறது.
- **வான் ஒலி, இயல்பாக அணைந்திருக்கும்.** வான் காட்சியின் மேல் வலது பொத்தானில் 🔊 / 🔇 ஐத் தட்டினால் சாதனத்திலேயே உருவாக்கப்படும் ஒலி இயங்கும்: பகலில் தென்றலும் தம்பூரா சா-பா இசையொலியும், அந்தியிலும் விடியலிலும் மென்மையான ஒளி, இரவில் ஆழ்ந்த விண்வெளி ஹம். விரைவுப் பட்டைத் தட்டலுக்கு கோள் மணி ஒலி (சா-ரி-க-ம-ப-த-நி). ஒலிக்கோப்புகள் இல்லை, அனுமதி இல்லை, பின்னணி இயக்கம் இல்லை.
- **இணைவும் கிரகணமும்.** 5° க்குள் இரு கோள்களை இணைக்கும் மங்கலான தங்க வளைவு. கோள் அட்டை இணைவை (இணைவு) மற்றும் ராகு/கேதுவிலிருந்து 12° க்குள் உள்ள சூரியன்/சந்திரனை (கிரகணம்) காட்டும்.
- **பஞ்சாங்க துடிப்பு.** நாள் · நேரம் · இடம் தாளில் சூரிய உதயம், அஸ்தமனம், தற்போதைய ஹோரை அதிபதி, தேர்ந்தெடுத்த நேரம் ராகு காலம் அல்லது எமகண்டத்தில் இருந்தால் எச்சரிக்கை.
- எல்லாம் இன்னும் 100% இணையமின்றி; அனுமதி புதியவை இல்லை; தமிழ்/ஆங்கிலம்.

**நிறுவல் குறிப்பு:** இந்தக் கோப்பு கைபேசியில் நிறுவிச் சோதிக்கப்படவில்லை. ஒலியையும் பஞ்சாங்க துடிப்பு அட்டையையும் உண்மையான சாதனத்தில் முயற்சித்துப் பார்க்கவும்.
