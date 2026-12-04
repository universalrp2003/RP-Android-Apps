# Phone to Phone 1.0.0

Phone to Phone is a separate app from Secret Message. It has its own package (`com.rpideas.phonetophone`), install identity, app data, settings, and release APK. It does not import or migrate Secret Message chats, keys, or preferences. Keep both app identities distinct.

## What's included

- One-to-one chat with a safety-code confirmation.
- Voice calls and user-accepted file attachments.
- **No video calling and no camera permission** in version 1.0.0.
- No Calculator mode; that remains a Secret Message feature with its existing behavior.
- Android 8.0 (API 26) or newer. The app needs internet access; voice uses direct WebRTC/STUN without a TURN relay, so restrictive networks may block calls.

## Verification and limitations

The owner-reported device checks for the exact signed candidate covered two physical phones on BSNL fibre Wi-Fi (chat, safety-code confirmation, attachment transfer, and clear two-way voice reported) and a BSNL Wi-Fi to Airtel mobile-data voice call (clear two-way audio reported). The owner also confirmed the remaining required device, network, and lifecycle checklist was completed; a detailed matrix was not supplied. Automated CI included 134 JVM tests, four-ABI native builds, signing and package checks, and an Android 15 emulator smoke test. Emulator checks do not establish universal device or network compatibility.

Phone to Phone has not received an independent security review. No paid TURN relay is used or authorized. Network providers and relay services may see connection metadata such as IP addresses, timing, and traffic volume. Do not bypass Android security warnings during installation.

Version 1.0.0 / code 1. Video and camera use are explicitly deferred to a later, separately tested release.

## தமிழ்

# Phone to Phone 1.0.0

Phone to Phone என்பது Secret Message-இலிருந்து தனியான செயலி. இதற்கு தனி package (`com.rpideas.phonetophone`), நிறுவல் அடையாளம், செயலித் தரவு, அமைப்புகள் மற்றும் வெளியீட்டு APK உள்ளன. Secret Message அரட்டைகள், விசைகள் அல்லது விருப்பங்களை இது இறக்குமதி செய்யவோ மாற்றவோ செய்யாது. இரு செயலிகளின் அடையாளங்களையும் தனித்தனியாக வைத்திருக்கவும்.

## இதில் உள்ளவை

- பாதுகாப்புக் குறியீட்டை உறுதிப்படுத்திய பின் ஒருவருக்கு ஒருவர் அரட்டை.
- குரல் அழைப்புகள் மற்றும் பயனர் ஏற்றுக்கொண்ட கோப்பு இணைப்புகள்.
- **1.0.0 பதிப்பில் காணொளி அழைப்பும் கேமரா அனுமதியும் இல்லை.**
- Calculator mode இல்லை; அது Secret Message-இன் அம்சமாக முன்பிருந்தபடியே தொடர்கிறது.
- Android 8.0 (API 26) அல்லது அதற்குப் புதிய பதிப்பு தேவை. இணைய இணைப்பு அவசியம்; குரல் WebRTC/STUN வழியாக நேரடியாகச் செயல்படும், TURN relay இல்லை. கட்டுப்படுத்தப்பட்ட வலையமைப்புகள் அழைப்பைத் தடுக்கலாம்.

## சோதனை மற்றும் வரம்புகள்

அதே கையொப்பமிட்ட APK-ஐ இரண்டு நேரடி தொலைபேசிகளில் BSNL fibre Wi-Fi வழியாகச் சோதித்ததாக உரிமையாளர் தெரிவிக்கிறார் (அரட்டை, பாதுகாப்புக் குறியீடு உறுதிப்படுத்தல், கோப்பு பரிமாற்றம், தெளிவான இருவழிக் குரல்). BSNL Wi-Fi-இலிருந்து Airtel mobile-data வழியான குரல் அழைப்பிலும் இருவழிக் குரல் தெளிவாக இருந்ததாகத் தெரிவிக்கப்பட்டது. மீதமுள்ள சாதனம், வலையமைப்பு மற்றும் செயல்நிலைச் சரிபார்ப்புகளும் முடிந்ததாக உரிமையாளர் உறுதிப்படுத்தினார்; ஒவ்வொரு சோதனைக்கும் தனி விவர அட்டவணை வழங்கப்படவில்லை. தானியங்கி CI-யில் 134 JVM சோதனைகள், நான்கு ABI native build-கள், கையொப்பம்/package சரிபார்ப்புகள் மற்றும் Android 15 முன்மாதிரி சோதனை இருந்தன. முன்மாதிரி சோதனை எல்லா சாதனங்களிலும் அல்லது வலையமைப்புகளிலும் இயங்கும் என்பதற்கான உத்தரவாதமல்ல.

Phone to Phone-க்கு சுயாதீனப் பாதுகாப்பு மதிப்பாய்வு செய்யப்படவில்லை. கட்டண TURN relay பயன்படுத்தப்படவில்லை; அதற்கான அனுமதியும் இல்லை. இணைய சேவை வழங்குநர்கள் மற்றும் relay சேவைகள் IP முகவரி, இணைப்பு நேரம், போக்குவரத்து அளவு போன்ற இணைப்பு விவரங்களைப் பார்க்கலாம். நிறுவும்போது Android பாதுகாப்பு எச்சரிக்கைகளைத் தவிர்க்க வேண்டாம்.

பதிப்பு 1.0.0 / code 1. காணொளி மற்றும் கேமரா பயன்பாடு பின்னர் தனியாகச் சோதிக்கப்படும் பதிப்பிற்கு ஒத்திவைக்கப்பட்டுள்ளன.

## Verified APK checksum (`universalrp2003/RP-Android-Apps`)

- **APK:** `Phone-to-Phone-v1.0.0.apk`
- **Exact size:** `78,415,547` bytes
- **SHA-256:** `a85c7651330ee445eca251c71537ff97229646ca540d8fcd940e613b41e7d036`
- **Release tag:** `phone-to-phone-v1.0.0`

## சரிபார்க்கப்பட்ட APK விவரம்

- **கோப்பு:** `Phone-to-Phone-v1.0.0.apk`
- **அளவு:** `78,415,547` bytes
- **SHA-256:** `a85c7651330ee445eca251c71537ff97229646ca540d8fcd940e613b41e7d036`
- **வெளியீட்டு குறிச்சொல்:** `phone-to-phone-v1.0.0`
