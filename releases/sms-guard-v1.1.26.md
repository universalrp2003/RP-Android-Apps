# SMS Guard 1.1.26 — a received message is read aloud, and on time

**Phone test, 13 December 2026:** the owner installed the test build of this same app source (`SMS-Guard-v1.1.26.apk`, 56,731,287 bytes, SHA-256 `b0ba853f87d564e34f65a13edcce68a92c5e4b089e1e070c0edf7d732547b788`, [test run 49120313755](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49120313755)) over the existing app on their own phone and reported: "Yes its working now". The published file is a new CI build of the same app source, so its bytes differ from the tested file; the published bytes themselves were not installed on a phone before publication.

**Source of this build:** commit [`319ab4b`](https://github.com/universalrp2003/RP-Android-Apps/commit/319ab4bf65904c5c1514235d60e01fada4bc3912). The tag `sms-guard-v1.1.26` points at an earlier commit by mistake (the release workflow did not name a target), so the "Source code" archives attached to the release are the 1.1.25 source. The tag has not been moved.

## What was wrong

Reported by the owner on 13 December 2026 with screenshots: an ICICI Bank debit SMS was shown on the lock screen and was not read aloud; other messages were read aloud a long time after they arrived. Voice was on, quiet hours were not active, and a downloaded voice was selected.

Reading the code found these causes. They were found by reading, not by a log from the phone:

- **Nothing kept the app running while it prepared the voice.** The announcement was handed to a background thread and the incoming-SMS work then ended. With the screen off, Android was free to put the processor back to sleep or to freeze the app while the voice was still being loaded and prepared. The message was then spoken whenever the phone next let the app run — minutes later — or not at all. A downloaded voice takes several seconds to prepare, so it was affected most.
- **The message cancelled its own announcement.** Since 1.1.3, turning the screen on stops the voice so you can read in peace. But the SMS notification itself lights up the lock screen on many phones (MIUI and HyperOS do this by default). The app took that as "the owner is reading" and dropped the announcement before a word was spoken.
- **The phone's own voice was given only 2.5 seconds to start.** When SMS Guard had just been started by the incoming message, a slower start meant silence.
- **Stop did not always stop.** If Stop arrived while a downloaded voice was still being prepared, the audio was played anyway once it was ready. And a clip that failed to play could hold up every later announcement until the app was restarted.

## What changed

- While a message is being read aloud, SMS Guard now keeps the phone awake and shows a small silent notice, **"Reading message aloud"**, with a **Stop** button. The notice says nothing about the message. It appears when the voice starts being prepared and disappears when the announcement ends.
- The lock screen lighting up for the notification no longer cancels the announcement. Turning the screen on, or unlocking, more than four seconds after the message arrived still stops the voice as before.
- The phone's own voice is given up to 8 seconds to start.
- Stop now works while a downloaded voice is being prepared, and a clip that does not play can no longer block later announcements.
- **New on the Controls screen, under the voice settings: "Recent voice announcements".** It lists the last five announcements with the time and what happened: read aloud, read aloud late, stopped because the screen was turned on, not read because a call was in progress, not read because no voice was available, and so on. It also says when the phone's media volume was at zero. Only the time and the result are kept, on the phone; message text is never kept there.

## Two new permissions (no prompt)

- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Android requires them for the "Reading message aloud" notice. Neither shows a permission prompt and neither gives access to any data. They are used only while the voice is being prepared and played.

## Limits

- Announcements still follow the phone's **media volume**. If it is at zero nothing is heard; the new list says so.
- A message that arrives during a phone call is still not read aloud, and is not read later. The new list says so.
- The morning read-out of messages held during quiet hours is started by an ordinary alarm. Android does not always allow the notice for that case; the read-out then runs with the phone kept awake but without the notice.
- An aggressive battery saver can still stop any app. If the list keeps showing "read aloud late", set SMS Guard's battery setting to "No restrictions".

## Update

- This is a normal same-key update over 1.1.20–1.1.25. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- Checked by CI: unit tests, lint, signing, and an Android 15 emulator run in which a synthetic SMS arrives with the screen off and the screen is then woken. The emulator has no sound device, so that run shows the announcement was started and not cancelled; it does not show that a speaker produced sound. That needs the phone.

## தமிழ்

**கைபேசிச் சோதனை, 13 டிசம்பர் 2026:** இதே நிரலின் சோதனைப் பதிப்பை உரிமையாளர் தம் கைபேசியில் ஏற்கெனவே உள்ள செயலியின் மேல் நிறுவி, "இப்போது வேலை செய்கிறது" என்று தெரிவித்தார். வெளியிடப்படும் கோப்பு அதே நிரலிலிருந்து CI புதிதாக உருவாக்கியது; அதனால் அதன் பைட்டுகள் சோதிக்கப்பட்ட கோப்பிலிருந்து வேறுபடும். வெளியிடப்பட்ட கோப்பே வெளியீட்டுக்கு முன் கைபேசியில் நிறுவப்படவில்லை.

**இந்தப் பதிப்பின் மூலநிரல்:** commit `319ab4b`. `sms-guard-v1.1.26` என்ற tag தவறுதலாக முந்தைய commit-ஐக் காட்டுகிறது; அதனால் வெளியீட்டுப் பக்கத்தில் உள்ள "Source code" கோப்புகள் 1.1.25 மூலநிரலாகும். Tag நகர்த்தப்படவில்லை.

**என்ன தவறு இருந்தது**

வங்கிக் குறுஞ்செய்தி பூட்டுத் திரையில் தெரிந்தது, ஆனால் குரலில் வாசிக்கப்படவில்லை; சில செய்திகள் வந்து நீண்ட நேரம் கழித்து வாசிக்கப்பட்டன. நிரலைப் படித்ததில் கண்டறிந்த காரணங்கள்:

- **குரல் தயாராகும் போது செயலியை இயங்க வைக்க எதுவும் இல்லை.** திரை அணைந்திருக்கும் போது Android கைபேசியை மீண்டும் உறங்க வைத்தது அல்லது செயலியை நிறுத்தி வைத்தது. அதனால் செய்தி பல நிமிடங்கள் கழித்து வாசிக்கப்பட்டது, அல்லது வாசிக்கப்படவே இல்லை. பதிவிறக்கிய குரல் தயாராகச் சில வினாடிகள் ஆவதால் அது அதிகம் பாதிக்கப்பட்டது.
- **செய்தியே தன் அறிவிப்பை நிறுத்தியது.** திரையை இயக்கினால் குரல் நிற்கும் (1.1.3 வசதி). ஆனால் பல கைபேசிகளில் குறுஞ்செய்தி அறிவிப்பே பூட்டுத் திரையை ஒளிரச் செய்கிறது. செயலி அதை "உரிமையாளர் படிக்கிறார்" என்று எடுத்துக்கொண்டு, ஒரு சொல் கூடப் பேசும் முன் அறிவிப்பை நிறுத்தியது.
- **கைபேசியின் சொந்தக் குரல் தொடங்க 2.5 வினாடி மட்டுமே கொடுக்கப்பட்டது.**
- **நிறுத்து பொத்தான் எப்போதும் நிறுத்தவில்லை**; இயங்காத ஒரு ஒலித்துண்டு அடுத்த அறிவிப்புகளையும் தடுத்தது.

**என்ன மாறியது**

- செய்தி வாசிக்கப்படும் நேரம் முழுவதும் செயலி கைபேசியை விழிப்பில் வைத்திருக்கும்; **"செய்தி வாசிக்கப்படுகிறது"** என்ற ஓசையற்ற சிறு அறிவிப்பு **நிறுத்து** பொத்தானுடன் தெரியும். அதில் செய்தியின் உள்ளடக்கம் எதுவும் இருக்காது. வாசிப்பு முடிந்ததும் அது மறையும்.
- அறிவிப்புக்காகப் பூட்டுத் திரை ஒளிர்வது இனி வாசிப்பை நிறுத்தாது. செய்தி வந்து நான்கு வினாடிக்குப் பிறகு திரையை இயக்கினால் அல்லது பூட்டைத் திறந்தால் முன்பு போலவே குரல் நிற்கும்.
- கைபேசியின் சொந்தக் குரல் தொடங்க 8 வினாடி வரை கொடுக்கப்படும்.
- குரல் தயாராகும் போதே நிறுத்து பொத்தான் வேலை செய்யும்.
- **கட்டுப்பாடுகள் திரையில் புதியது: "சமீபத்திய குரல் அறிவிப்புகள்".** கடைசி ஐந்து அறிவிப்புகளின் நேரமும் முடிவும் தெரியும்: வாசிக்கப்பட்டது, தாமதமாக வாசிக்கப்பட்டது, திரை இயக்கப்பட்டதால் நிறுத்தப்பட்டது, அழைப்பு நடந்ததால் வாசிக்கப்படவில்லை என்பன போல. கைபேசியின் மீடியா ஒலியளவு பூஜ்ஜியமாக இருந்தால் அதுவும் சொல்லப்படும். நேரமும் முடிவும் மட்டுமே கைபேசியில் சேமிக்கப்படும்; செய்தியின் உள்ளடக்கம் சேமிக்கப்படாது.

**இரண்டு புதிய அனுமதிகள் (கேள்வி எதுவும் வராது)**

- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. "செய்தி வாசிக்கப்படுகிறது" அறிவிப்புக்கு Android இவற்றைக் கோருகிறது. இவை எந்தத் தரவுக்கும் அணுகல் தருவதில்லை.

**வரம்புகள்**

- அறிவிப்புகள் கைபேசியின் **மீடியா ஒலியளவைப்** பின்பற்றும்; அது பூஜ்ஜியமாக இருந்தால் எதுவும் கேட்காது.
- அழைப்பின் போது வரும் செய்தி வாசிக்கப்படாது; பின்னரும் வாசிக்கப்படாது.
- கடுமையான பேட்டரி சேமிப்பு எந்தச் செயலியையும் நிறுத்தலாம். பட்டியலில் "தாமதமாக வாசிக்கப்பட்டது" தொடர்ந்து வந்தால், SMS Guard-இன் பேட்டரி அமைப்பை "கட்டுப்பாடு இல்லை" என மாற்றுங்கள்.

**புதுப்பிப்பு**

- இது 1.1.20–1.1.25 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள், தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் எதுவும் அழிக்கப்படுவதில்லை.
- CI சரிபார்ப்பு: unit tests, lint, கையொப்பம், மற்றும் Android 15 emulator ஓட்டம். Emulator-இல் ஒலி சாதனம் இல்லை; அதனால் ஒலிபெருக்கியில் குரல் கேட்டதா என்பதைக் கைபேசியில் மட்டுமே உறுதிசெய்ய முடியும்.
