# Oor Arivippu 1.1.27

- Voice announcements are more reliable: each announcement now keeps its own place in line, so a new announcement can never cancel the hearing of one already playing, and the sound focus is always handed back afterwards. If the voice engine refuses an announcement, the app says so in its delivery log instead of staying silent about it.
- Tracking starts more safely: if Android refuses to start the tracking service (for example after a restart without background location permission), tracking now switches itself off cleanly instead of the app stopping unexpectedly.
- The weather check can no longer get stuck on "checking…" — if anything goes wrong partway, the busy state always clears and a fresh check can run.
- The ball compass rotates more smoothly on newer Android versions and no longer looks up the screen service on every sensor reading.
- The app now explicitly refuses plain (unencrypted) internet connections; all network use is encrypted HTTPS only.
- Install over your current app without uninstalling, to retain local data and settings; uninstalling may erase them.
- This exact build has not been installed on a phone yet; it passed automated unit tests and lint in CI.

## தமிழ்

- குரல் அறிவிப்புகள் நம்பகமானவை: ஒவ்வொரு அறிவிப்பும் தனது இடத்தைத் தக்கவைத்துக் கொள்ளும்; புதிய அறிவிப்பு ஏற்கனவே ஒலித்துக் கொண்டிருப்பதை நிறுத்தாது, ஒலி கவனம் எப்போதும் திரும்பக் கொடுக்கப்படும். குரல் இயந்திரம் அறிவிப்பை மறுத்தால், அது பதிவில் குறிப்பிடப்படும்.
- கண்காணிப்புத் தொடக்கம் பாதுகாப்பானது: ஆண்ட்ராய்டு கண்காணிப்புச் சேவையைத் தொடங்க மறுத்தால் (எடுத்துக்காட்டாக, பின்னணி இருப்பிட அனுமதி இல்லாமல் மறுதொடக்கம்), கண்காணிப்பு தானாகவே சுத்தமாக அணைந்துவிடும்; செயலி எதிர்பாராத விதமாக நிற்காது.
- வானிலைச் சரிபார்ப்பு இனி "சரிபார்க்கிறது…" என்ற நிலையில் சிக்காது — இடையில் எதுவும் தவறானாலும் பிஸி நிலை எப்போதும் நீங்கி, புதிய சரிபார்ப்பு நடக்கும்.
- பந்து திசைகாட்டி புதிய ஆண்ட்ராய்டு பதிப்புகளில் மென்மையாகச் சுழலும்; ஒவ்வொரு சென்சார் அளவீட்டிலும் திரைச் சேவை தேடப்படாது.
- செயலி இனி மறைகுறியாக்கப்படாத இணைய இணைப்புகளைத் தெளிவாக மறுக்கிறது; அனைத்து பிணையப் பயன்பாடும் மறைகுறியாக்கப்பட்ட HTTPS மட்டுமே.
- அமைப்புகளைப் பாதுகாக்க, செயலியை நீக்காமல் புதிய பதிப்பை நிறுவவும்.
