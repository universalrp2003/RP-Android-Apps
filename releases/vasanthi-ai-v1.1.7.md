# Vasanthi AI 1.1.7

## Fixes: switches that take effect, speech that recovers, a cleaner foreground service

- The **Speech recognition** and **Sound naming** switches on the main screen now talk to the running service: flipping one while listening or while the floating panel is up applies the new combination at once, instead of only taking effect the next time listening starts. The line under the switches now shows the real recognition state — including "no network", "microphone busy" and "no recogniser" — instead of a fixed note.
- Speech recognition now recovers by itself from temporary faults. A phone with no network, or a microphone held by another app, no longer ends recognition with a "no recogniser" message after a few failures: the real reason stays on screen, retries slow down (capped, so it never waits longer than about fifteen seconds between tries) and recognition resumes on its own when the network or the microphone comes back. This backoff now also applies while sound naming is off, and a recogniser that never answers is cancelled and retried instead of sticking.
- Notification volume under Do Not Disturb no longer matters: the recogniser's beeps are silenced and restored stream by stream, so one stream refusing (notification sound under DND) can no longer stop the music stream from being silenced or skip the restore of the others.
- The foreground service starts and pauses more correctly: a failure to enter the foreground at startup now stops the service cleanly instead of leaving it running without a notification, pausing updates the existing notification in place (as Android 14 requires), and turning listening on from the notification works from the background.
- The sound model file handle is now closed after loading, Tamil translation retries are tidier and can try again after a failed start-up download (instead of giving up for good when the phone was offline), sound levels and history updates from the capture thread are applied on the main thread, and the history file is written atomically so an interrupted write can no longer corrupt it.
- The app now declares that it never uses unencrypted (cleartext) traffic, and the About section is the shared RP Ideas one used by every app in the suite.

## Installing

- Same package `com.universalrp.vasanthi` and the same signing key as 1.1.6, so this is an in-place update: install over 1.1.6 and keep going. Do not uninstall first; uninstalling may erase local data (history and settings).
- Phones still on 1.1.4 or earlier (the original key) cannot update in place and need a fresh install; see the 1.1.5 note for that one-time step.

## Testing limits

- **Not yet installed on a phone.** This release was built and verified by CI (unit tests plus a release build with the correct signing key and version) but has not been installed on a physical phone; recognition behaviour, the floating panel and the Do Not Disturb volume behaviour on a specific phone cannot be proven from CI. The published APK is built by the publish workflow from the same source.

## தமிழ்

