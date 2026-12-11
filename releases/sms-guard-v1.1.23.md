# SMS Guard 1.1.23 — voice crash fix, Tamil download fallback, auto language switch

## What changed

- **Fixed "auto closed" crash when starting voice reading:** raw Piper voice models (Tamil Valluvar/HemaLatha) were missing sherpa-onnx ONNX metadata, which caused the TTS engine to exit. The app now patches the required ONNX metadata after download and also repairs already-installed voices automatically (no re-download needed).
- **Tamil Valluvar download more robust:** the downloader now tries more HuggingFace URL/name variants and uses the HuggingFace model-file listing to find the actual `.onnx` / `.onnx.json` filename. Download errors now show how many sources were tried.
- **Auto Tamil/English voice switch:** when downloaded voices are selected, you can pick one Tamil voice and one English voice separately. A new "Auto switch by language" option (on by default) reads Tamil text with the Tamil voice and English text with the English voice, including mixed-language messages.
- **Includes 1.1.22 fixes:** Tamil voice download fallback + HemaLatha Tamil voice, plus the 1.1.21 downloadable offline sherpa-onnx voices and the `uidai.gov.in` NXDOMAIN false-positive fix.

## Update

- This is a normal same-key update over 1.1.20/1.1.21/1.1.22. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- No new Android permissions were added. Downloading a voice model uses the existing internet permission only when you choose to download a model; SMS reading/announcement remains on-device.
- The exact 1.1.23 bytes were **not installed on a phone**. They passed code review and local static checks in this environment only; CI build/test/lint/sign verification must pass before publish, and no physical-device test was run for these bytes in this environment.

## தமிழ்

- **குரல் வாசிப்பு தொடங்கும்போது app தானாக மூடும் crash திருத்தம்:** raw Piper தமிழ் குரல் மாடல்களில் sherpa-onnx ONNX metadata இல்லாததால் TTS engine வெளியேறியது. இப்போது பதிவிறக்கத்தின் பிறகு தேவையான ONNX metadata சேர்க்கப்படும்; ஏற்கனவே நிறுவிய குரல்களையும் தானாக சரிசெய்யும் (மீண்டும் பதிவிறக்கம் தேவையில்லை).
- **தமிழ் Valluvar பதிவிறக்கம் இன்னும் வலுவாக:** HuggingFace-இல் உள்ள உண்மையான `.onnx` / `.onnx.json` கோப்பு பெயரை கண்டுபிடிக்க கூடுதல் URL/பெயர் முயற்சிகள் மற்றும் model-file listing பயன்படுத்தப்படுகிறது. பிழை செய்தியில் எத்தனை source முயற்சிக்கப்பட்டது என்றும் காட்டும்.
- **தமிழ்/English குரல் தானாக மாறுதல்:** பதிவிறக்க குரல்களை தேர்ந்தெடுக்கும்போது தமிழ் குரலும் English குரலும் தனித்தனியாக தேர்வு செய்யலாம். புதிய "மொழிக்கு ஏற்ப தானாக மாறு" விருப்பம் (இயல்பாக ON) தமிழ் உரைக்கு தமிழ் குரலையும் English உரைக்கு English குரலையும் பயன்படுத்தும்; கலப்பு மொழி செய்திகளையும் பிரித்து வாசிக்கும்.
- **1.1.22 திருத்தங்களும் இதில் உள்ளன:** தமிழ் குரல் பதிவிறக்க fallback + HemaLatha தமிழ் குரல், மேலும் 1.1.21 பதிவிறக்க ஆஃப்லைன் sherpa-onnx குரல்கள் மற்றும் `uidai.gov.in` NXDOMAIN தவறான எச்சரிக்கை திருத்தம்.

- இது 1.1.20/1.1.21/1.1.22 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை.
- புதிய Android அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. குரல் மாடல் பதிவிறக்கம் நீங்கள் தேர்ந்தெடுத்தால் மட்டுமே இருக்கும் இணைய அனுமதியைப் பயன்படுத்தும்; SMS வாசிப்பு/அறிவிப்பு போனிலேயே இருக்கும்.
- 1.1.23 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. இந்த சூழலில் code review மற்றும் local static checks மட்டுமே செய்யப்பட்டன; publish செய்யும் முன் CI build/test/lint/sign சரிபார்ப்பு கடக்க வேண்டும், மற்றும் இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
