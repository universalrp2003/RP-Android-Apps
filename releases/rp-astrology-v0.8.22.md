# RP Astrology 0.8.22 — ஆர்.பி. ஜோதிடம்

- **Pre-1900 birth dates.** Every date picker accepts years 1800–2150, so historical charts such as Einstein (1879), Vivekananda (1863) and Gandhi (1869) open without a crash. Out-of-range dates are clamped before they reach the picker.
- **Famous Charts, read-only.** Ten public reference charts (Einstein, Obama, Jobs, Queen Elizabeth II, Diana, Muhammad Ali, Bill Gates, Indira Gandhi, Vivekananda, Gandhi), each with a source badge and three dated milestones. Opening one calculates it and shows the Read-Only Reference badge. Edit, Save and Delete are hidden, and your own birth form is kept as you left it.
- **Verify Real Milestones.** On a famous chart, each milestone date shows the Vimshottari Dasha–Bhukti–Antara running that day and the KP houses those lords signify. These are calculated readings, not certain predictions.
- **Find Best Wedding Dates (Porutham).** On a Good or Moderate match, the finder ranks the best 06:00–12:00 windows in the next 3, 6 or 12 months and shows the top 10. It rejects Chandrashtamam and bad Tarabalam for either partner, and skips Rikta tithis, Amavasya, Tuesday, Saturday, Rahu Kalam, Yamagandam and Kuligai. Tamil-months-only is on by default and skips Aadi, Purattasi, Margazhi and Panguni.
- **Edit a saved profile in place.** The ✏️ button on a saved profile or on the chart header reopens the birth form pre-filled and updates the profile without making a copy. BTR events stay attached.
- **Save Rectified Time.** The top BTR candidate can be written straight to the saved profile.
- **Sky View sound removed.** The 🔊 / 🔇 button and all sound code are gone. Conjunction and eclipse tests remain as `SkyConjunctionTest`.
- **PDF fixes.** Tamil file names keep their vowel signs and pulli. Panchangam and Hora dates use English month names, the prediction takeaway label is no longer doubled, and the Rahu/Ketu planet column uses short names so it stays inside the page margin.
- Still 100% offline, zero new permissions, zero new dependencies, bilingual Tamil/English. Famous charts are reference data only and are not verified against the subjects' own records.

## English summary

Same features as above, in English. Famous charts use public birth data and are labelled read-only reference charts. Milestone checks are offline calculations and carry the same disclaimer as the rest of the app.

## தமிழ்

- **1900-க்கு முந்தைய பிறந்த தேதிகள்.** எல்லா தேதித் தேர்வியும் 1800–2150 ஆண்டுகளை ஏற்கிறது. ஐன்ஸ்டீன் (1879), விவேகானந்தர் (1863), காந்தி (1869) ஜாதகங்கள் செயலிழக்காமல் திறக்கும்.
- **பிரபல ஜாதகங்கள், படிக்க மட்டும்.** பத்து பொது குறிப்பு ஜாதகங்கள்; ஒவ்வொன்றிலும் மூலக் குறிப்பு ஆதாரம் மற்றும் மூன்று தேதியிட்ட மைல்கற்கள். திறந்தால் படிக்க மட்டும் குறி தோன்றும். திருத்து, சேமி, நீக்கு மறைக்கப்படும்; உங்கள் சொந்த பிறப்பு படிவம் மாறாது.
- **வரலாற்று சரிபார்ப்பு.** ஒவ்வொரு மைல்கல் நாளிலும் இயங்கிய விம்சோத்தரி தசை–புக்தி–அந்தரம் மற்றும் KP பாவங்கள். இவை கணக்கீட்டு வெளிப்பாடுகள், உறுதியான கணிப்புகள் அல்ல.
- **திருமண முகூர்த்தம் தேடு (பொருத்தம்).** நல்ல அல்லது மிதமான பொருத்தத்தில், அடுத்த 3, 6 அல்லது 12 மாதங்களில் காலை 06:00–12:00 சிறந்த நேரங்களை முதல் 10 வரை காட்டும். சந்திராஷ்டமம், மோசமான தாரபலம், ரிக்த திதிகள், அமாவாசை, செவ்வாய், சனி, ராகு காலம், எமகண்டம், குளிகை தவிர்க்கப்படும். தமிழ் மாதங்கள் மட்டும் இயல்பாக இயக்கத்தில்; ஆடி, புரட்டாசி, மார்கழி, பங்குனி தவிர்க்கப்படும்.
- **சுயவிவரத்தை நேரடியாகத் திருத்தவும்.** சேமித்த சுயவிவரம் அல்லது ஜாதக தலைப்பில் ✏️ — படிவம் நிரப்பப்பட்டு, அதே சுயவிவரம் புதுப்பிக்கப்படும்; BTR நிகழ்வுகள் இணைந்திருக்கும்.
- **சரிசெய்த நேரத்தை சேமி.** BTR இல் முதல் பரிந்துரைத்த நேரத்தை சுயவிவரத்தில் நேரடியாக சேமிக்கலாம்.
- **வான் ஒலி நீக்கம்.** 🔊 / 🔇 பொத்தானும் அனைத்து ஒலிக் குறியீடும் நீக்கப்பட்டன.
- **PDF திருத்தங்கள்.** தமிழ் கோப்புப் பெயர்களில் உயிர்மெய் குறிகளும் புள்ளி (்) உம் இருக்கும். பஞ்சாங்கத் தேதிகள் ஆங்கில மாதப் பெயர்களுடன்; ஆலோசனை லேபிள் இரட்டிப்பாகாது; ராகு/கேது கிரக பட்டியல் பக்க எல்லைக்குள் அடங்கும்.
- இன்னும் 100% இணையமின்றி; புதிய அனுமதி இல்லை; புதிய சார்புகள் இல்லை; தமிழ்/ஆங்கிலம்.