- **நிறுவல்:** அதே தொகுப்பு `com.universalrp.vasanthi`, 1.1.6-இன் அதே கையொப்பம்; எனவே இது நேரடிப் புதுப்பிப்பு ஆகும்: 1.1.6 மீது நிறுவவும். முதலில் நீக்க வேண்டாம்; நீக்கினால் உள்ளூர்த் தரவு (வரலாறு, அமைப்புகள்) அழியலாம்.
- 1.1.4 அல்லது அதற்கு முந்தைய பதிப்பில் (பழைய கையொப்பம்) இருக்கும் தொலைபேசிகள் நேரடியாகப் புதுப்பிக்க முடியாது; அந்த ஒருமுறைப் படிக்கு 1.1.5 குறிப்புகளைப் பார்க்கவும்.
- முதன்மைத் திரையில் உள்ள **பேச்சு அறிதல்**, **ஒலி அறிதல்** மாறுகோடுகள் இப்போது இயங்கும் சேவையுடன் பேசும்: கேட்கும்போதோ மிதக்கும் சாளரம் திறந்திருக்கும்போதோ அவற்றை மாற்றினால் புதிய அமைப்பு உடனே செயல்படும், அடுத்த முறை கேட்கத் தொடங்கும் வரை காத்திருக்க வேண்டியதில்லை. மாறுகோடுகளின் கீழ் உள்ள வரி இப்போது நிலையான குறிப்புக்குப் பதிலாக உண்மையான அறிதல் நிலையைக் காட்டும் — இணையம் இல்லை, மைக்ரோஃபோன் பிசி, அறிதல் கருவி இல்லை ஆகியவை உட்பட.
- பேச்சு அறிதல் இப்போது தற்காலிகத் தவறுகளிலிருந்து தானாக மீளும். இணையம் இல்லாத தொலைபேசி அல்லது வேறு செயலி பிடித்திருக்கும் மைக்ரோஃபோன் இனி சில முறை தோல்வியடைந்த பிறகு "அறிதல் கருவி இல்லை" எனக் காட்டி நிற்காது: உண்மையான காரணம் திரையில் இருக்கும், முயற்சிகள் மெதுவாகும் (ஒரு கட்டத்துடன் — இரண்டு முயற்சிகளுக்கு இடையே சுமார் பதினைந்து வினாடிக்கு மேல் காத்திருக்காது), இணையமோ மைக்ரோஃபோனோ திரும்பியதும் அறிதல் தானாகத் தொடரும். இந்த மீள்-தாமதம் ஒலி அறிதல் அணைந்திருக்கும்போதும் பொருந்தும், பதிலே அளிக்காத அறிதல் கருவி ரத்துசெய்யப்பட்டு மீண்டும் முயற்சிக்கப்படும்.
- தொந்தரவு செய்யாதே (DND) அடியில் அறிவிப்பு ஒலி இனி ஒரு பிரச்சினை அல்ல: அறிதல் ஒலி (பீப்) ஒவ்வொரு ஒலி ஓட்டமாகத் தனித்தனியே அமைதிப்படுத்தப்பட்டுத் திரும்பக் கொண்டுவரப்படும், எனவே ஒரு ஓட்டம் மறுத்தால் (DND-இல் அறிவிப்பு ஒலி) இசை ஓட்டம் அமைதிப்படாமல் போவதோ மற்றவை திரும்பக் கொண்டுவரப்படாமல் போவதோ நடக்காது.
- முன்னணிச் சேவை இப்போது சரியாகத் தொடங்கிப் பொறுத்திருக்கும்: தொடக்க நேரத்தில் முன்னணிக்கு வருவது தோல்வியடைந்தால் சேவை அறிவிப்பு இன்றி இயங்கிக்கொண்டிருக்காமல் சுத்தமாக நிற்கும், இடைநிறுத்தும்போது இருக்கும் அறிவிப்பு Android 14 கேட்பது போல இடத்திலேயே புதுப்பிக்கப்படும், அறிவிப்பிலிருந்து கேட்பதைத் தொடங்குவது பின்னணியிலிருந்தும் இயங்கும்.
- ஒலி மாதிரிக் கோப்புக் கையாளி ஏற்றிய பிறகு இப்போது மூடப்படும், தமிழ் மொழிபெயர்ப்பு மீள் முயற்சிகள் சுத்தமாகி தொடக்கத்தில் தரவிறக்கம் தோல்வியடைந்த பிறகும் மீண்டும் முயலும் (தொலைபேசி இணையமின்றி இருந்ததால் நிரந்தரமாகக் கைவிடப்படாது), காப்டர் த்ரெட்டிலிருந்து வரும் ஒலி அளவும் வரலாற்றுப் புதுப்பிப்பும் முதன்மைத் த்ரெட்டில் பயன்படும், வரலாற்றுக் கோப்பு அணுவாக எழுதப்படும் — எனவே நடுவில் நிறுத்தப்பட்ட எழுதல் வரலாற்றைக் கெடுக்காது.
- பயன்பாடு மறையாக்கமற்ற (cleartext) போக்குவரத்தை ஒருபோதும் பயன்படுத்தாது என அறிவிக்கிறது, மற்றும் "பற்றி" பிரிவு இப்போது எல்லா RP Ideas பயன்பாடுகளும் பயன்படுத்தும் பகிரப்பட்ட பிரிவே.
- **இன்னும் தொலைபேசியில் நிறுவப்படவில்லை.** இந்த வெளியீடு CI-இல் உருவாக்கப்பட்டுச் சரிபார்க்கப்பட்டது (அலகுத் தேர்வுகள், சரியான கையொப்பம் மற்றும் பதிப்புடன் வெளியீட்டு உருவாக்கம்), ஆனால் உண்மையான தொலைபேசியில் நிறுவப்படவில்லை; உங்கள் தொலைபேசியில் அறிதல் நடத்தை, மிதக்கும் சாளரம், DND ஒலி நடத்தை ஆகியவற்றை CI நிரூபிக்க முடியாது. வெளியிடப்படும் APK அதே மூலத்திலிருந்து வெளியீட்டுப் பணிப்பாய்வால் உருவாக்கப்படுகிறது.
