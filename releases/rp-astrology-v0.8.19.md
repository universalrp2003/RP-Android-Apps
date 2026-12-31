# RP Astrology 0.8.19 — ஆர்.பி. ஜோதிடம்

- **Sky View, BTR and KP Brain keep their state.** The Sky View's virtual time, place, speed, camera mode and play state live in `MainActivity` now, so opening Horoscope, Panchangam or Porutham and coming back changes nothing. Only **Now** / **இப்போது** resets them. BTR life events, the ±2/±5/±15/±30 minute scan range and the latest candidates are kept per chart while you switch tabs, and each saved profile stores its BTR events, reloaded when you reopen the chart.
- **Live 3D Sky, cleaner.** The procedural cloud layer and its toggle are gone; the top right shows only Compass · Theme · EN/த. The Moon disc draws its real lit limb from the Moon's phase, oriented toward the Sun, with faint earthshine on the dark side. The readout shows Paksha (வளர்பிறை / தேய்பிறை), Tithi and Illumination %.
- **Floating readout and quick-jump.** Above the dock, the Lagna line (Rasi, degree, Nakshatra-Pada) and the Moon line (Rasi, degree, Nakshatra-Pada, Paksha, Tithi, Illumination). One scrollable row of ten buttons, லக், சூ, சந், செ, பு, கு, சு, சனி, ரா, கே, turns the camera to that body (even below the horizon), with a pulsing gold ring and a detail card: Rasi and DMS, Nakshatra-Pada, the KP chain, altitude and compass direction, and the retrograde வ and combust அஸ்தமனம் badges.
- **Open the chart from the sky.** The Date · Time · Place sheet has `இந்த நேர ஜாதகம் காட்டு` / `Open Chart for This Time`, which opens the full KP Horoscope and KP Brain for that date, time and place.
- **KP Brain with 57 questions.** Ten bilingual categories (Marriage & Family; Career & Business; Wealth, Debt & Property; Children & Education; Travel & Foreign; Health & Recovery; Legal, Disputes & Competition; Spirituality & Life Path; Current Period & Transits; Timing & Practical Guidance), each scored by the existing 5-Gate, boundary and Moon Vimshottari windows. A search bar matches English and Tamil.
- **Palan with a takeaway.** Each domain adds a practical takeaway line and names the active Mahadasha and Antardasha lords in its timing, on screen and in the PDF.
- Still 100% offline, high-contrast in Light and Dark themes, bilingual Tamil/English.

**APK:** `RP-Astrology-v0.8.19.apk` · 12,287,674 bytes · SHA-256 `4b5dd11257694f716867be034485e9a6f449e7d72a0862a06195bb512f3bf788`

**Build and test:** CI ran the unit suite (new `KpBrainCatalogTest`, `ProfileBtrRoundTripTest` and `SkyFocusAndMoonTest`), release lint, the signed release build, the package, version and signer checks, and the signing-policy script, then published the APK it built. **Not installed on a phone**: no physical-device test of these exact bytes is recorded. The per-domain 5-Gate summary is not in the Palan text yet, because the prediction engine has no transit or active-dasha inputs; it is a follow-up.

## தமிழ்

- **வான் காட்சி, BTR, KP Brain நிலை மாறாது.** வான் காட்சியின் மெய்நிகர் நேரம், இடம், வேகம், கேமரா முறை, இயக்க நிலை இப்போது `MainActivity`-இல் உள்ளன; ஜாதகம், பஞ்சாங்கம், பொருத்தம் சென்று திரும்பினாலும் மாறாது. **இப்போது** தட்டினால் மட்டுமே மீட்டமையும். BTR நிகழ்வுகள், ±2/±5/±15/±30 நிமிட ஸ்கேன் வரம்பு, சமீபத்திய முடிவுகள் ஒவ்வொரு ஜாதகத்துக்கும் தாவல்கள் மாறினாலும் இருக்கும்; ஒவ்வொரு சேமித்த சுயவிவரமும் தன் BTR நிகழ்வுகளைச் சேமித்து, மீண்டும் திறக்கும்போது ஏற்றும்.
- **வான் காட்சி, தெளிவாக.** மேகப் படலமும் அதன் பொத்தானும் நீக்கப்பட்டன; மேல் வலதில் திசைகாட்டி · தீம் · EN/த மட்டும். சந்திர வட்டு சந்திரனின் நிலையிலிருந்து உண்மையான ஒளிப் பகுதியைக் காட்டுகிறது, சூரியனை நோக்கி; இருண்ட பகுதியில் மங்கிய பூமி ஒளி. வளர்பிறை / தேய்பிறை, திதி, ஒளி சதவீதம் காட்டப்படுகின்றன.
- **மிதக்கும் விவரம், விரைவுப் பட்டை.** கீழ்ப்பட்டைக்கு மேல்: லக்னம் வரி (ராசி, பாகை, நட்சத்திரம்-பாதம்) மற்றும் சந்திர வரி. லக், சூ, சந், செ, பு, கு, சு, சனி, ரா, கே என்ற பத்து பொத்தான்கள் ஒரே வரிசையில் கேமராவை அந்தக் கோளுக்குத் திருப்பும் (அடிவானத்துக்குக் கீழும்), துடிக்கும் தங்க வளையத்துடன், விவர அட்டையுடன்.
- **வானிலிருந்து ஜாதகம் திறக்க.** நாள் · நேரம் · இடம் தாளில் `இந்த நேர ஜாதகம் காட்டு` பொத்தான் அந்த தேதி, நேரம், இடத்துக்கான முழு KP ஜாதகத்தையும் KP Brain-ஐயும் திறக்கும்.
- **57 கேள்விகளுடன் KP Brain.** பத்து இருமொழி வகைகள், ஒவ்வொன்றும் ஏற்கெனவே உள்ள 5-கேட், எல்லை மற்றும் சந்திர விம்ஷோத்தரி சாளரங்களால் மதிப்பிடப்படுகிறது. தேடல் பெட்டி ஆங்கிலம் மற்றும் தமிழில் பொருத்தும்.
- **நடைமுறை ஆலோசனையுடன் பலன்.** ஒவ்வொரு பிரிவிலும் ஒரு நடைமுறை ஆலோசனை வரி; தற்போதைய மகாதசை மற்றும் அந்தரம் அதிபதிகள் காலப் பகுதியில், திரையிலும் PDF-இலும்.
- எல்லாம் இன்னும் 100% இணையமின்றி; ஒளி மற்றும் இருண்ட தீம்களில் உயர் மாறுபாடு; தமிழ்/ஆங்கிலம்.

**நிறுவல் குறிப்பு:** இந்தக் கோப்பு கைபேசியில் நிறுவிச் சோதிக்கப்படவில்லை; தொடர் ஒருங்கிணைப்பில் சோதனைத்தொகுப்பு, கையொப்பமிட்ட வெளியீட்டுக் கட்டுமானம் மற்றும் தொகுப்பு-பதிப்பு-கையொப்பச் சரிபார்ப்பு நடந்தன. நாள் · நேரம் · இடம் தாளின் நிறங்களையும் புதிய கேமரா விவரங்களையும் உண்மையான திரையில் நீங்களே பார்க்க வேண்டும்.
