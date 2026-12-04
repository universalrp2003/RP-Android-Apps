# Secret Message 1.2.0

The in-app **About** screen now links to all **19 apps in the RP-Android-Apps website catalog**, with each app's public guide where available. Calculator mode remains part of Secret Message and keeps its existing behavior; Phone to Phone is a separate app and does not include Calculator mode.

**Not independently security-reviewed.** No outside security expert has reviewed this app, and the mls-rs library has not had a full third-party audit. Do not rely on it where your safety depends on secrecy.

## What's new

- **RP apps and guides:** the English and Tamil About sections link to the official website and its complete current app catalog.
- **Calculator mode:** existing Secret Message behavior is preserved. The About text clarifies that Calculator mode belongs to Secret Message, not Phone to Phone.
- No change to the MLS protocol, encryption, message expiry, relay, voice/video calling, attachments, or Android permissions.

## What the relay can see

Both phones' IP addresses, connection times and traffic sizes, and the start of each session before the safety-code check (invite token, device IDs and public keys). It cannot read messages, drawings or pictures. The relay forwards bytes and does not keep a chat history; connection metadata remains visible to the relay operator and Cloudflare's account-level service statistics may exist.

## Install and verification

`Secret-Message-v1.2.0.apk` supports Android 8.0 (API 26) or newer. Build, unit tests, signing checks and the Android 15 emulator smoke test are run by the standalone workflow. This release updates About copy and links; it does not change the separate Phone to Phone package or its unpublished status.

Version 1.2.0 / code 6.

## தமிழ்

# இரகசிய செய்தி (Secret Message) 1.2.0

செயலியின் **About** திரை, RP-Android-Apps இணையதள அட்டவணையில் உள்ள **19 செயலிகளுக்கும்** மற்றும் கிடைக்கும் வழிகாட்டிகளுக்கும் தமிழ், ஆங்கிலத்தில் நேரடி இணைப்புகளை வழங்குகிறது. Calculator mode இரகசிய செய்தி செயலியில் முன்பிருந்தபடியே தொடர்கிறது; Phone to Phone தனியான செயலி, அதில் Calculator mode இல்லை.

**சுயாதீனப் பாதுகாப்பு மதிப்பாய்வு செய்யப்படவில்லை.** வெளிப்புறப் பாதுகாப்பு நிபுணர் யாரும் இந்தச் செயலியை மதிப்பாய்வு செய்யவில்லை; mls-rs நூலகத்திற்கும் முழுமையான மூன்றாம் தரப்புத் தணிக்கை செய்யப்படவில்லை. உங்கள் பாதுகாப்பு ரகசியத்தன்மையைச் சார்ந்த சூழலில் இதை நம்ப வேண்டாம்.

## புதியவை

- **RP செயலிகளும் வழிகாட்டிகளும்:** தமிழ் மற்றும் ஆங்கில About பகுதிகள் அதிகாரப்பூர்வ இணையதளத்தையும் அதன் தற்போதைய முழுச் செயலி அட்டவணையையும் இணைக்கின்றன.
- **Calculator mode:** Secret Message-இன் தற்போதைய நடத்தை மாற்றமின்றி தொடர்கிறது. Calculator mode Secret Message-க்குரியது; Phone to Phone-க்குரியது அல்ல என்பதை About விளக்குகிறது.
- MLS நெறிமுறை, குறியாக்கம், செய்தி காலாவதி, relay, குரல்/காணொளி அழைப்பு, கோப்பு இணைப்புகள் அல்லது Android அனுமதிகளில் மாற்றமில்லை.

## Relay காணக்கூடியவை

இரு தொலைபேசிகளின் IP முகவரிகள், இணைப்பு நேரங்கள், போக்குவரத்து அளவுகள், பாதுகாப்புக் குறியீட்டைச் சரிபார்ப்பதற்கு முன் ஒவ்வொரு அமர்வின் தொடக்கத் தகவல்கள் (அழைப்பு token, சாதன ID-கள், பொது விசைகள்) relay-க்கு தெரியும். செய்தி, வரைபடம் அல்லது படங்களை அது படிக்க முடியாது. Relay தரவை முன்னனுப்புகிறது; அரட்டை வரலாற்றைச் சேமிப்பதில்லை. இணைப்பு விவரங்கள் relay இயக்குநருக்குத் தெரியும்; Cloudflare கணக்கு நிலை சேவைப் புள்ளிவிவரங்களும் இருக்கலாம்.

`Secret-Message-v1.2.0.apk` Android 8.0 (API 26) அல்லது அதற்குப் புதிய பதிப்பை ஆதரிக்கிறது. தனி workflow கட்டமைப்பு, unit சோதனைகள், கையொப்பச் சரிபார்ப்பு மற்றும் Android 15 முன்மாதிரி விரைவு சோதனையை நடத்துகிறது. இந்த வெளியீடு About உரை மற்றும் இணைப்புகளைப் புதுப்பிக்கிறது; தனி Phone to Phone செயலியின் package அல்லது அதன் வெளியிடப்படாத நிலையை மாற்றாது.

பதிப்பு 1.2.0 / code 6.

## Verified APK Checksum (`universalrp2003/RP-Android-Apps`)

- **Official Website:** <https://universalrp2003.github.io/RP-Android-Apps/>
- **Direct Download:** [`Secret-Message-v1.2.0.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.2.0/Secret-Message-v1.2.0.apk)
- **Exact Size:** `78,457,786` bytes
- **SHA-256:** `076e15bb9968a84b89829f20cb94cfaaa3d691a24c9ae6c4f72bbffbcc440ada`
