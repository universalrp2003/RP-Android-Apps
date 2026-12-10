# System App Disabler 0.5.5

- App rows can now show observed running-process state, including package subprocesses. When Android does not expose a reliable suspension state, the app reports it as unknown instead of implying a false zero or certainty.
- Adds a read-only, daily foreground check of the official release catalog. If a newer version is listed, the app offers to open the official website in a browser; it does not download or install APKs.
- The exact signed candidate passed CI unit tests and lint. This candidate was not installed on a physical phone or TV, and this release run did not perform a real-device or emulator test. The owner authorized publication; that is not a device-compatibility or safety certification.
- System apps can be essential. Change one package at a time, keep independent backups, and do not assume that disabling or recovery will work on every device. Do not bypass Android security prompts.

## தமிழ்

- செயலியின் வரிசையில் Android கண்டறிந்த இயங்கும் செயல்முறை நிலை காட்டப்படலாம். இடைநிறுத்த நிலையை உறுதியாக அறிய முடியாவிட்டால், தவறான எண்ணையோ உறுதியையோ காட்டாமல் தெரியவில்லை என்று குறிப்பிடும்.
- அதிகாரப்பூர்வ வெளியீட்டுப் பட்டியலை தினமும், செயலியைத் திறக்கும் போது மட்டும் படித்து சரிபார்க்கும் வசதி சேர்க்கப்பட்டுள்ளது. புதிய பதிப்பு இருந்தால் உலாவியில் அதிகாரப்பூர்வ இணையதளத்தைத் திறக்கலாம்; இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது.
- துல்லியமான கையொப்பமிட்ட candidate CI unit test மற்றும் lint சோதனைகளில் தேர்ச்சி பெற்றது. இந்தப் பதிப்பு உண்மையான கைப்பேசி அல்லது தொலைக்காட்சியில் நிறுவிச் சோதிக்கப்படவில்லை; emulator சோதனையும் இந்த வெளியீட்டில் செய்யப்படவில்லை. உரிமையாளர் வெளியிட அனுமதி அளித்துள்ளார்; இது சாதன இணக்கத்தன்மை அல்லது பாதுகாப்புச் சான்று அல்ல.
- system செயலிகள் சாதனத்துக்கு அத்தியாவசியமாக இருக்கலாம். ஒரு நேரத்தில் ஒரு செயலியை மட்டும் மாற்றி, தனியாகக் காப்புப் பிரதி வைத்திருங்கள். முடக்குவது அல்லது மீட்டெடுப்பது எல்லா சாதனங்களிலும் இயங்கும் என உறுதி இல்லை. Android பாதுகாப்பு எச்சரிக்கைகளை மீற வேண்டாம்.
