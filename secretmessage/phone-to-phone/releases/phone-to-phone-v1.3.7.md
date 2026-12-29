# Phone to Phone 1.3.7 — received files open, TV launcher, reliable update check

- Android 10 (API 29) or newer, version code 11. Existing Phone to Phone installations update in place with the same package and signing identity; Secret Message is released separately as 1.3.1.
- **Received photos, videos and files now open and share properly:** the missing FileProvider is declared, so tapping or sharing a received attachment hands the one file, read-only, to the app you picked — no broad storage permission.
- **Unanswered calls stop ringing:** the ring-deadline receiver is registered, so a call nobody answers ends its ring at the deadline instead of sounding indefinitely.
- **Android TV:** a Leanback launcher entry is added, so the app appears in standard TV launchers; plain-HTTP traffic is refused by the manifest.
- **Update check:** the once-a-day check now reads this app's entry in the official catalog on the owner's website instead of the unauthenticated GitHub API, so carrier-grade NAT rate limits and busy release pages can no longer hide a new version. It still only ever opens the release page in the browser; the app never downloads or installs an APK.
- **Smaller APK:** only ARM native libraries are included now; the unused x86/x86_64 WebRTC builds that never ran on phones or TVs are stripped.
- The encrypted message store also gains the crash-recovery read path and the locked, cached key shared with Secret Message 1.3.1.
- Build, unit tests, signing checks and emulator tests run in CI before publication. This exact APK was not installed on a physical phone for this release.

## தமிழ்

Android 10 (API 29) அல்லது அதற்கு மேல், பதிப்புக் குறியீடு 11. ஏற்கெனவே Phone to Phone நிறுவியிருப்பவர்கள் அதே தொகுப்பு மற்றும் கையொப்ப அடையாளத்துடன் இடத்தில் புதுப்பிக்கலாம்; Secret Message தனியாக 1.3.1 ஆக வெளியிடப்படுகிறது.

- **பெற்ற படங்கள், காணொளிகள் மற்றும் கோப்புகள் இப்போது சரியாகத் திறக்கும், பகிரும்:** காணாமல் இருந்த FileProvider அறிவிக்கப்பட்டுள்ளது; பெற்ற இணைப்பைத் தட்டினால் அந்த ஒரு கோப்பு, படிக்க மட்டும், நீங்கள் தேர்ந்த செயலியிடம் செல்லும் — பரந்த சேமிப்பு அனுமதி தேவையில்லை.
- **பதிலில்லா அழைப்புகள் ஒலிப்பதை நிறுத்தும்:** ஒலி-காலக்கெடு பெறுநர் பதிவு செய்யப்பட்டுள்ளது; யாரும் எடுக்காத அழைப்பு காலக்கெடுவில் ஒலிப்பதை நிறுத்தும்.
- **Android TV:** Leanback துவக்கி உள்ளீடு சேர்க்கப்பட்டுள்ளது; செயலி வழக்கமான TV துவக்கிகளில் தோன்றும். சாதாரண HTTP போக்குவரத்து மறுக்கப்படுகிறது.
- **புதுப்பிப்புச் சரிபார்ப்பு:** தினசரிச் சரிபார்ப்பு இனி கையொப்பமில்லா GitHub API-க்குப் பதிலாக உரிமையாளர் இணையதளத்தில் உள்ள அதிகாரப்பூர்வ பட்டியலில் இந்த செயலியின் உள்ளீட்டைப் படிக்கிறது; கேரியர் NAT வரம்புகளோ பிஸியான வெளியீட்டுப் பக்கங்களோ புதிய பதிப்பை மறைக்காது. இது எப்போதும் உலாவியில் வெளியீட்டுப் பக்கத்தைத் மட்டுமே திறக்கும்; செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது.
- **சிறிய APK:** ARM நேட்டிவ் நூலகங்கள் மட்டுமே உள்ளன; கைபேசிகளிலும் TV-களிலும் ஒருபோதும் இயங்காத x86/x86_64 WebRTC பதிப்புகள் நீக்கப்பட்டன.
- மறையாக்க சேமிப்பும் Secret Message 1.3.1 உடன் பகிரும் செயலிழப்பு-மீட்பு படிப்பு வழி மற்றும் பூட்டப்பட்ட, சேமிக்கப்பட்ட சாவியைப் பெறுகிறது.
- உருவாக்கம், அலகுச் சோதனைகள், கையொப்பச் சரிபார்ப்புகள் மற்றும் முன்மாதிரிச் சோதனைகள் வெளியீட்டிற்கு முன் CI-இல் இயங்கும். இந்தச் சரியான APK இந்த வெளியீட்டிற்காக உண்மையான கைபேசியில் நிறுவப்படவில்லை.
