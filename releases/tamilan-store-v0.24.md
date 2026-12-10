> **Superseded by Store 0.25** — this build's bundled catalog still carried a pre-publication SMS Guard placeholder, so the live-catalog validation banner is not cleared by 0.24. Update to Store 0.25.

# Tamilan Store 0.24 — corrected bundled SMS Guard digest so the live catalog validates again

## What changed

- The bundled catalog inside Store 0.23 shipped a placeholder SHA-256 and size for SMS Guard 1.1.19 (it was built from the marker commit, before the real published digest was integrated). Because a version cannot silently carry different content, the store's validation rejected the live website catalog and showed "Online catalog rejected by validation · showing saved versions", and a SMS Guard download from that build would have failed its hash check. Store 0.24 was built before the SMS Guard 1.1.20 digest was published, so its bundled catalog still holds a pre-publication placeholder: 0.24 alone does NOT clear the banner. Store 0.25 supersedes it with the published digest baked in — update to 0.25.
- Everything from 0.23 carries over unchanged: Save to Downloads for every verified APK (public Download folder via MediaStore; Android 10+ needs no prompt, Android 9 and below asks once), each app card shows its supported Android version next to the current phone's Android version, and the catalog lists the 18 regular apps after the two archived apps were delisted.
- Kept: same package `com.universalrp.tamilanstore`, same release signing identity, no new permissions beyond the single storage permission already added in 0.23.

## Update

- This is a normal same-key update over 0.23 (and over 0.22). Install the new APK on top; do not uninstall — update without uninstalling or clearing data: installed apps, private files, language choice and motion preferences are preserved, proven by the signed 0.22-to-0.24 same-key upgrade on an Android 15 emulator.
- The exact 0.24 bytes were **not installed on a phone**. They passed the full JVM unit suite, release lint, signing, badging, the catalog contract checks and the signed 0.22-to-0.24 same-key Android 15 emulator upgrade ([candidate run 48578383861](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48578383861): same UID, private file, language and motion preferences preserved) only; no physical-device test was run for these bytes.

## தமிழ்

- Store 0.23-இல் உள்ளடக்கிய பட்டியல் SMS Guard 1.1.19-க்கு ஒரு போலி SHA-256 மற்றும் அளவைக் கொண்டிருந்தது (வெளியீட்டுக் குறியீட்டிலிருந்து இது உருவாக்கப்பட்டது, உண்மையான செரிகுறிக் கோப்பு சேர்க்கப்படுவதற்கு முன்). ஒரே பதிப்பு வெவ்வேறு உள்ளடக்கத்தை எப்போதும் கொள்ள முடியாது என்பதால், செயலியின் சரிபார்ப்பு இணையப் பட்டியலை நிராகரித்து "Online catalog rejected by validation" எனக் காட்டியது, மேலும் SMS Guard பதிவிறக்கம் பொருந்தும் சோதனையில் தோல்வியுற்றிருக்கும். Store 0.24 SMS Guard 1.1.20 செரிகுறி வெளியிடுவதற்கு முன் உருவாக்கப்பட்டதால் அதன் உள்ளடக்கியப் பட்டியலில் இன்னும் போலிச் செரிகுறி உள்ளது: 0.24 மட்டும் பேனரை நீக்காது. Store 0.25 வெளியிடப்பட்ட செரிகுறியுடன் வருகிறது — 0.25-க்குப் புதுப்பிக்கவும்.
- 0.23-இல் இருந்த அனைத்தும் மாறாமல் தொடர்கின்றன: ஒவ்வொரு சரிபார்க்கப்பட்ட APK-க்கும் Save to Downloads (Android 10+ கேள்வி கேட்காது, Android 9 மற்றும் அதற்குக் கீழே ஒருமுறை கேட்கும்), ஒவ்வொரு அட்டையிலும் கைபேசியின் Android பதிப்புக்கு அடுத்து ஆதரிக்கப்படும் Android பதிப்பு, மேலும் 18 செயலிகள் பட்டியல்.
- மாறாமல் இருப்பவை: அதே பேக்கேஜ் `com.universalrp.tamilanstore`, அதே வெளியீட்டுக் கையொப்ப அடையாளம், 0.23-இல் ஏற்கனவே சேர்க்கப்பட்ட ஒரே சேமிப்பு அனுமதியைத் தவிர புதிய அனுமதிகள் இல்லை.
- இது 0.23 (மேலும் 0.22) மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: நிறுவிய செயலிகள், தனியார் கோப்புகள், மொழி தேர்வு மற்றும் இயக்க விருப்பங்கள் பாதுகாக்கப்படுகின்றன.
- 0.24 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. முழு JVM unit suite, release lint, கையொப்பம், badging, catalog contract சோதனைகள் மற்றும் emulator upgrade சோதனை மட்டுமே கடந்தன; இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
