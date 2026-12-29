# RP Speech Recognition Engine 0.11

## English

The app and the keyboard inline service now share one synchronized recognizer cache, so the process never loads two ONNX models into RAM at once. Minor memory-trim signals no longer unload the model (only genuine low-memory pressure does). Dictation typed into Tamilan Keyboard now applies your taught Teach corrections before formatting. Recording prefers the VOICE_RECOGNITION audio source with a clean microphone fallback. Playback conversion can no longer overflow, the header shows the real installed version, and cleartext traffic is explicitly disabled. Still 100% offline with zero INTERNET permission, ARM64 only.

This 0.11 candidate has had no physical-device test and has not been installed on a phone yet; it was verified by unit tests and the repository gate only. Updates signed by the same key install without uninstalling or clearing data. If an older installation uses a different signing key, Android cannot update it in place; uninstalling may erase local data, so back up anything needed before considering migration.

## தமிழ்

செயலியும் விசைப்பலகை உள்ளகச் சேவையும் இனி ஒரே ஒத்திசைவு recognizer cache-ஐப் பகிர்ந்து கொள்ளும், எனவே செயல்முறை ஒரே நேரத்தில் இரண்டு ONNX மாதிரிகளை RAM-இல் ஏற்றாது. சிறிய நினைவக-trim சமிக்ஞைகள் இனி மாதிரியை இறக்காது (உண்மையான குறைந்த நினைவக அழுத்தத்தில் மட்டும்). தமிழன் விசைப்பலகையில் வாசிக்கப்படும் உரையில் இனி உங்கள் Teach திருத்தங்கள் வடிவமைப்பதற்கு முன் பயன்படும். பதிவு VOICE_RECOGNITION ஒலி மூலத்தை முன்னுரிமைப்படுத்தி, தோல்வியில் MIC-க்கு மாறும். பின்னணி மாற்றம் இனி overflow ஆகாது, தலைப்பு உண்மையான நிறுவப்பட்ட பதிப்பைக் காட்டும், cleartext போக்குவரத்து வெளிப்படையாக முடக்கப்பட்டுள்ளது. இன்னும் 100% ஆஃப்லைன், INTERNET அனுமதி இல்லை, ARM64 மட்டும்.

இந்த 0.11 வெளியீட்டு முயற்சி கைபேசியில் சோதிக்கப்படவில்லை; சாதனச் சோதனை எதுவும் செய்யப்படவில்லை — யூனிட் சோதனைகள் மற்றும் களஞ்சியச் சரிபார்ப்பு மட்டுமே நடந்துள்ளது.

அதே விசையால் கையொப்பமிடப்பட்ட புதுப்பிப்புகள் நிறுவல் நீக்கமோ தரவு அழிப்போ இன்றி நிறுவப்படும். பழைய நிறுவல் வேறு விசையைப் பயன்படுத்தினால் Android இடத்திலேயே புதுப்பிக்க முடியாது; நிறுவல் நீக்கம் உள்ளூர் தரவை அழிக்கலாம், எனவே மாற்றுவதற்கு முன் தேவையானவற்றைக் காப்புப் பிரதி எடுக்கவும்.
