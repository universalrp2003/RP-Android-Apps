# விலங்கு ஒலிகள் · Animal Sounds 0.23

Repairs the update notice, which never appeared in 0.21 and 0.22. This is the same APK file that was tested, not a rebuild.

- **The update notice works from this version on.** Since 0.21 the app asks the official website once a day, when it is opened, which version is published, and shows "Update available" when that version is newer. It asked a list that has no entry for Animal Sounds, so the question failed, and a failed question shows nothing. 0.23 asks the list that names this app.
- **0.21 and 0.22 cannot announce this version.** The fault is inside those versions. If you have one of them, install 0.23 once by hand from the official website or from Tamilan Store. From then on the app tells you about newer versions itself.
- What the notice does is unchanged: at most one read of public release data per day, and a button that opens the official website in your browser. The app downloads and installs nothing by itself. **Audio never leaves the phone.**
- **About → Our apps.** This list is shared by all RP Ideas apps and has changed since 0.22: Daily Collection and Smart File Manager were added; Expense Tracker and Tamil Podcast Player were taken out.
- Nothing else changed: listening, the models, the reference photos, Settings and the Guide are those of 0.22.
- Version 0.23 (version code 23). Signed with the same key as 0.17–0.22, so it installs over 0.22 in place and keeps the downloaded model and settings.

## What was tested

- The exact file passed 26 unit tests, lint, a check of its three permissions (microphone, internet, network state), of its package name and version, and of its signature.
- On an Android 15 emulator the published 0.22 was installed, opened and updated to this file without removing it; the app opened afterwards. Then 17 tests ran at twice the normal text size: the main screen, Settings, the Guide and About in Tamil and English, the bundled sound model, and the update list read from the official website with every check the app makes on it.
- This version was installed on a phone by the owner, one physical Android phone, on 15 December 2026. This file is the only build of 0.23 that exists; he did not report the checksum of what he installed. His three screenshots show the About page with "Version 0.23", the main screen with the species model "Ready ✓" while an identification is running, and the "Our apps" list. He wrote "All perfect".
- **Not tested:** the "Update available" card itself has not been seen, on the emulator or on a phone, because no version newer than 0.23 exists; it can first appear when 0.24 is published. Not reported from the phone: the result of an identification, whether 0.23 was installed over 0.22, the Tamil screens, what Play Protect said. Other phones and Android versions were not tried. This is not an independent security audit.
- Animal Sounds remains an experimental prototype: it guesses possible sound sources, the scores are uncalibrated, and it does not translate what an animal means.

SHA-256 of `Animal-Sounds-v0.23.apk`: `a253d85db35e4844ae1be5725f3c1237f279d372d9619dadfde4c3f3f16c86e6`

## தமிழ்

0.21, 0.22 ஆகியவற்றில் ஒருபோதும் தோன்றாத புதுப்பிப்பு அறிவிப்பைச் சரிசெய்கிறது. சோதிக்கப்பட்ட அதே APK கோப்புதான் இது; மறுபடி உருவாக்கப்படவில்லை.

- **இந்தப் பதிப்பிலிருந்து புதுப்பிப்பு அறிவிப்பு இயங்கும்.** 0.21 முதல், செயலி திறக்கப்படும் போது, நாளுக்கு ஒரு முறை, எந்தப் பதிப்பு வெளியிடப்பட்டுள்ளது என்று அதிகாரப்பூர்வ இணையதளத்திடம் கேட்கும்; அது புதியதாக இருந்தால் "புதுப்பிப்பு உள்ளது" என்று காட்டும். ஆனால் விலங்கு ஒலிகள் இடம்பெறாத ஒரு பட்டியலை அது கேட்டது; அதனால் அந்தக் கேள்வி தோல்வியடைந்தது; தோல்வியடைந்த கேள்வி எதையும் காட்டாது. 0.23 இந்தச் செயலி இடம்பெறும் பட்டியலைக் கேட்கிறது.
- **0.21, 0.22 ஆகியவற்றால் இந்தப் பதிப்பை அறிவிக்க முடியாது.** பிழை அந்தப் பதிப்புகளுக்குள்ளேயே உள்ளது. அவற்றில் ஒன்று உங்களிடம் இருந்தால், அதிகாரப்பூர்வ இணையதளத்திலிருந்தோ தமிழன் கடையிலிருந்தோ 0.23-ஐ ஒரு முறை நீங்களே நிறுவுங்கள். அதன் பின் புதிய பதிப்புகளைச் செயலியே சொல்லும்.
- அறிவிப்பு செய்வது மாறவில்லை: நாளுக்கு அதிகபட்சம் ஒரு முறை பொது வெளியீட்டுத் தகவலைப் படிக்கும்; ஒரு பொத்தான் அதிகாரப்பூர்வ இணையதளத்தை உங்கள் உலாவியில் திறக்கும். செயலி தானாக எதையும் பதிவிறக்காது, நிறுவாது. **ஒலி போனை விட்டு வெளியே போவதில்லை.**
- **பற்றி → எமது செயலிகள்.** இந்தப் பட்டியல் எல்லா RP Ideas செயலிகளுக்கும் பொதுவானது; 0.22-க்குப் பின் அது மாறியுள்ளது: Daily Collection, Smart File Manager சேர்க்கப்பட்டன; Expense Tracker, Tamil Podcast Player நீக்கப்பட்டன.
- வேறு எதுவும் மாறவில்லை: ஒலியைக் கேட்டு அறிதல், மாடல்கள், மாதிரிப் படங்கள், அமைப்புகள், வழிகாட்டி ஆகியவை 0.22-இல் இருந்தவையே.
- பதிப்பு 0.23 (version code 23). 0.17–0.22 உடன் அதே கையொப்ப விசை; 0.22 மீது நேரடியாக நிறுவலாம்; பதிவிறக்கிய மாடலும் அமைப்புகளும் அப்படியே இருக்கும்.

