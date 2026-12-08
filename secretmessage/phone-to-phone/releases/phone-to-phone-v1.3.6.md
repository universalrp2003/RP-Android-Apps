# Phone to Phone 1.3.6 — call diagnostics and optional TURN

- Android 10 (API 29) or newer, version code 10. This publishes 1.3.6; 1.3.5 was not published. Public Secret Message is unchanged. Existing Phone to Phone 1.3.4 installations can update in place with the same package and signing identity.
- Keeps bounded recovery for brief disconnections during setup and after connection; duplicate callbacks cannot extend the eight-second deadline, and terminal transport failures still end the call. Video camera startup/toggles run off the UI thread and stale work cannot affect a replacement call. It is a diagnostic candidate, not a guaranteed fix for every reported BSNL-to-mobile/JioFi failure.
- Adds an optional Settings → Direct call TURN test, available only in Phone to Phone. TURN starts off. The user creates a free Metered Open Relay credential and supplies its ICE URLs, username and password at runtime; no credential, API key, account Secret key or paid provider is embedded.
- Credentials stay in process memory and are never logged, saved, put in diagnostics or sent to the peer. Turn off and clear TURN, Freeze, or an app restart clears them. No new permission or automatic renegotiation is added.
- Each new voice/video call snapshots the current TURN setting when media opens. Existing calls are unchanged. Direct call details reports TURN configured for this call; yes means TURN was offered, not that a relay was selected or that media worked.
- Metered advertises 20 GB/month free TURN, but the free plan supports only standard.relay.metered.ca and has no uptime guarantee. New credentials can take up to two minutes to propagate. The provider may see IP addresses and call metadata; WebRTC media remains encrypted.
- Voice and video call details retain local ICE, aggregate connection, DTLS and gathering states; selected candidate-pair categories and protocol; candidate-pair and candidate counts; and audio/video byte, packet and frame counters. Missing fields stay dashes. Raw addresses, SDP, candidate strings, credentials and media are not retained.
- On 8 December 2026 the owner reported a physical voice/video pass. Screenshots show connected ICE/DTLS, selected relay pairs, increasing audio counters, encoded video on the phone and decoded video on a camera-less TV. This was two-way audio plus phone-to-TV video, not two-camera video. The exact installed APK version/hash was not captured, so this is owner-reported candidate evidence rather than exact-byte attestation or proof of every network path.
- TURN can help when direct paths fail, but it does not guarantee connectivity or fix every NAT/firewall/carrier case. Follow docs/phone-to-phone-turn-test.md and compare the fixed details after each new call before drawing a broader conclusion.

## தமிழ்

Android 10 (API 29) அல்லது அதற்கு மேல், பதிப்புக் குறியீடு 10. இது 1.3.6 வெளியீடு; 1.3.5 வெளியிடப்படவில்லை. வெளியிடப்பட்ட Secret Message மாற்றப்படவில்லை; ஏற்கெனவே Phone to Phone 1.3.4 நிறுவப்பட்டுள்ளது என்பவர்கள் செயலி தரவை இழக்காமல் புதுப்பிக்கலாம்.

இது அமைப்பின்போதும் இணைப்புக்குப் பிறகும் குறுகிய துண்டிப்புகளுக்கு வரம்புள்ள மீட்பைப் பராமரிக்கும் சோதனைப் பதிப்பு; ஒரே துண்டிப்பின் மறுப்பு காலவரம்பை நீட்டமுடியாது. இறுதி இணைப்பு தோல்விகளால் அழைப்பு முடிவடையும். காணொளி கேமரா தொடங்கல் மற்றும் மாற்றங்கள் பயனர் இடைமுக நேரத்தில் இல்லாமல் செய்யப்படும்; பழைய பணி புதிய அழைப்பைப் பாதிக்காது. BSNL முதல் செல்பேசி/JioFi தோல்விகளுக்கு உறுதிப்படுத்தப்பட்ட தீர்வு அல்ல.

Phone to Phone மட்டும் Settings → Direct call TURN test வழிகாட்டலைக் காட்டும். TURN முன்னிருப்பில் அணைக்கப்பட்டிருக்கும். பயனர் இலவச Metered Open Relay அணுகல் தகவலை உருவாக்கி அதன் ICE URL-கள், username மற்றும் password-ஐ இயக்க நேரத்தில் வழங்குவார்; அணுகல் தகவல், API key, கணக்கின் Secret key அல்லது கட்டண வழங்குநர் செயலியில் அடங்காது.

