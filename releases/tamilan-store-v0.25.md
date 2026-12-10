# Tamilan Store 0.25 — bakes the published SMS Guard 1.1.20 digest into the bundled catalog

## What changed

- Store 0.24 shipped before the SMS Guard 1.1.20 digest was integrated, so its bundled catalog still carried a pre-publication placeholder: the live-catalog validation banner stayed up ("Online catalog rejected by validation · showing saved versions") and a SMS Guard download from 0.24 would have failed its hash check. Store 0.25 carries the exact published SMS Guard 1.1.20 digest (12,791,772 bytes, SHA-256 `79d81de9…`), so the live website catalog validates again, the banner is gone, and downloads pass their hash check.
- Everything else carries over unchanged: Save to Downloads for every verified APK (public Download folder via MediaStore; Android 10+ needs no prompt, Android 9 and below asks once), each app card shows its supported Android version next to the current phone's Android version, and the catalog lists the 18 regular apps after the two archived apps were delisted.
- Kept: same package `com.universalrp.tamilanstore`, same release signing identity, no new permissions beyond the single storage permission already added in 0.23.

## Update

- This is a normal same-key update over 0.24 (and over 0.22). Install the new APK on top; do not uninstall — update without uninstalling or clearing data: installed apps, private files, language choice and motion preferences are preserved, proven by the signed 0.22-to-0.25 same-key upgrade on an Android 15 emulator.
- The exact 0.25 bytes were **not installed on a phone**. They passed the full JVM unit suite, release lint, signing, badging, the catalog contract checks and the signed 0.22-to-0.25 same-key Android 15 emulator upgrade ([candidate run 48599892952](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48599892952): same UID, private file, language and motion preferences preserved) only; no physical-device test was run for these bytes.

## தமிழ்

- Store 0.24 வெளியிடப்பட்டது SMS Guard 1.1.20 செரிகுறி ஒருங்கிணைக்கப்படுவதற்கு முன்; எனவே அதன் உள்ளடக்கியப் பட்டியலில் வெளியீட்டுக்கு முந்தைய போலிச் செரிகுறி இருந்தது: இணையப் பட்டியல் சரிபார்ப்புப் பேனர் தொடர்ந்து காட்டப்பட்டது ("Online catalog rejected by validation · showing saved versions"), மேலும் 0.24-இலிருந்து SMS Guard பதிவிறக்கம் பொருந்தும் சோதனையில் தோல்வியுற்றிருக்கும். Store 0.25 வெளியிடப்பட்ட SMS Guard 1.1.20 சரியான செரிகுறியைக் (12,791,772 பைட்டுகள், SHA-256 `79d81de9…`) கொண்டுள்ளது; எனவே இணைய வலைத்தளப் பட்டியல் மீண்டும் சரிபார்க்கப்படுகிறது, பேனர் நீக்கப்படுகிறது, பதிவிறக்கங்கள் பொருந்தும் சோதனையைக் கடக்கின்றன.
- மற்ற அனைத்தும் மாறாமல் தொடர்கின்றன: ஒவ்வொரு சரிபார்க்கப்பட்ட APK-க்கும் Save to Downloads (Android 10+ கேள்வி கேட்காது, Android 9 மற்றும் அதற்குக் கீழே ஒருமுறை கேட்கும்), ஒவ்வொரு அட்டையிலும் கைபேசியின் Android பதிப்புக்கு அடுத்து ஆதரிக்கப்படும் Android பதிப்பு, இரண்டு ஆவணக்கப்பட்ட செயலிகள் பட்டியலிலிருந்து நீக்கப்பட்ட பிறகு18 செயலிகள் பட்டியல்.
- மாறாமல் இருப்பவை: அதே பேக்கேஜ் `com.universalrp.tamilanstore`, அதே வெளியீட்டுக் கையொப்ப அடையாளம், 0.23-இல் ஏற்கனவே சேர்க்கப்பட்ட ஒரே சேமிப்பு அனுமதியைத் தவிர புதிய அனுமதிகள் இல்லை.
- இது 0.24 (மேலும் 0.22) மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — update without uninstalling or clearing data: நிறுவிய செயலிகள், தனியார் கோப்புகள், மொழி தேர்வு மற்றும் இயக்க விருப்பங்கள் பாதுகாக்கப்படுகின்றன; Android 15 emulator-இல் கையொப்பமிடப்பட்ட 0.22-to-0.25 அதே-கை மேம்பாடு இதை நிரூபித்தது.
- 0.25 இறுதிக் கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. முழு JVM unit suite, release lint, கையொப்பம், badging, catalog contract சோதனைகள் மற்றும் emulator upgrade சோதனை மட்டுமே கடந்தன; இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
