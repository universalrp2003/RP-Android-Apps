# Phone to Phone — Tamilan Store listing draft

**State: not published; do not add to a live catalog or show an install button yet.** The signed release APK, release tag, exact byte size, SHA-256 and required real-phone checks do not exist yet. A live Tamilan Store entry requires those verified coordinates, followed by a compatible Store catalog update; never use a guessed URL, placeholder digest or debug APK.

- **Display name:** Phone to Phone
- **Package:** `com.rpideas.phonetophone`
- **Initial version planned:** 1.0.0 (version code 1)
- **Category:** Communication
- **Short description (English):** Private two-phone chat with voice calls and file attachments.
- **Short description (Tamil):** இரண்டு தொலைபேசிகளுக்கான தனிப்பட்ட அரட்டை, குரல் அழைப்பு, கோப்பு இணைப்புகள்.
- **Long description (English):** A separate app for one-to-one chat, voice calls and file attachments between two phones. Compare the safety code before trusting a new device. Internet voice media uses direct connections with STUN; there is no TURN media relay, so calls can fail on some networks. The first version does not include video calls or request camera access. The app has not had an independent security review. No offline message queue or group chat.
- **Long description (Tamil):** இரண்டு தொலைபேசிகளுக்கிடையேயான தனி ஒருவருக்கு ஒருவர் அரட்டை, குரல் அழைப்பு, கோப்பு இணைப்புகள். புதிய சாதனத்தை நம்புவதற்கு முன் பாதுகாப்புக் குறியீட்டை ஒப்பிடுங்கள். இணைய குரல் ஊடகம் STUN உதவியுடன் நேரடி இணைப்பைப் பயன்படுத்துகிறது; TURN relay இல்லாததால் சில வலையமைப்புகளில் அழைப்பு தோல்வியடையலாம். முதல் பதிப்பில் காணொளி அழைப்பும் கேமரா அணுகலும் இல்லை. சுயாதீனப் பாதுகாப்பு ஆய்வு செய்யப்படவில்லை. ஆஃப்லைன் செய்தி வரிசையோ குழு அரட்டையோ இல்லை.
- **Official guide / About:** https://universalrp2003.github.io/RP-Android-Apps/phone-to-phone-guide.html
- **App module source:** https://github.com/universalrp2003/RP-Android-Apps/tree/main/secretmessage/phone-to-phone
- **Shared communication source:** https://github.com/universalrp2003/RP-Android-Apps/tree/main/secretmessage/wifi-test
- **Package permissions to disclose:** INTERNET, foreground-service/notification and background-ready features, microphone (person initiated), document-picker attachment flow. Camera must remain absent in v1.

Before catalog inclusion: finish the signed release build and package/permission tests; exercise the signed candidate on real phones for chat, invites, identity comparison, voice, attachments, background behavior, Wi-Fi/mobile-data limitations and fresh install; record exact candidate artifact provenance; obtain owner acceptance of those test results; publish without rebuilding the approved bytes; then update Tamilan Store, the website catalog, digests and release receipts from the exact published APK metadata.