அணுகல் தகவல் செயலின் நினைவகத்தில் மட்டும் இருக்கும்; பதிவு செய்யப்படாது, சேமிக்கப்படாது, சோதனை விவரங்களில் சேர்க்கப்படாது, மறுமுனைக்கு அனுப்பப்படாது. Turn off and clear TURN, Freeze அல்லது செயலியை மீண்டும் தொடங்குவது அதை அழிக்கும். புதிய அனுமதி அல்லது தானியங்கி மீள்நேர்த்தை சேர்க்கப்படவில்லை.

ஒவ்வொரு புதிய குரல்/காணொளி அழைப்பும் மீடியா தொடங்கும்போது அக்காலத்தின் TURN அமைப்பை மட்டும் பயன்படுத்தும். ஏற்கெனவே நடக்கும் அழைப்புகள் மாற்றப்படாது. Direct call details இந்த அழைப்புக்கு TURN கட்டமைக்கப்பட்டதா என்பதைக் காட்டும்; ஆம் என்பது TURN வழங்கப்பட்டது என்று பொருள், relay தேர்ந்தெடுக்கப்பட்டது அல்லது மீடியா வேலை செய்தது என்று பொருளல்ல.

Metered 20 GB/month இலவச TURN வழங்குகிறது; ஆனால் இலவசத் திட்டத்தில் standard.relay.metered.ca மட்டுமே ஆதரிக்கப்படுகிறது, இயக்க நேரம் உறுதியில்லை. புதிய அணுகல் தகவல் செயல்பட இரண்டு நிமிடங்கள் தேவைப்படலாம். வழங்குநர் IP முகவரிகளையும் அழைப்பு மெட்டாடேட்டாவையும் பார்க்கலாம்; WebRTC மீடியா குறியாக்கமாகவே இருக்கும்.

குரல் மற்றும் காணொளி அழைப்பு விவரங்களில் இந்தச் சாதனத்தின் ICE, மொத்த இணைப்பு, DTLS மற்றும் சேகரிப்பு நிலைகள்; தேர்ந்தெடுக்கப்பட்ட candidate pair வகைகள் மற்றும் protocol; pair/candidate எண்ணிக்கைகள்; ஒலி/காணொளி byte, packet மற்றும் frame எண்ணிக்கைகள் இருக்கும். தகவல் இல்லாத இடத்தில் பூஜ்ஜியமல்ல, கோடு காட்டப்படும். முகவரி, SDP, candidate உரை, அணுகல் தகவல் அல்லது மீடியா வைத்திருக்கப்படாது.

8 டிசம்பர் 2026 அன்று பயனர் உண்மையான குரல்/காணொளி அழைப்பு வெற்றியைத் தெரிவித்தார். திரைப்படங்கள் ICE/DTLS இணைப்பு, தேர்ந்தெடுக்கப்பட்ட relay pair, அதிகரிக்கும் ஒலி எண்ணிக்கைகள், போனில் குறியாக்கப்பட்ட காணொளி மற்றும் கேமரா இல்லாத TV-ல் விகோடிக்கப்பட்ட காணொளியைக் காட்டுகின்றன. இது இரு வழி ஒலி மற்றும் போன் முதல் TV காணொளி; இரு கேமரா காணொளி அல்ல. நிறுவப்பட்ட APK வரையுரு/hash பதிவு செய்யப்படாததால் இது பயனர் தெரிவிக்கும் சோதனை சான்று; சரியான கோப்பு அடையாளம் அல்லது அனைத்து வலையமைப்பு வழிகளும் உறுதி செய்யப்படவில்லை.

நேரடிப் பாதை தோல்வியடையும்போது TURN உதவலாம்; ஆனால் இணைப்பை உறுதி செய்வதில்லை, ஒவ்வொரு NAT/firewall/carrier சிக்கலையும் தீர்க்காது. docs/phone-to-phone-turn-test.md படி ஒவ்வொரு புதிய அழைப்புக்குப் பிறகும் உறுதிப்படுத்தப்பட்ட விவரங்களை ஒப்பிடுங்கள்; இந்த ஒரு வெற்றியை அனைத்து வலையமைப்புகளுக்கும் பொதுவான உறுதியாகக் கருத வேண்டாம்.
