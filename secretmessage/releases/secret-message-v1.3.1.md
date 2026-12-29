# Secret Message 1.3.1

A reliability and platform-correctness release on top of 1.3.0. Chat, calls, relay behaviour and message lifetimes are unchanged.

**Not independently security-reviewed.** No outside security expert has reviewed this app, and the mls-rs library has not had a full third-party audit. Do not rely on it where your safety depends on secrecy.

## What's new

- **Android TV:** the app now appears in standard Android TV launchers, on phones and televisions alike.
- **Incoming calls:** full-screen call permission is declared so an incoming call can surface over the lock screen on Android 14 and newer.
- **Encrypted store:** records are read back through the atomic-file recovery path, so a write interrupted by the phone dying leaves the previous complete copy readable instead of losing the conversation; the encryption key is now created and cached under a lock, so two parts of the app starting together can never mint two different keys.
- **Smaller and stricter:** the APK carries only ARM native libraries (the unused x86/WebRTC builds are stripped), and plain-HTTP traffic is refused by the manifest.
- Build, unit tests, signing checks and the Android 15 emulator smoke test run in CI before publication. This exact APK was not installed on a physical phone for this release.

Version 1.3.1 / code 9. Updates in place over 1.3.0 with the same package and signing identity.

## தமிழ்

# இரகசிய செய்தி (Secret Message) 1.3.1

1.3.0-இன் மேல் நம்பகத்தன்மை மற்றும் தளச் சரிப்படுத்தல் வெளியீடு. அரட்டை, அழைப்புகள், இடைநிலை நடத்தை மற்றும் செய்தி ஆயுள் மாறவில்லை.

**சுயாதீன பாதுகாப்பு ஆய்வு இல்லை.** இந்த செயலியை வெளிப்புற நிபுணர் ஆய்வு செய்யவில்லை; mls-rs நூலகத்திற்கும் முழு மூன்றாம் தரப்பு தணிக்கை இல்லை. இரகசியம் உங்கள் பாதுகாப்புக்கு முக்கியமான இடங்களில் இதை நம்ப வேண்டாம்.

## புதியவை

- **Android TV:** செயலி இப்போது வழக்கமான Android TV துவக்கிகளிலும் தோன்றும்.
- **வரும் அழைப்புகள்:** Android 14 மற்றும் அதற்கு மேற்பட்டவற்றில் பூட்டுத் திரையின் மேல் அழைப்பு தோன்ற முழுத்திரை அனுமதி அறிவிக்கப்பட்டுள்ளது.
- **மறையாக்க சேமிப்பு:** பதிவுகள் அணு-கோப்பு மீட்பு வழியே படிக்கப்படுகின்றன; எழுத்து நடுவில் போன் அணைந்தால் முந்தைய முழு நகல் படிக்கக்கூடியதாக இருக்கும். மறையாக்கச் சாவி இப்போது பூட்டின் கீழ் உருவாக்கப்பட்டு சேமிக்கப்படுகிறது; செயலியின் இரு பகுதிகள் ஒரே நேரம் தொடங்கினாலும் வெவ்வேறு சாவிகள் உருவாகாது.
- **சிறியதும் கண்டிப்பானதும்:** APK-இல் ARM நேட்டிவ் நூலகங்கள் மட்டுமே உள்ளன (பயன்படாத x86/WebRTC பதிப்புகள் நீக்கப்பட்டன); சாதாரண HTTP போக்குவரத்து மறுக்கப்படுகிறது.
- உருவாக்கம், அலகுச் சோதனைகள், கையொப்பச் சரிபார்ப்புகள் மற்றும் Android 15 முன்மாதிரிச் சோதனை வெளியீட்டிற்கு முன் CI-இல் இயங்கும். இந்தச் சரியான APK இந்த வெளியீட்டிற்காக உண்மையான கைபேசியில் நிறுவப்படவில்லை.

பதிப்பு 1.3.1 / குறியீடு 9. அதே தொகுப்பு மற்றும் கையொப்ப அடையாளத்துடன் 1.3.0 மீது இடத்தில் புதுப்பிக்கும்.
