# SMS Guard 1.1.19 — finance features removed, cloud voice removed, warning-first unsafe links, white default theme

## What changed

- The finance tab is gone. Finance Calculation, Finance Privacy Lock, the monthly-spend card, the transaction ledger and the finance engine wiring were all removed from the app. SMS Guard no longer reads messages to calculate bank or UPI spending.
- Online HD (cloud) voice is gone. The cloud speech engine, the cloud consent storage and its consent screens were removed. Every announcement now uses the phone's built-in system voice only; no message text or audio is ever sent out of the phone to be spoken.
- Unsafe links open behind a warning instead of a hard block. The warning shows the full destination and offers **Open Anyway (Risky)**, so a risky link can always be opened after the warning — links are never fully blocked, because a blocked link cannot be opened even when it is a good one.
- The app now defaults to the white/regular light theme, the same look as Oor Arivippu. The dark theme stays available as an optional choice in settings and is never removed.
- Kept exactly as before: Read Full Normal SMS, Short Announcement for Every SMS, Mute Promotional (-P), Silence Data/Balance/Validity Service SMS, the Voice Announcement master switch, Announce Sender Name Only, Announce OTP sender only, and Blocked & Muted Senders.

## Update

- This is a normal same-key update over 1.1.18. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost. First launch rebuilds the short announcement list once in the background.
- No new permissions were added. The removed features take their data paths with them; the existing message-reading permissions are unchanged, and Play Protect must stay enabled.
- The exact 1.1.19 bytes were **not installed on a phone**. They passed the full JVM unit suite, release lint, signing, badging and the Android 35 default-role emulator checks only; no physical-device test was run for these bytes.

## தமிழ்

- நிதித் தாவல் நீக்கப்பட்டது. Finance Calculation, Finance Privacy Lock, மாதாந்திர செலவு அட்டை, பரிவர்த்தனை பட்டியல் மற்றும் நிதி இயந்திர இணைப்புகள் முழுவதும் செயலியிலிருந்து அகற்றப்பட்டன. வங்கி அல்லது UPI செலவைக் கணக்கிட SMS Guard இனி செய்திகளைப் படிப்பதில்லை.
- ஆன்லைன் HD (கிளவுட்) குரல் நீக்கப்பட்டது. கிளவுட் பேச்சு இயந்திரம், கிளவுட் ஒப்புதல் சேமிப்பு மற்றும் அதன் ஒப்புதல் திரைகள் அகற்றப்பட்டன. ஒவ்வொரு அறிவிப்பும் இப்போது கைப்பேசியின் உள்ளமைந்த கணினிக் குரலை மட்டுமே பயன்படுத்துகிறது; பேசுவதற்கு செய்தி உரையோ ஒலியோ கைப்பேசிக்கு வெளியே அனுப்பப்படுவதில்லை.
- ஆபத்தான இணைப்புகள் முழுமையாகத் தடுக்கப்படாமல், ஒரு எச்சரிக்கையின் பின்னரே திறக்கப்படுகின்றன. எச்சரிக்கை முழு இலக்கைக் காட்டி **Open Anyway (Risky)** வழங்குகிறது; நல்ல இணைப்பு ஒன்று தடுக்கப்பட்டால் அதைத் திறக்கவே முடியாது என்பதால், எச்சரிக்கைக்குப் பின் எப்போதும் திறக்க முடியும்.
- செயலி இப்போது Oor Arivippu போன்றவொரு வெண்மையான இயல்புநிலை ஒளிக் கருப்பொருளில் தொடங்குகிறது. இருண்ட கருப்பொருள் அமைப்புகளில் விருப்பத் தேர்வாகத் தொடர்கிறது; அது ஒருபோதும் நீக்கப்படுவதில்லை.
- முன்பு இருந்தபடியே தக்கவைக்கப்பட்டவை: Read Full Normal SMS, Short Announcement for Every SMS, Mute Promotional (-P), Silence Data/Balance/Validity Service SMS, Voice Announcement முதன்மை சுவிட்ச், Announce Sender Name Only, Announce OTP sender only, மற்றும் Blocked & Muted Senders.
- இது 1.1.18 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை. முதல் திறப்பில் குறுகிய அறிவிப்புப் பட்டியல் பின்னணியில் ஒருமுறை மீண்டும் உருவாக்கப்படும்.
- புதிய அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. நீக்கப்பட்ட அம்சங்கள் தங்கள் தரவுப் பாதைகளுடன் செல்கின்றன; இருக்கும் செய்தி வாசிப்பு அனுமதிகள் மாறாமல் இருக்கின்றன, Play Protect இயக்கத்தில் இருக்க வேண்டும்.
- 1.1.19 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. முழு JVM unit test, release lint, கையொப்பம், badging மற்றும் Android 35 default-role emulator சோதனைகள் மட்டுமே கடந்தன; இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
