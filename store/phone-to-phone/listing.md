# Phone to Phone — Tamilan Store listing

**State: published and listed.** The signed APK, its release page, its exact byte size and its
SHA-256 all exist and are the ones below. The Tamilan Store reads them from the live catalog
(`catalog-v7.json`, entry id `phonetophone`), so the listing and the download cannot drift apart.

- **Display name:** Phone to Phone
- **Tamil name:** தொலைபேசி தொடர்பு
- **Package:** `com.rpideas.phonetophone`
- **Current version:** 1.3.7 (version code 11)
- **Installs over:** 1.0.0, 1.1.0, 1.2.0, 1.3.0, 1.3.1, 1.3.2, 1.3.3, 1.3.4, 1.3.5 and 1.3.6 — same
  signing identity, so it is an ordinary update. Nothing needs uninstalling, and chat history is kept.
- **Category:** Communication
- **Minimum Android:** 10.0 (API 29)

## Verified download coordinates

| Field | Value |
|---|---|
| Release page | https://github.com/universalrp2003/RP-Android-Apps/releases/tag/phone-to-phone-v1.3.7 |
| Asset | `Phone-to-Phone-v1.3.7.apk` |
| Bytes | 74763386 |
| SHA-256 | `2b9030082d6e5bffc1de2f61461d2127e111dca9f491663b465af09079587768` |
| Signed by | the owner-backed fresh-install certificate (`7366d76d…29747d`) |
| Signature scheme | APK Signature Scheme v2 (verified before publication) |
| Candidate run | 52511196528 (built, tested and signed once; published without rebuilding by run 52516175535) |

## Short description

- **English:** Private two-phone chat with voice calls, files and encrypted history.
- **Tamil:** இரண்டு தொலைபேசிகளுக்கான தனிப்பட்ட அரட்டை, குரல் அழைப்பு, கோப்புகள், குறியாக்கிய வரலாறு.

## Long description

- **English:** A separate app for one-to-one chat between two phones. MLS end-to-end encryption
  protects the messages; both people compare a 20-digit safety code when a new phone appears. Send
  text, drawings, voice notes and files, or start a voice call from a verified chat. Received photos,
  videos and files open in this phone's own viewer. Phone to Phone also appears in Android's Share
  sheet. Chat history is encrypted on both phones and is kept for the lifetime you choose (6 hours,
  1 day or 7 days). The Connection check shows which network is in use and who owns every address in
  the route. Nothing is stored on a server. Internet voice media uses direct connections over STUN
  with no TURN relay, so calls can fail on some networks. Messages are not queued while the other
  phone is offline, and there is no group chat. The app has not had an independent security review.
- **Tamil:** இரண்டு தொலைபேசிகளுக்கிடையேயான ஒருவருக்கு ஒருவர் அரட்டைக்கான தனி செயலி. MLS
  end-to-end குறியாக்கம் செய்திகளைப் பாதுகாக்கிறது; புதிய தொலைபேசி தோன்றும்போது இருவரும் 20 இலக்க
  பாதுகாப்புக் குறியீட்டை ஒப்பிடுவர். உரை, வரைபடம், குரல் குறிப்பு, கோப்புகளை அனுப்பலாம்; சரிபார்த்த
  அரட்டையிலிருந்து குரல் அழைப்பைத் தொடங்கலாம். பெறப்பட்ட படம், காணொளி, கோப்புகள் இந்தத் தொலைபேசியின்
  சொந்த பார்வையில் திறக்கும். Android Share பட்டியலிலும் Phone to Phone இடம்பெறும். அரட்டை வரலாறு
  இரு தொலைபேசிகளிலும் குறியாக்கப்பட்டு, நீங்கள் தேர்ந்தெடுக்கும் காலத்திற்கு (6 மணி, 1 நாள், 7 நாள்)
  வைக்கப்படும். எந்தச் சேவையகத்திலும் எதுவும் சேமிக்கப்படுவதில்லை. TURN relay இல்லாததால் சில
  வலையமைப்புகளில் அழைப்பு தோல்வியடையலாம். மறு தொலைபேசி ஆஃப்லைனில் இருக்கும்போது செய்திகள் காத்திருக்காது;
  குழு அரட்டை இல்லை. சுயாதீனப் பாதுகாப்பு ஆய்வு செய்யப்படவில்லை.

## What changed in 1.3.3

A received file opens in the phone's own viewer (Open and Share on the arrived file); Phone to Phone
appears in Android's Share sheet for text, pictures, video, audio and files; the Connection check
says which network is carrying traffic and what the open chat does about a Wi-Fi/mobile-data switch;
the route is drawn as one real path from this phone to the other with each hop's address and owner;
and the notification/Xiaomi paragraph in Settings moved behind a drop-down.

## Permissions to disclose

INTERNET; foreground service for the connection and for a call in progress; notifications;
microphone, only when the person starts a voice call; the Android document picker for attachments;
camera only when the person switches screenshots on. No contacts, SMS, location or storage-wide
access.

## Screenshots

Eleven real screens, the owner's own Phone to Phone 1.3.3 captures, already published:

1. This phone's chat list, with remembered phones and their online status
2. Start or join a chat with an invitation code
3. Settings — 6 hours / 1 day / 7 days and the notification tones
4. Settings — About Phone to Phone 1.3.3, Freeze and Start on restart
5. Settings — screenshots, chat-request notifications and readiness
6. Chat with a drawn message and a text message
7. A call where the other phone requested loudspeaker
8. A connected two-way video call
9. The route your messages take, hop by hop
10. Who owns each address
11. Connection check with every address labelled

Full-size files are in `site/images/phone-to-phone/01-phones.jpg` … `11-connection-check.jpg`;
the Store app carries 720 px copies as `phonetophone-1.jpg` … `phonetophone-11.jpg` and reaches
them through `screenshots/index.json`. The crop method and the exact bytes are recorded in
`docs/phone-to-phone-1.3.3-gallery-review.json`, and `tools/verify_live_three_releases.py`
byte-checks all eleven against the deployed site after every deploy.

Nothing was redacted: the app itself already masks the public address (`117.231.166.x`). The
other addresses in the Connection check are this phone's private LAN address, its gateway, the
Cloudflare relay addresses and the NextDNS resolvers — all public infrastructure, not personal
data. Phone names visible in screen 1 are the owner's own names for their own phones.
