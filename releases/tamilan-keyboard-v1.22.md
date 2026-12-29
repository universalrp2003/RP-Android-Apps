# Tamilan Keyboard 1.22

## English

Fixed: Select All now uses the editor's own select-all action (with a safe manual fallback), so it works in every app. Clipboard previews of sensitive clips (Android 13+ sensitive flag) are masked on the paste key while tap-to-paste still works, and text copied from this keyboard is marked sensitive so other apps keep it out of previews. Dictionary exact-match lookups are now O(1) hash lookups instead of linear scans, keeping suggestions fast. The Tamil symbol row gains ஸ்ரீ, and a duplicate symbol entry is removed. Still zero permissions, pure Java, and under 1 MB.

This 1.22 candidate has had no physical-device test and has not been installed on a phone yet; it was verified by unit tests and the repository gate only. Updates signed by the same key install without uninstalling or clearing data. If an older installation uses a different signing key, Android cannot update it in place; uninstalling may erase local data, so back up anything needed before considering migration.

## தமிழ்

சரி: எல்லாத் தேர்வு (Select All) இனி எடிட்டரின் சொந்த select-all செயலைப் பயன்படுத்துகிறது (பாதுகாப்பான கையேடு மாற்று வழியுடன்), எனவே எல்லாச் செயலிகளிலும் வேலை செய்யும். சென்சிட்டிவ் எனக் குறிக்கப்பட்ட கிளிப்புகளின் (Android 13+) முன்னோட்டங்கள் paste விசையில் மறைக்கப்படும், ஆனால் தட்டி ஒட்டுதல் தொடர்ந்து வேலை செய்யும்; இந்த விசைப்பலகையிலிருந்து நகலெடுக்கும் உரையும் சென்சிட்டிவ் எனக் குறிக்கப்படும், எனவே பிற செயலிகள் அதை முன்னோட்டத்தில் காட்டாது. அகராதி சரியான-பொருத்தத் தேடல்கள் இனி நேரியல் ஸ்கேனுக்குப் பதிலாக O(1) ஹாஷ் தேடல்கள், எனவே பரிந்துரைகள் வேகமாக இருக்கும். தமிழ் குறியீட்டு வரிசையில் ஸ்ரீ சேர்ந்தது, நகல் குறியீட்டு உள்ளீடு நீக்கப்பட்டது. இன்னும் பூஜ்ஜிய அனுமதிகள், தூய Java, 1 MB-க்குக் குறைவு.

இந்த 1.22 வெளியீட்டு முயற்சி கைபேசியில் சோதிக்கப்படவில்லை; சாதனச் சோதனை எதுவும் செய்யப்படவில்லை — யூனிட் சோதனைகள் மற்றும் களஞ்சியச் சரிபார்ப்பு மட்டுமே நடந்துள்ளது.

அதே விசையால் கையொப்பமிடப்பட்ட புதுப்பிப்புகள் நிறுவல் நீக்கமோ தரவு அழிப்போ இன்றி நிறுவப்படும். பழைய நிறுவல் வேறு விசையைப் பயன்படுத்தினால் Android இடத்திலேயே புதுப்பிக்க முடியாது; நிறுவல் நீக்கம் உள்ளூர் தரவை அழிக்கலாம், எனவே மாற்றுவதற்கு முன் தேவையானவற்றைக் காப்புப் பிரதி எடுக்கவும்.
