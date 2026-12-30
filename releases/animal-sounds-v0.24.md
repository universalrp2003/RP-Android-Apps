# விலங்கு ஒலிகள் · Animal Sounds 0.24

Audit fixes plus the first offline bioacoustics upgrades. Results and model downloads survive leaving the app; partial model installs can be removed; the APK is much smaller; common Tamil Nadu/Indian species get Tamil names and a region filter; every recording gets an honest acoustic call-pattern hint and a live sound picture.

- **Backgrounding no longer destroys your work.** Opening a photo credit link, tapping "Search images online", or locking the screen during the ~79 MB BirdNET+ V3 download used to wipe every result and cancel the download. Now only an active recording or replay stops; guesses, photos and downloads survive until the app itself closes (when the recording is erased).
- **Partial model installs can be removed.** If only the model file or only the label list arrived, Settings → Remove v3 files is available and clears the leftover guesses and photos.
- **Smaller APK: 21,660,956 bytes** (0.23 was 52,813,729). The release build no longer packages x86/x86_64 native libraries; it carries ARM libraries only (`arm64-v8a`, `armeabi-v7a`), which covers Android phones. The debug build is unchanged for emulators.
- **Tamil species names + Region filter (Settings).** A bundled offline dictionary of 208 common Tamil Nadu / Indian birds, mammals, amphibians, reptiles and insects shows Tamil names automatically in Tamil. The manual filter — All global (11,709), India, or Tamil Nadu & South India — adds a region badge to matching species, a caveat for guesses outside the bundled list, and an optional switch to hide non-regional guesses. No location is ever used; the choice is saved only on this phone.
- **Call Pattern & Possible Context.** Below the results, a short bilingual hint describes the sound's shape only — pitch band, tonal-vs-harsh texture, sustained-vs-repeated rhythm, plus the basic model's sound class when there is one. It is framed strictly as an acoustic clue, never as what the animal meant or felt.
- **Live sound picture.** While listening, a scrolling spectrogram (time × pitch) draws from the microphone chunks in memory and stays frozen on the recording afterwards. Nothing is written to disk.
- The Wikipedia/Wikimedia `User-Agent` now carries the real version (`AnimalSounds/0.24`). The live catalogs now honestly mark this app **not** offline-only: it declares INTERNET, loads reference photos, downloads the V3 model and checks daily for update notices.
- Version 0.24 (version code 24). Signed with the same key as 0.17–0.23, so it installs over 0.23 in place and keeps the downloaded model and settings. **Audio never leaves the phone.**

## What was tested

- The exact file is the signed candidate from run 52726923185: 38 unit tests (12 new: dictionary parsing/lookup/regions, acoustic analyzer on synthetic tones, noise bursts and silence), lint, package/version/permission/signer checks, and release assembly all passed in CI.
- On an Android 15 emulator (x86_64): the published 0.23 was installed and opened, the 0.24 candidate was installed and opened, and 17 instrumented tests ran at twice the text size (screens in Tamil and English, bundled model, update feed). Because the release APK is ARM-only it cannot install on this emulator, so the emulator checks used the debug build of the same source; the signed release APK itself was verified by badging and signature checks.
- **Not tested:** this version has not been tested on a physical phone; the in-place update from 0.23 to 0.24 was not emulator-tested for the reason above (same package, same signer and a higher version code make the upgrade path itself straightforward); the Region filter, call-pattern hint and spectrogram were verified by unit tests and emulator screens, not by listening sessions with real animals. Not seen anywhere yet: the "Update available" card announcing 0.24. This is not an independent security audit.
- Animal Sounds remains an experimental prototype: it guesses possible sound sources, the scores are uncalibrated, and it does not translate what an animal means.

SHA-256 of `Animal-Sounds-v0.24.apk`: `baa7d308be10303fda8b15cc53770d1a07ccfd3102e67b8a64441553bf3caf1a`

## தமிழ்

