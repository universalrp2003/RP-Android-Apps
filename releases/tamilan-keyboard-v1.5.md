# Tamilan Keyboard 1.5

- Typing key touch areas now fill the small spaces that previously existed between neighbouring key views. The overall row height is unchanged. This does not predict the intended key if a touch falls inside a neighbouring key; some visible gaps were already touchable.
- Known display issue: the About screen still says 1.4. Android App info and the APK identify this release as version 1.5 / code 15; the About label was not updated in the tested build.
- The owner reports that the 1.5 candidate is good and approved publication. The APK published is the exact signed candidate from run 46438669353; the installed phone's APK hash was not independently checked.
- Unit tests, release lint, same-signature in-place upgrade from public 1.4 (including saved appearance and word-spacing settings), key-edge touch tests, word-spacing, and navigation checks passed on Android 8.1 and Android 15 emulators. The Android 15 run also exercised landscape. This does not guarantee performance on every phone or eliminate all mistyping.
- Existing offline suggestions and optional word-spacing delay settings remain; no internet, microphone or contacts permission was added. The globe chooses another installed keyboard; voice features and privacy depend on that keyboard.
- Install as an update over the same-signed existing app; do not uninstall, as uninstalling can remove local settings.

## தமிழ்

- விசைகளுக்கு இடையில் தொடாமல் இருந்த சிறிய பகுதிகளும் இப்போது அருகிலுள்ள விசையின் தொடு பகுதியாக உள்ளன. விசைப்பலகையின் மொத்த வரி உயரம் மாற்றப்படவில்லை. பக்கத்து விசைக்குள் தொடும்போது நீங்கள் நினைத்த எழுத்தை இது ஊகிக்காது.
- இந்தச் சோதனைப் பதிப்பு நன்றாக இருப்பதாக உரிமையாளர் தெரிவித்து வெளியிட அனுமதித்தார். வெளியிடும் கோப்பு சோதித்த அதே கையொப்பமிட்ட APK; கைபேசியில் நிறுவிய கோப்பின் ஹாஷ் தனியாகச் சரிபார்க்கப்படவில்லை.
- Android 8.1 மற்றும் 15 முன்மாதிரிகளில் 1.4-லிருந்து புதுப்பிப்பு, விசை ஓரத் தொடுதல் மற்றும் தேர்ந்தெடுத்த தட்டச்சுச் சோதனைகள் தேர்ச்சி பெற்றன. பழைய செயலியை நீக்காமல் புதுப்பிக்கவும்.
