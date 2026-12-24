# Secret Message 1.3.0

This release makes phone-to-phone connections and file sharing more reliable, and explains network problems more clearly when a call or message cannot get through.

**Not independently security-reviewed.** No outside security expert has reviewed this app, and the mls-rs library has not had a full third-party audit. Do not rely on it where your safety depends on secrecy.

## What's new

- **Network diagnostics:** TURN settings are remembered on the phone, and the app reports the network evidence it actually observed (including clearer STUN/TURN probe failures) so a failed connection is easier to explain.
- **Attachments:** files are bound to the active verified session before sending, delivered attachments are retained, the saved-file queue offers a peer-bound retry, and attachments open on demand instead of loading everything up front.
- **Recovery:** chats and downloads recover after network handovers and app restarts, and temporary viewer files are kept until you return to the app.
- **Calls:** video calls work without a camera, background video invitations are handled, full-screen calls keep icon-only voice controls, and TV video calls can use system audio routing.
- **Message expiry:** expiry is bound to the sender, and one damaged item no longer blocks the expiry sweep for the rest.
- Calculator mode, message lifetimes, relay behaviour and Android permissions are unchanged from 1.2.0.

## What the relay can see

Both phones' IP addresses, connection times and traffic sizes, and the start of each session before the safety-code check (invite token, device IDs and public keys). It cannot read messages, drawings or pictures. The relay forwards bytes and does not keep a chat history; connection metadata remains visible to the relay operator and Cloudflare's account-level service statistics may exist.

## Install and verification

`Secret-Message-v1.3.0.apk` supports Android 8.0 (API 26) or newer. Build, unit tests, signing checks and the Android 15 emulator smoke test run in CI before publication. The owner installed this release on one phone on 24 December 2026 and exchanged messages and a drawing successfully; the published APK was rebuilt from the identical source tree and its digest was verified in the publishing run.

Version 1.3.0 / code 8.

## தமிழ்

# இரகசிய செய்தி (Secret Message) 1.3.0

இந்தப் பதிப்பு தொலைபேசிக்குத் தொலைபேசி இணைப்புகளையும் கோப்புப் பகிர்வையும் நம்பகமாக்குகிறது; அழைப்பு அல்லது செய்தி செல்லாதபோது வலையமைப்புச் சிக்கலைத் தெளிவாக விளக்குகிறது.

**சுயாதீனப் பாதுகாப்பு மதிப்பாய்வு செய்யப்படவில்லை.** வெளிப்புறப் பாதுகாப்பு நிபுணர் யாரும் இந்தச் செயலியை மதிப்பாய்வு செய்யவில்லை; mls-rs நூலகத்திற்கும் முழுமையான மூன்றாம் தரப்புத் தணிக்கை செய்யப்படவில்லை. உங்கள் பாதுகாப்பு ரகசியத்தன்மையைச் சார்ந்த சூழலில் இதை நம்ப வேண்டாம்.

## புதியவை

- **வலையமைப்புக் கண்டறிதல்:** TURN அமைப்புகள் தொலைபேசியில் நினைவில் வைக்கப்படுகின்றன; STUN/TURN சோதனைத் தோல்விகள் உட்பட உண்மையில் கண்டறிந்த வலையமைப்புச் சான்றுகளைச் செயலி தெரிவிக்கிறது.
- **இணைப்புகள்:** கோப்புகள் அனுப்புவதற்கு முன் செயலிலுள்ள சரிபார்க்கப்பட்ட அமர்வுடன் பிணைக்கப்படுகின்றன; வந்தடைந்த இணைப்புகள் தக்கவைக்கப்படுகின்றன; சேமித்த கோப்பு வரிசையில் மீண்டும் முயலும் வசதி உள்ளது; இணைப்புகள் தேவைப்படும்போது மட்டும் திறக்கும்.
- **மீட்பு:** வலையமைப்பு மாற்றங்கள் மற்றும் செயலி மறுதொடக்கங்களுக்குப் பிறகு அரட்டைகளும் பதிவிறக்கங்களும் மீட்கப்படும்.
- **அழைப்புகள்:** கேமரா இல்லாமல் காணொளி அழைப்புகள் செயல்படும்; பின்னணி காணொளி அழைப்புகள் கையாளப்படும்; முழுத்திரை அழைப்பில் குரல் கட்டுப்பாடுகள் சின்னங்களாகவே இருக்கும்.
- **செய்தி காலாவதி:** காலாவதி அனுப்புநருடன் பிணைக்கப்பட்டுள்ளது; ஒரு சேதமடைந்த உருப்படி மற்றவற்றின் காலாவதியைத் தடுக்காது.
- Calculator பயன்முறை, செய்தி ஆயுள், relay நடத்தை மற்றும் Android அனுமதிகளில் 1.2.0 இலிருந்து மாற்றமில்லை.

## Relay காணக்கூடியவை

இரு தொலைபேசிகளின் IP முகவரிகள், இணைப்பு நேரங்கள், போக்குவரத்து அளவுகள், பாதுகாப்புக் குறியீட்டைச் சரிபார்ப்பதற்கு முன் ஒவ்வொரு அமர்வின் தொடக்கத் தகவல்கள் (அழைப்பு token, சாதன ID-கள், பொது விசைகள்) relay-க்கு தெரியும். செய்தி, வரைபடம் அல்லது படங்களை அது படிக்க முடியாது. Relay தரவை முன்னனுப்புகிறது; அரட்டை வரலாற்றைச் சேமிப்பதில்லை. இணைப்பு விவரங்கள் relay இயக்குநருக்குத் தெரியும்; Cloudflare கணக்கு நிலை சேவைப் புள்ளிவிவரங்களும் இருக்கலாம்.

`Secret-Message-v1.3.0.apk` Android 8.0 (API 26) அல்லது புதிய பதிப்பை ஆதரிக்கிறது. உரிமையாளர் இந்தப் பதிப்பை 24 டிசம்பர் 2026 அன்று ஒரு தொலைபேசியில் நிறுவி, செய்திகளையும் ஒரு வரைபடத்தையும் வெற்றிகரமாகப் பரிமாறினார்.

பதிப்பு 1.3.0 / code 8.

## Verified APK Checksum (`universalrp2003/RP-Android-Apps`)

- **Official Website:** <https://universalrp2003.github.io/RP-Android-Apps/>
- **Direct Download:** [`Secret-Message-v1.3.0.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.3.0/Secret-Message-v1.3.0.apk)
- **Exact Size:** `78,801,832` bytes
- **SHA-256:** `5326ddee64c14c8555402b98174cbc3b9dad88b1cb7a481d395b1e45408bbc31`