**என்ன சோதிக்கப்பட்டது**

- இதே கோப்பு 26 அலகுச் சோதனைகள், lint, அதன் மூன்று அனுமதிகள் (மைக்ரோஃபோன், இணையம், பிணைய நிலை), தொகுப்புப் பெயர், பதிப்பு, கையொப்பம் ஆகியவற்றின் சரிபார்ப்பில் தேறியது.
- ஆண்ட்ராய்டு 15 எமுலேட்டரில், வெளியிடப்பட்ட 0.22 நிறுவப்பட்டு, திறக்கப்பட்டு, நீக்கப்படாமல் இந்தக் கோப்பாகப் புதுப்பிக்கப்பட்டது; அதன் பின் செயலி திறந்தது. பிறகு இரு மடங்கு எழுத்தளவில் 17 சோதனைகள் நடந்தன: முதன்மைத் திரை, அமைப்புகள், வழிகாட்டி, பற்றி ஆகியவை தமிழிலும் ஆங்கிலத்திலும்; உள்ளமைந்த ஒலி மாடல்; அதிகாரப்பூர்வ இணையதளத்திலிருந்து படிக்கப்பட்ட புதுப்பிப்புப் பட்டியல், செயலி செய்யும் எல்லாச் சரிபார்ப்புகளுடனும்.
- உரிமையாளர் இந்தப் பதிப்பை 2026 டிசம்பர் 15 அன்று ஒரு ஆண்ட்ராய்டு போனில் (physical phone) நிறுவினார். அவருடைய மூன்று திரைப்பிடிப்புகளில், "Version 0.23" என்று காட்டும் பற்றி பக்கமும், ஓர் அடையாளம் காணல் நடந்துகொண்டிருக்கும் போது உயிரின மாடல் "Ready ✓" என்று காட்டும் முதன்மைத் திரையும், "Our apps" பட்டியலும் உள்ளன. "All perfect" என்று அவர் எழுதினார்.
- **சோதிக்கப்படவில்லை:** "புதுப்பிப்பு உள்ளது" அட்டை எமுலேட்டரிலும் போனிலும் இதுவரை காணப்படவில்லை; ஏனெனில் 0.23-ஐவிடப் புதிய பதிப்பு இல்லை; 0.24 வெளியிடப்படும் போதுதான் அது முதலில் தோன்ற முடியும். போனிலிருந்து தெரிவிக்கப்படாதவை: அடையாளம் காணலின் முடிவு, 0.23 ஆனது 0.22 மீது நிறுவப்பட்டதா, தமிழ்த் திரைகள், Play Protect என்ன சொன்னது. வேறு போன்களும் வேறு ஆண்ட்ராய்டு பதிப்புகளும் முயன்று பார்க்கப்படவில்லை. இது ஒரு சுயாதீனப் பாதுகாப்பு ஆய்வு அல்ல.
- விலங்கு ஒலிகள் இன்னும் ஒரு சோதனை முன்மாதிரியே: ஒலியின் சாத்தியமான மூலங்களை அது ஊகிக்கிறது; மதிப்பெண்கள் சரிசெய்யப்படாதவை; ஒரு விலங்கு என்ன சொல்ல வருகிறது என்பதை அது மொழிபெயர்ப்பதில்லை.

`Animal-Sounds-v0.23.apk` கோப்பின் SHA-256: `a253d85db35e4844ae1be5725f3c1237f279d372d9619dadfde4c3f3f16c86e6`
