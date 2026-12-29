# Smart Gallery 0.12

## English

While vault media is unlocked, screenshots and Recent Apps previews are now blocked (FLAG_SECURE), so decrypted private photos cannot leak through the system UI. The Tamil vault notice now matches the English text exactly. Target-size JPEG exports recycle intermediate scaled bitmaps instead of leaking them, and offline text recognition downscales very large photos to at most 1800 px and answers disallowed WebView requests with an explicit 403 instead of an empty response. The app stays 100% offline (no INTERNET permission) with Vault, Media3 and OCR features intact, and now ships only for arm64-v8a and armeabi-v7a devices. The About page now also states the vault screenshot protection.

This 0.12 candidate has had no physical-device test and has not been installed on a phone yet; it was verified by unit tests, the Android 15 emulator suite in CI and the repository gate only. Updates signed by the same key install without uninstalling or clearing data. If an older installation uses a different signing key, Android cannot update it in place; uninstalling may erase local data, so back up anything needed before considering migration.

## தமிழ்

வால்ட் ஊடகம் திறந்திருக்கும்போது, திரைப்படங்களும் (screenshot) சமீபத்திய செயலிகள் முன்னோட்டமும் இனி தடுக்கப்படும் (FLAG_SECURE), எனவே மறையாக்கம் நீக்கப்பட்ட தனியார் படங்கள் கணினி இடைமுகம் வழியாகக் கசியாது. தமிழ் வால்ட் அறிவிப்பு இனி ஆங்கில உரையுடன் சரியாகப் பொருந்தும். இலக்கு அளவு JPEG ஏற்றுமதி இடைநிலைப் படங்களை நினைவகத்தில் விட்டுச் செல்லாமல் விடுவிக்கும்; ஆஃப்லைன் உரை அறிதல் மிகப் பெரிய படங்களை அதிகபட்சம் 1800 px ஆகச் சுருக்கி, அனுமதிக்கப்படாத WebView கோரிக்கைகளுக்கு வெற்றுப் பதிலுக்குப் பதிலாகத் தெளிவான 403 பதிலைத் தரும். செயலி தொடர்ந்து 100% ஆஃப்லைன் (INTERNET அனுமதி இல்லை), Vault/Media3/OCR அம்சங்கள் அப்படியே உள்ளன, arm64-v8a மற்றும் armeabi-v7a சாதனங்களுக்கு மட்டுமே வெளியிடப்படும். பற்றி (About) பக்கம் இனி வால்ட் திரைப்படப் பாதுகாப்பையும் குறிப்பிடும்.

இந்த 0.12 வெளியீட்டு முயற்சி கைபேசியில் சோதிக்கப்படவில்லை; சாதனச் சோதனை எதுவும் செய்யப்படவில்லை — யூனிட் சோதனைகள், CI Android 15 முன்மாதிரித் தொகுப்பு மற்றும் களஞ்சியச் சரிபார்ப்பு மட்டுமே நடந்துள்ளது.

அதே விசையால் கையொப்பமிடப்பட்ட புதுப்பிப்புகள் நிறுவல் நீக்கமோ தரவு அழிப்போ இன்றி நிறுவப்படும். பழைய நிறுவல் வேறு விசையைப் பயன்படுத்தினால் Android இடத்திலேயே புதுப்பிக்க முடியாது; நிறுவல் நீக்கம் உள்ளூர் தரவை அழிக்கலாம், எனவே மாற்றுவதற்கு முன் தேவையானவற்றைக் காப்புப் பிரதி எடுக்கவும்.
