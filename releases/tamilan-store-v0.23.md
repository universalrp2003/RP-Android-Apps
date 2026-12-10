# Tamilan Store 0.23 — save APKs to Downloads, Android version on every card, 18-app catalog

## What changed

- **Download and save:** every app can now save its verified APK file to the phone's public Downloads folder. Android 10 and newer save directly with no prompt; Android 9 and below ask for the storage permission once.
- **Android versions shown:** every app card now shows the Android version that app supports, and the Store shows the current phone's Android version next to it, so compatibility is visible before installing.
- **Catalog:** the Store now lists the 18 regular apps. The archived Expense Tracker (செலவு கண்காணிப்பு) and Tamil Podcast Player (கதை சொல்லி) were removed from Store listings; their past releases remain on GitHub.
- **One permission added:** `WRITE_EXTERNAL_STORAGE`, used only to save to Downloads on Android 9 and below (declared with `maxSdkVersion 28`). Android 10 and newer need no storage permission for this feature.
- Same-key update in place over 0.22: install the new APK on top — update without uninstalling or clearing data; all Store preferences, saved downloads settings and app data stay, and no local data is lost.
- The exact 0.23 bytes were **not installed on a phone**. They passed the full JVM unit suite, release lint, signing, the badging check and the signed 0.22-to-0.23 same-key emulator upgrade test ([candidate run 48534392627](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48534392627): same UID, private file, language and motion preferences preserved) only; no physical-device test was run for these bytes.

## தமிழ்

- **பதிவிறக்கம் சேமி:** ஒவ்வொரு செயலியின் சரிபார்க்கப்பட்ட APK கோப்பையும் இப்போது கைப்பேசியின் பொது Download கோப்புறையில் சேமிக்கலாம். Android 10 மற்றும் அதற்கு மேல் எந்தக் கேள்வியும் இல்லாமல் நேரடியாகச் சேமிக்கின்றன; Android 9 மற்றும் அதற்குக் கீழ் ஒருமுறை மட்டும் சேமிப்பு அனுமதி கேட்கும்.
- **Android பதிப்புகள் தெரியும்:** ஒவ்வொரு செயலி அட்டையும் அச்செயலி ஆதரிக்கும் Android பதிப்பைக் காட்டுகிறது, நிறுவுவதற்கு முன் பொருத்தத்தன்மை தெரியும் வகையில் தற்போதைய கைப்பேசியின் Android பதிப்பையும் காட்டுகிறது.
- **பட்டியல்:** இப்போது 18 சாதாரண செயலிகள் பட்டியலிடப்படுகின்றன. ஆவணப்படுத்தப்பட்ட Expense Tracker (செலவு கண்காணிப்பு) மற்றும் Tamil Podcast Player (கதை சொல்லி) பட்டியல்களிலிருந்து நீக்கப்பட்டன; அவற்றின் முந்தைய வெளியீடுகள் GitHub-இல் தொடர்கின்றன.
- **ஒரே ஒரு அனுமதி சேர்க்கப்பட்டது:** `WRITE_EXTERNAL_STORAGE` — Android 9 மற்றும் அதற்குக் கீழ் Downloads-இல் சேமிப்பதற்கு மட்டும் (`maxSdkVersion 28` உடன்). Android 10 மற்றும் அதற்கு மேல் இந்த அம்சத்திற்கு சேமிப்பு அனுமதி தேவையில்லை.
- 0.22 மீது ஒரே கையொப்பத்தில் இடமாற்றம் இல்லாமல் புதுப்பிப்பு: புதிய APK-ஐ மேலே நிறுவவும், நிறுவலை நீக்க வேண்டாம் — Store விருப்பத்தேர்வுகள், சேமித்த பதிவிறக்க அமைப்புகள் மற்றும் செயலி தரவு அனைத்தும் தக்கவைக்கப்படுகின்றன.
- 0.23 இறுதிக் கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. முழு JVM unit test, release lint, கையொப்பம், badging மற்றும் 0.22-லிருந்து 0.23 கையொப்பமிட்ட emulator மேம்படுத்தல் சோதனை மட்டுமே கடந்தன; இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
