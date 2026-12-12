# SMS Guard 1.1.22 — Tamil voice download fix + HemaLatha voice

## What changed

- **Fixed Tamil voice download failure:** Tamil Valluvar download no longer fails with a 404 when HuggingFace file naming differs; the downloader now tries alternate HuggingFace file names and discovers the actual `.onnx` / `.onnx.json` file from the HuggingFace model folder when needed.
- **Added Tamil female voice:** HemaLatha (ta_IN, medium, Apache-2.0) is available as an additional Tamil downloadable offline voice.
- **Includes 1.1.21 changes:** downloadable Tamil/English offline sherpa-onnx voices (System TTS default + optional downloaded voice) and the `uidai.gov.in` NXDOMAIN false-positive fix.

## Update

- This is a normal same-key update over 1.1.20/1.1.21. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- No new Android permissions were added. Downloading a voice model uses the existing internet permission only when you choose to download a model; SMS reading/announcement remains on-device.
- The exact 1.1.22 bytes were **not installed on a phone**. They passed code review and local static checks in this environment only; CI build/test/lint/sign verification must pass before publish, and no physical-device test was run for these bytes in this environment.

## தமிழ்

- **தமிழ் குரல் பதிவிறக்க பிழை திருத்தம்:** HuggingFace கோப்பு பெயர் மாறுபட்டாலும் Tamil Valluvar பதிவிறக்கம் 404 பிழையுடன் தோல்வியடையாமல், மாற்று பெயர்களையும் HuggingFace model folder-இல் உள்ள உண்மையான `.onnx` / `.onnx.json` கோப்பையும் தானாகக் கண்டுபிடிக்கும்.
- **தமிழ் பெண் குரல் சேர்ப்பு:** HemaLatha (ta_IN, நடுத்தரம், Apache-2.0) கூடுதல் தமிழ் ஆஃப்லைன் பதிவிறக்க குரலாக சேர்க்கப்பட்டுள்ளது.
- **1.1.21 மாற்றங்களும் இதில் உள்ளன:** பதிவிறக்க தமிழ்/ஆங்கில ஆஃப்லைன் sherpa-onnx குரல்கள் (System TTS இயல்பு + விருப்ப பதிவிறக்க குரல்) மற்றும் `uidai.gov.in` NXDOMAIN தவறான எச்சரிக்கை திருத்தம்.

- இது 1.1.20/1.1.21 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை.
- புதிய Android அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. குரல் மாடல் பதிவிறக்கம் நீங்கள் தேர்ந்தெடுத்தால் மட்டுமே இருக்கும் இணைய அனுமதியைப் பயன்படுத்தும்; SMS வாசிப்பு/அறிவிப்பு போனிலேயே இருக்கும்.
- 1.1.22 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. இந்த சூழலில் code review மற்றும் local static checks மட்டுமே செய்யப்பட்டன; publish செய்யும் முன் CI build/test/lint/sign சரிபார்ப்பு கடக்க வேண்டும், மற்றும் இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