தணிக்கைத் திருத்தங்களும் முதல் இணையமில்லா உயிரொலி மேம்பாடுகளும். செயலியை விட்டு வெளியேறினாலும் முடிவுகளும் மாடல் பதிவிறக்கங்களும் காப்பாற்றப்படும்; பாதி நிறுவல்களை நீக்கலாம்; APK பல மடங்கு சிறிதாகும்; பொதுவான தமிழ்நாடு/இந்திய இனங்களுக்குத் தமிழ்ப் பெயர்களும் பகுதி வடிப்பானும்; ஒவ்வொரு பதிவுக்கும் நேர்மையான ஒலி அமைப்புக் குறிப்பும் நேரலை ஒலிப் படமும்.

- **பின்னணிக்குச் செல்வது உங்கள் வேலையை அழிக்காது.** பட நன்றி இணைப்பைத் திறப்பது, "இணையத்தில் படங்களைத் தேடு" தட்டுவது, அல்லது ~79 MB BirdNET+ V3 பதிவிறக்கத்தின் போது திரையைப் பூட்டுவது எல்லா முடிவுகளையும் அழித்து, பதிவிறக்கத்தையும் ரத்து செய்தது. இனி செயலில் உள்ள பதிவோ மீள்கேட்போ மட்டுமே நிற்கும்; ஊகங்கள், படங்கள், பதிவிறக்கங்கள் செயலி முழுதும் மூடும் வரை (அப்போது பதிவு அழிக்கப்படும்) தங்கும்.
- **பாதி மாடல் நிறுவல்களை நீக்கலாம்.** மாடல் கோப்போ பெயர் பட்டியலோ மட்டும் வந்திருந்தால், அமைப்புகள் → புதிய மாடல் கோப்புகளை நீக்கு கிடைக்கும்; மீதமுள்ள ஊகங்களும் படங்களும் அழிக்கப்படும்.
- **சிறிய APK: 21,660,956 பைட்டுகள்** (0.23 இல் 52,813,729). வெளியீட்டுப் பதிப்பு இனி x86/x86_64 உள்ளூர் நூலகங்களைச் சேர்க்காது; ARM நூலகங்கள் மட்டும் (`arm64-v8a`, `armeabi-v7a`) — ஆண்ட்ராய்டு போன்களுக்குப் போதும். பிழைத்திருத்தப் பதிப்பு மாறாது.
- **தமிழ் இனப் பெயர்கள் + பகுதி வடிப்பான் (அமைப்புகள்).** 208 பொதுவான தமிழ்நாடு/இந்தியப் பறவைகள், பாலூட்டிகள், நீர்நில வாழ்வன, ஊர்வன, பூச்சிகளின் உள்ளிணையமில்லா அகராதி தமிழில் தானாகவே தமிழ்ப் பெயர்களைக் காட்டும். கைமுறை வடிப்பான் — உலகளாவிய அனைத்தும் (11,709), இந்தியா, அல்லது தமிழ்நாடு மற்றும் தென்னிந்தியா — பொருந்தும் இனங்களுக்குப் பகுதிக் குறியையும், பட்டியலுக்கு வெளியேயுள்ள ஊகங்களுக்கு எச்சரிக்கையையும், விருப்பத்தேர்வாகப் பகுதிக்கு வெளியேயுள்ள ஊகங்களை மறைக்கும் மாற்றியையும் தரும். இடம் ஒருபோதும் பயன்படுத்தப்படாது; தேர்வு இந்தப் போனிலேயே சேமிக்கப்படும்.
- **ஒலி அமைப்பு & சாத்தியமான சூழல்.** முடிவுகளுக்குக் கீழே, ஒலியின் வடிவத்தை மட்டும் விவரிக்கும் குறுகிய இருமொழிக் குறிப்பு — சுருதிப் பிரிவு, ஒலித் தன்மை/கரகரப்பு, தொடர்ச்சி/மீண்டும் மீண்டும் வருகை, மற்றும் இருந்தால் அடிப்படை மாடலின் ஒலி வகை. இது ஒலிக் குறிப்பாக மட்டுமே; விலங்கு என்ன சொல்ல வருகிறது என்பதாக அல்ல.
- **நேரலை ஒலிப் படம்.** கேட்கும்போது, நகரும் நிறமாலைப் (நேரம் × சுருதி) நினைவகத்தில் உள்ள மைக்ரோஃபோன் துண்டுகளிலிருந்து வரைபடம் வரைந்து, பின் பதிவின் மீது உறைந்து நிற்கும். வட்டில் எதுவும் எழுதப்படாது.
- Wikipedia/Wikimedia `User-Agent` இனி உண்மையான பதிப்பைக் (`AnimalSounds/0.24`) காட்டும். நேரலைப் பட்டியல்கள் இந்தச் செயலியை **இணையமில்லாச் செயலி அல்ல** என நேர்மையாகக் குறிக்கும்: இது INTERNET அறிவிக்கும், மாதிரிப் படங்களை ஏற்றும், V3 மாடலைப் பதிவிறக்கும், தினசரி புதுப்பிப்புச் சரிபார்ப்பும் செய்யும்.
- பதிப்பு 0.24 (version code 24). 0.17–0.23 உடன் அதே கையொப்ப விசை; 0.23 மீது நேரடியாக நிறுவலாம்; பதிவிறக்கிய மாடலும் அமைப்புகளும் அப்படியே இருக்கும். **ஒலி போனை விட்டு வெளியே போவதில்லை.**

