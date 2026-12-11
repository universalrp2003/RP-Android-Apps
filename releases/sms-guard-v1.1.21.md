# SMS Guard 1.1.21 — Downloadable Tamil/English offline voices + link-check false-positive fix

## What changed

- **Optional downloadable Tamil + English offline voices (sherpa-onnx):** SMS Guard can now use a downloaded on-device neural TTS voice instead of the phone's built-in robo voice. In Controls, choose **System TTS (default)** or **Downloaded voice**.
- **Curated voice packs (download once, works offline):** Tamil Valluvar (medium, ~74 MB), English Amy (low/fast, ~25 MB), English Lessac (medium, recommended, ~61 MB), English Ryan (medium male, ~61 MB), English LibriTTS-R (medium, multi-speaker, ~75 MB), English Kokoro INT8 (high quality, ~90 MB).
- **Privacy unchanged:** SMS text is never uploaded. Only the selected voice model file is downloaded once; speech is generated on-device. If a downloaded voice is missing or fails, SMS Guard falls back to the system voice.
- **Fix (false positive):** official domains such as `uidai.gov.in` are no longer falsely reported as “Suspicious dead or unregistered domain” when DNS resolution is temporarily unavailable or resolver-specific. Unresolved DNS is now treated as “not verified yet” (pending) instead of an unsafe red false positive.

## Update

- This is a normal same-key update over 1.1.20. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- No new Android permissions were added. Downloading a voice model uses the existing internet permission only when you choose to download a model; SMS reading/announcement remains on-device.
- The exact 1.1.21 bytes were **not installed on a phone**. They passed code review and local static checks in this environment only; CI build/test/lint/sign verification must pass before publish, and no physical-device test was run for these bytes in this environment.

## தமிழ்

- **விருப்ப பதிவிறக்க தமிழ் + ஆங்கில ஆஃப்லைன் குரல்கள் (sherpa-onnx):** SMS Guard இப்போது போனின் உள்ளமைந்த robo குரலுக்குப் பதிலாக, பதிவிறக்கப்படும் ஆஃப்லைன் neural TTS குரலைப் பயன்படுத்தலாம். Controls-இல் **System TTS (இயல்பு)** அல்லது **Downloaded voice** என்பதைத் தேர்வு செய்யவும்.
- **தேர்ந்தெடுக்கப்பட்ட குரல் தொகுப்புகள் (ஒருமுறை பதிவிறக்கம், பிறகு ஆஃப்லைன்):** தமிழ் Valluvar (நடுத்தரம், ~74 MB), English Amy (குறைந்த/வேகம், ~25 MB), English Lessac (நடுத்தரம், பரிந்துரை, ~61 MB), English Ryan (நடுத்தரம் ஆண், ~61 MB), English LibriTTS-R (நடுத்தரம், பல குரல்கள், ~75 MB), English Kokoro INT8 (உயர் தரம், ~90 MB).
- **தனியுரிமை மாறவில்லை:** SMS உரை ஒருபோதும் பதிவேற்றப்படாது. நீங்கள் தேர்ந்தெடுத்த குரல் மாடல் கோப்பு மட்டும் ஒருமுறை பதிவிறக்கப்படும்; பேச்சு போனிலேயே உருவாகும். பதிவிறக்கிய குரல் கிடைக்காவிட்டால், SMS Guard சிஸ்டம் குரலுக்கு மாறும்.
- **பிழை திருத்தம் (தவறான எச்சரிக்கை):** `uidai.gov.in` போன்ற அதிகாரப்பூர்வ டொமைன்கள் DNS தற்காலிகமாக தீர்க்கப்படாதபோது இனி “Suspicious dead or unregistered domain” என தவறாக UNSAFE சிவப்பு எச்சரிக்கையாக காட்டப்படாது. தீர்க்க முடியாத DNS இப்போது “இன்னும் சரிபார்க்கப்படவில்லை” (pending) எனக் காட்டப்படும்.

- இது 1.1.20 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை.
- புதிய Android அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. குரல் மாடல் பதிவிறக்கம் நீங்கள் தேர்ந்தெடுத்தால் மட்டுமே இருக்கும் இணைய அனுமதியைப் பயன்படுத்தும்; SMS வாசிப்பு/அறிவிப்பு போனிலேயே இருக்கும்.
- 1.1.21 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. இந்த சூழலில் code review மற்றும் local static checks மட்டுமே செய்யப்பட்டன; publish செய்யும் முன் CI build/test/lint/sign சரிபார்ப்பு கடக்க வேண்டும், மற்றும் இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
