# SMS Guard 1.1.20 — About text matches the app after the finance and cloud-voice removal

## What changed

- Two leftover About lines from before 1.1.19 are corrected. The app description no longer claims "heuristic finance tracking" (the finance features were removed in 1.1.19), and the SMS-only privacy card no longer says cloud voice needs separate consent (the cloud voice engine was removed in 1.1.19). The privacy card now states that voice announcements use the phone's built-in speech engine.
- Nothing else changed. All the 1.1.19 modifications stand: the finance tab and its engine wiring are gone, the cloud HD voice engine and consent UI are gone, unsafe links open behind a warning with **Open Anyway (Risky)** instead of ever being fully blocked, and the white/regular light theme stays the default while the dark theme remains an optional choice.
- Kept exactly as before: Read Full Normal SMS, Short Announcement for Every SMS, Mute Promotional (-P), Silence Data/Balance/Validity Service SMS, the Voice Announcement master switch, Announce Sender Name Only, Announce OTP sender only, and Blocked & Muted Senders.

## Update

- This is a normal same-key update over 1.1.19. Install the new APK on top; do not uninstall — update without uninstalling or clearing data: no messages, preferences or blocked-sender lists are cleared and no local data is lost.
- No new permissions were added. The existing message-reading permissions are unchanged, and Play Protect must stay enabled.
- The exact 1.1.20 bytes were **not installed on a phone**. They passed the full JVM unit suite, release lint, signing, badging and the localization checks only; no physical-device test was run for these bytes.

## தமிழ்

- 1.1.19-க்கு முன் இருந்த இரண்டு மீதமுள்ள அறிமுகக் குறிப்புகள் சரிசெய்யப்பட்டன. செயலி விளக்கம் இனி "heuristic finance tracking" எனக் கூறவில்லை (நிதி அம்சங்கள் 1.1.19-இல் நீக்கப்பட்டன), மேலும் SMS-only தனியுரிமை அட்டை இனி கிளவுட் குரலுக்கு தனி ஒப்புதல் தேவை எனக் கூறவில்லை (கிளவுட் குரல் இயந்திரம் 1.1.19-இல் நீக்கப்பட்டது). அறிவிப்புக் குரல் போனின் உள்ளமைந்த பேச்சு எந்திரத்தைப் பயன்படுத்துகிறது என்று தனியுரிமை அட்டை இப்போது கூறுகிறது.
- வேறு எதுவும் மாறவில்லை. 1.1.19 மாற்றங்கள் அனைத்தும் நிலைத்திருக்கின்றன: நிதித் தாவல் மற்றும் அதன் இயந்திர இணைப்புகள் நீக்கப்பட்டன, கிளவுட் HD குரல் இயந்திரம் மற்றும் ஒப்புதல் UI நீக்கப்பட்டன, ஆபத்தான இணைப்புகள் **Open Anyway (Risky)** வழங்கும் எச்சரிக்கையின் பின்னரே திறக்கப்படுகின்றன, வெண்மை இயல்புநிலை ஒளிக் கருப்பொருள் இயல்புநிலையாகத் தொடர்கிறது.
- முன்பு இருந்தபடியே தக்கவைக்கப்பட்டவை: Read Full Normal SMS, Short Announcement for Every SMS, Mute Promotional (-P), Silence Data/Balance/Validity Service SMS, Voice Announcement முதன்மை சுவிட்ச், Announce Sender Name Only, Announce OTP sender only, மற்றும் Blocked & Muted Senders.
- இது 1.1.19 மீது ஒரே கையொப்பத்தில் இயங்கும் வழக்கமான புதுப்பிப்பு. புதிய APK-ஐ மேலே நிறுவவும்; நிறுவலை நீக்க வேண்டாம் — without uninstalling or clearing data: செய்திகள், விருப்பத்தேர்வுகள் அல்லது தடுக்கப்பட்ட அனுப்புநர் பட்டியல்கள் அழிக்கப்படுவதில்லை.
- புதிய அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை. இருக்கும் செய்தி வாசிப்பு அனுமதிகள் மாறாமல் இருக்கின்றன, Play Protect இயக்கத்தில் இருக்க வேண்டும்.
- 1.1.20 இறுதி கோப்புகள் **கைபேசியில் நிறுவப்படவில்லை**. முழு JVM unit suite, release lint, கையொப்பம், badging மற்றும் localization சோதனைகள் மட்டுமே கடந்தன; இந்தக் கோப்புகளுக்கு உடல் சாதனச் சோதனை நடத்தப்படவில்லை.