**என்ன சோதிக்கப்பட்டது**

- இதே கோப்பு ஓட்டம் 52726923185 இன் கையொப்பமிட்ட வேட்பாளர்: 38 அலகுச் சோதனைகள் (12 புதியவை: அகராதிப் பகுப்பு/தேடல்/பகுதிகள், செயற்கை ஒலிகளில் ஒலி ஆய்வி), lint, தொகுப்பு/பதிப்பு/அனுமதிகள்/கையொப்பச் சரிபார்ப்புகள், வெளியீட்டுச் சேர்ப்பு ஆகியவை CI-யில் தேறின.
- ஆண்ட்ராய்டு 15 மெய்நிகரில் (x86_64): வெளியிடப்பட்ட 0.23 நிறுவித் திறக்கப்பட்டது, 0.24 வேட்பாளர் நிறுவித் திறக்கப்பட்டது, இரு மடங்கு எழுத்தளவில் 17 கருவிச் சோதனைகள் ஓடின (தமிழ்/ஆங்கிலத் திரைகள், உள்ளமைந்த மாடல், புதுப்பிப்பு ஊட்டம்). வெளியீட்டு APK ARM-மட்டும் என்பதால் இந்த மெய்நிகரில் நிறுவ முடியாது; எனவே மெய்நிகர்ச் சோதனைகள் அதே மூலத்தின் பிழைத்திருத்தப் பதிப்பில் ஓடின; கையொப்பமிட்ட வெளியீட்டு APK badging மற்றும் கையொப்பச் சரிபார்ப்புகளால் உறுதி செய்யப்பட்டது.
- **சோதிக்கப்படவில்லை:** இந்தப் பதிப்பு உண்மையான போனில் சோதிக்கப்படவில்லை; மேலே காரணத்தால் 0.23 → 0.24 இடத்திலேயே புதுப்பிப்பு மெய்நிகரில் சோதிக்கப்படவில்லை (ஒரே தொகுப்பு, ஒரே கையொப்பம், உயர் version code என்பதால் புதுப்பிப்புப் பாதை நேரடியானது); பகுதி வடிப்பானும் ஒலி அமைப்புக் குறிப்பும் ஒலிப் படமும் அலகுச் சோதனைகள் மற்றும் மெய்நிகர்த் திரைகளால் உறுதி செய்யப்பட்டன, உண்மை விலங்குகளுடன் கேட்கும் அமர்வுகளால் அல்ல. 0.24-ஐ அறிவிக்கும் "புதுப்பிப்பு உள்ளது" அட்டை எங்கும் இன்னும் காணப்படவில்லை. இது சுயாதீனப் பாதுகாப்பு ஆய்வு அல்ல.
- விலங்கு ஒலிகள் இன்னும் ஒரு சோதனை முன்மாதிரியே: ஒலியின் சாத்தியமான மூலங்களை அது ஊகிக்கிறது; மதிப்பெண்கள் சரிசெய்யப்படாதவை; விலங்கு என்ன சொல்ல வருகிறது என்பதை அது மொழிபெயர்ப்பதில்லை.

`Animal-Sounds-v0.24.apk` கோப்பின் SHA-256: `baa7d308be10303fda8b15cc53770d1a07ccfd3102e67b8a64441553bf3caf1a`
