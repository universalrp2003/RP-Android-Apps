# SMS Guard 1.1.24 — auto-download recommended Tamil/English voices

## What changed

- **Auto-download recommended voices (one-time):** on a fresh install with internet enabled, SMS Guard now downloads the recommended offline voices in the background — **Tamil Valluvar** and **English Amy** — and sets them as the default Tamil/English voices (with Auto switch by language on). If voices are already installed/selected, or internet is off, nothing is downloaded.
- **Includes 1.1.23 fixes:** voice-reading crash fix (missing sherpa-onnx ONNX metadata patched/repaired automatically), stronger Tamil Valluvar download fallback (HuggingFace file discovery + alternate names), per-language Tamil/English voice selection, and Auto switch by language for mixed messages.
- **Includes 1.1.22/1.1.21:** HemaLatha Tamil voice, downloadable offline sherpa-onnx voices (System TTS default/fallback), and the `uidai.gov.in` NXDOMAIN false-positive fix.

## Update

- This is a normal same-key update over 1.1.20–1.1.23. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- No new Android permissions were added. Voice model downloads use the existing internet permission (one-time recommended download on fresh install when internet is enabled, or when you choose to download a model manually); SMS reading/announcement remains on-device.
- The exact 1.1.24 bytes were **not installed on a phone**. They passed code review and local static checks in this environment only; CI build/test/lint/sign verification must pass before publish, and no physical-device test was run for these bytes in this environment.

## தமிழ்

- **பரிந்துரைக்கப்பட்ட குரல்கள் தானாக பதிவிறக்கம் (ஒருமுறை):** புதிய நிறுவலில் internet இயங்கியிருந்தால், SMS Guard பின்னணியில் பரிந்துரைக்கப்பட்ட ஆஃப்லைன் குரல்களை பதிவிறக்கும் — **தமிழ் வள்ளுவர்** மற்றும் **English Amy** — பின்னர் அவற்றை இயல்புநிலை தமிழ்/English குரலாக அமைக்கும் (மொழிக்கு ஏற்ப தானாக மாறு ON). ஏற்கனவே குரல்கள் நிறுவப்பட்டிருந்தால்/தேர்ந்தெடுக்கப்பட்டிருந்தால் அல்லது internet அணைத்திருந்தால் எதுவும் பதிவிறக்காது.
- **1.1.23 திருத்தங்களும் இதில் உள்ளன:** குரல் வாசிப்பு crash திருத்தம் (sherpa-onnx ONNX metadata தானாக சரிசெய்தல்), Tamil Valluvar பதிவிறக்க வலுவாக்கம் (HuggingFace file discovery + மாற்று பெயர்கள்), தமிழ்/English தனி குரல் தேர்வு, கலப்பு மொழி செய்திகளுக்கு தானாக மொழி மாறுதல்.
- **1.1.22/1.1.21 உள்ளடக்கம்:** HemaLatha தமிழ் குரல், பதிவிறக்க ஆஃப்லைன் sherpa-onnx குரல்கள் (System TTS இயல்பு/fallback), மற்றும் `uidai.gov.in` NXDOMAIN தவறான எச்சரிக்கை திருத்தம்.

- இது 1.1.20–1.1.23 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை.
- புதிய Android அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. குரல் மாடல் பதிவிறக்கம் இருக்கும் இணைய அனுமதியைப் பயன்படுத்தும் (internet இயங்கிய புதிய நிறுவலில் ஒருமுறை பரிந்துரைக்கப்பட்ட பதிவிறக்கம், அல்லது நீங்கள் கைமுறையாக பதிவிறக்க தேர்ந்தெடுத்தால்); SMS வாசிப்பு/அறிவிப்பு போனிலேயே இருக்கும்.
- 1.1.24 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. இந்த சூழலில் code review மற்றும் local static checks மட்டுமே செய்யப்பட்டன; publish செய்யும் முன் CI build/test/lint/sign சரிபார்ப்பு கடக்க வேண்டும், மற்றும் இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
