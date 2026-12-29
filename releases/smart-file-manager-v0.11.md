# Smart File Manager 0.11

## English

With the biometric lock on, the app's screens are now protected from screenshots and Recent Apps previews (FLAG_SECURE), and extraction of archives stops safely — deleting the partial file — before storage can fill up, keeping a 64 MB free-space floor. The deprecated USE_FINGERPRINT permission was removed (USE_BIOMETRIC remains), the app now ships only for arm64-v8a and armeabi-v7a devices, and the website catalog now honestly marks it as not offline-only because of its local Wi-Fi transfer and release checks. All Wi-Fi server security, Trash, Archive and TV features are unchanged, and the About page now states the lock and extraction protections.

This 0.11 candidate has had no physical-device test and has not been installed on a phone yet; it was verified by unit tests and the repository gate only. Updates signed by the same key install without uninstalling or clearing data. If an older installation uses a different signing key, Android cannot update it in place; uninstalling may erase local data, so back up anything needed before considering migration.

## தமிழ்

பயோமெட்ரிக் பூட்டு இயக்கியிருந்தால், இச்செயலியின் திரைகள் இனி திரைப்படங்களிலிருந்தும் (screenshot) சமீபத்திய செயலிகள் முன்னோட்டத்திலிருந்தும் பாதுகாக்கப்படும் (FLAG_SECURE); காப்பகத்தைப் பிரித்தெடுக்கும்போது சேமிப்பு நிரம்புவதற்கு முன், பகுதியளவு எழுதப்பட்ட கோப்பை நீக்கி பாதுகாப்பாக நிறுத்தப்படும் (64 MB இடம் மீதமிருக்கும்). காலாவதியான USE_FINGERPRINT அனுமதி நீக்கப்பட்டது (USE_BIOMETRIC தொடரும்); செயலி இனி arm64-v8a மற்றும் armeabi-v7a சாதனங்களுக்கு மட்டுமே வெளியிடப்படும்; உள்ளூர் Wi-Fi பரிமாற்றம் மற்றும் பதிப்புச் சரிபார்ப்புகள் காரணமாக இணையதளப் பட்டியல் இதை "ஆஃப்லைன் மட்டும்" என்று தவறாகக் குறிக்காது. எல்லா Wi-Fi சேவையகப் பாதுகாப்பு, Trash, Archive மற்றும் TV அம்சங்களும் மாறாமல் உள்ளன; பற்றி (About) பக்கம் இனி இந்தப் பாதுகாப்புகளைக் குறிப்பிடும்.

இந்த 0.11 வெளியீட்டு முயற்சி கைபேசியில் சோதிக்கப்படவில்லை; சாதனச் சோதனை எதுவும் செய்யப்படவில்லை — யூனிட் சோதனைகள் மற்றும் களஞ்சியச் சரிபார்ப்பு மட்டுமே நடந்துள்ளது.

அதே விசையால் கையொப்பமிடப்பட்ட புதுப்பிப்புகள் நிறுவல் நீக்கமோ தரவு அழிப்போ இன்றி நிறுவப்படும். பழைய நிறுவல் வேறு விசையைப் பயன்படுத்தினால் Android இடத்திலேயே புதுப்பிக்க முடியாது; நிறுவல் நீக்கம் உள்ளூர் தரவை அழிக்கலாம், எனவே மாற்றுவதற்கு முன் தேவையானவற்றைக் காப்புப் பிரதி எடுக்கவும்.
