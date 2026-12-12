# SMS Guard 1.1.25 — link verification status fix + DNS fallback

## What changed

- **Fixed misleading "Check internet connection" during manual link verify:** when internet/app Internet was actually on but the link could not be verified (DNS/server issue), the app now shows a clear reason instead of asking to check internet. It also distinguishes "App Internet is OFF" vs "No internet connection" vs "Could not verify now (DNS/server)".
- **Improved DNS fallback for real domains:** if system DNS fails but the phone has internet, SMS Guard now does a public DoH existence check before declaring a domain non-existent. This avoids false NXDOMAIN handling on flaky ISP DNS for real domains.
- **Includes 1.1.24:** one-time background auto-download of recommended Tamil Valluvar + English Amy voices on fresh install (when internet is enabled), with auto language switch.
- **Includes 1.1.23:** voice-reading crash fix (sherpa-onnx ONNX metadata patched/repaired automatically), stronger Tamil Valluvar download fallback, per-language Tamil/English voice selection, and mixed-language auto switch.
- **Includes 1.1.22/1.1.21:** HemaLatha Tamil voice, downloadable offline sherpa-onnx voices (System TTS default/fallback), and the `uidai.gov.in` NXDOMAIN false-positive fix.

## Update

- This is a normal same-key update over 1.1.20–1.1.24. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- No new Android permissions were added. Voice model downloads use the existing internet permission (one-time recommended download on fresh install when internet is enabled, or when you choose to download a model manually); SMS reading/announcement remains on-device.
- The exact 1.1.25 bytes were **not installed on a phone**. They passed code review and local static checks in this environment only; CI build/test/lint/sign verification must pass before publish, and no physical-device test was run for these bytes in this environment.

## தமிழ்

- **கைமுறை link சரிபார்ப்பில் தவறான "இணைய இணைப்பைச் சரிபார்க்கவும்" செய்தி திருத்தம்:** internet/app Internet ON ஆக இருந்தும் DNS/server காரணமாக link சரிபார்க்க முடியாதபோது, இப்போது தெளிவான காரணம் காட்டப்படும். "App Internet OFF", "இணைய இணைப்பு இல்லை", "இப்போது உறுதிப்படுத்த முடியவில்லை (DNS/சேவையகம்)" என்று பிரித்து காட்டும்.
- **உண்மையான domain-களுக்கு DNS fallback மேம்பாடு:** system DNS தோல்வியடைந்தாலும் phone-ல் internet இருந்தால், domain உண்மையில் இல்லையா என்பதை public DoH மூலம் உறுதிசெய்த பிறகே NXDOMAIN என்று முடிவு செய்யும். இது ISP DNS பிரச்சனையால் உண்மையான domain-கள் தவறாக NXDOMAIN ஆகும் பிரச்சனையை குறைக்கும்.
- **1.1.24 உள்ளடக்கம்:** புதிய நிறுவலில் (internet ON) ஒருமுறை பரிந்துரைக்கப்பட்ட Tamil Valluvar + English Amy குரல்கள் பின்னணியில் பதிவிறக்கம் செய்யப்பட்டு இயல்புநிலையாக அமைக்கப்படும் (மொழி auto switch ON).
- **1.1.23 உள்ளடக்கம்:** குரல் வாசிப்பு crash திருத்தம் (sherpa-onnx ONNX metadata தானாக சரிசெய்தல்), Tamil Valluvar பதிவிறக்க வலுவாக்கம், தமிழ்/English தனி குரல் தேர்வு, கலப்பு மொழி auto switch.
- **1.1.22/1.1.21 உள்ளடக்கம்:** HemaLatha தமிழ் குரல், பதிவிறக்க ஆஃப்லைன் sherpa-onnx குரல்கள் (System TTS இயல்பு/fallback), மற்றும் `uidai.gov.in` NXDOMAIN தவறான எச்சரிக்கை திருத்தம்.

- இது 1.1.20–1.1.24 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை.
- புதிய Android அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. குரல் மாடல் பதிவிறக்கம் இருக்கும் இணைய அனுமதியைப் பயன்படுத்தும் (internet இயங்கிய புதிய நிறுவலில் ஒருமுறை பரிந்துரைக்கப்பட்ட பதிவிறக்கம், அல்லது நீங்கள் கைமுறையாக பதிவிறக்க தேர்ந்தெடுத்தால்); SMS வாசிப்பு/அறிவிப்பு போனிலேயே இருக்கும்.
- 1.1.25 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. இந்த சூழலில் code review மற்றும் local static checks மட்டுமே செய்யப்பட்டன; publish செய்யும் முன் CI build/test/lint/sign சரிபார்ப்பு கடக்க வேண்டும், மற்றும் இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
