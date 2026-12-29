# Ramesh Radio 1.35

## English

- Home-screen widget Play/Previous/Next now start playback through a foreground service, so widget controls work on Android 12–15 even when the app is closed.
- Equalizer gains are now saved with a fixed decimal format, so devices set to comma-decimal locales no longer corrupt saved EQ curves.
- The live station directory no longer follows redirects silently and refuses responses over 2 MiB, keeping station searches bounded and predictable.
- The external-app equalizer no longer re-applies every band level every second when nothing changed, reducing needless wake-ups while other players run.
- Compatible-signature updates can install without uninstalling or clearing data. If the installed version has a different signing key, back up local data first: uninstalling may erase favourites and custom stations.

No physical-device test of this exact candidate was made before publication. It passed CI unit tests, release lint, signed assembly, signer and permission-delta checks; the installed APK was not independently hash-matched, and Play Protect clearance was not verified.

## தமிழ்

- முகப்புத் திரை widget-இன் Play/முந்தைய/அடுத்த கட்டுப்பாடுகள் இனி foreground service மூலம் இயங்கும்; Android 12–15-இல் செயலி மூடியிருந்தாலும் widget வேலை செய்யும்.
- Equalizer gains இனி நிலையான தசம வடிவில் சேமிக்கப்படும்; comma தசம மொழி அமைப்புள்ள சாதனங்களில் சேமித்த EQ வளைவுகள் கெடாது.
- நேரடி நிலைய அடைவு இனி redirects-ஐ அமைதியாகப் பின்தொடராது; 2 MiB-க்கு மேற்பட்ட பதில்கள் மறுக்கப்படும்.
- வெளிப்புற equalizer சேவை, எதுவும் மாறாதபோது ஒவ்வொரு வினாடியும் band அளவுகளை மீண்டும் பயன்படுத்தாது.
- கையொப்பம் பொருந்தினால் நீக்காமல் புதுப்பிக்கலாம். கையொப்பம் மாறுபட்டால் முதலில் தரவைப் பாதுகாக்கவும்; நிறுவல் நீக்கத்தால் உள்ளூர் தரவு அழியலாம்.

வெளியீட்டுக்கு முன் இந்தச் சரியான candidate உண்மையான சாதனத்தில் சோதிக்கப்படவில்லை. CI unit tests, release lint, signed assembly, signer மற்றும் permission-delta சோதனைகளில் தேர்ச்சி பெற்றது; நிறுவிய கோப்பின் hash தனியாகச் சரிபார்க்கப்படவில்லை. Play Protect முடிவு சோதிக்கப்படவில்லை.
