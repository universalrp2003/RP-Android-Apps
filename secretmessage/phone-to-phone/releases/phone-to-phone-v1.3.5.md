# Phone to Phone 1.3.5 — test candidate

- Android 10 (API 29) or newer is required. Android 8–9 devices cannot install this update; 1.3.4 remains available for them, with its documented legacy storage limitations.
- A brief disconnection **during initial call setup**, before microphone or camera capture starts, has a short recovery window. After an established call disconnects, capture is stopped as before. Voice diagnostics distinguish several WebRTC transport outcomes without exposing IP addresses or audio.
- These are direct-call changes, not a TURN relay. They may not fix calls on networks that block direct paths. Same-Wi-Fi and Airtel mobile ↔ BSNL Wi-Fi calling require physical-device tests; the precise candidate has not been tested on physical phones or TV.
- The existing TV audio route is unchanged. Completed files in Downloads/Phone to Phone are plaintext and persist after chat deletion; delete them separately. Older app versions may not read the new encrypted chat format.

## தமிழ்

Android 10 அல்லது அதற்கு மேல் தேவை. Android 8–9 சாதனங்களில் இந்தப் புதுப்பிப்பை நிறுவ முடியாது; 1.3.4 அதன் பழைய சேமிப்பு வரம்புகளுடன் கிடைக்கும்.

அழைப்பு அமைப்பின்போது, ஒலிவாங்கி அல்லது கேமரா தொடங்குமுன் இணைப்பு சுருக்கமாகத் துண்டிக்கப்பட்டால் மீளச் சிறிது நேரம் வழங்கப்படும். இணைந்த அழைப்பு துண்டிக்கப்பட்டால் முன்புபோல் பதிவு நிறுத்தப்படும். குரல் இணைப்புத் தோல்விகளுக்குத் தனித்த சோதனைக் குறியீடுகள் உள்ளன; IP முகவரிகளோ ஒலியோ காட்டப்படாது.

இது நேரடி அழைப்பு மாற்றம்; TURN relay இல்லை. கட்டுப்பாடுள்ள வலையமைப்புகளில் அழைப்பு வேலை செய்யும் என உறுதி இல்லை. இந்தச் சோதனைப் பதிப்பு உண்மையான தொலைபேசிகள் அல்லது TV-இல் இன்னும் சோதிக்கப்படவில்லை. Downloads/Phone to Phone கோப்புகள் குறியாக்கமற்றவை; அரட்டையை அழித்த பிறகும் இருக்கும், தனியாக நீக்கவும்.
