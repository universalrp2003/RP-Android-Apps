# Elderly Launcher 1.9 — torch, calls and favourites fixes

- **Torch without a camera permission.** The torch button no longer asks for the CAMERA permission: Android's torch control does not need it, so the light toggles immediately. The button also stays truthful — it follows the phone's real flashlight state, including changes made outside the launcher. The unused FLASHLIGHT and CAMERA permissions were removed from the app.
- **Calls that survive odd numbers.** Emergency and favourite numbers are now handed to the phone in a form that keeps `#` and `*` intact, and a blank number can no longer produce an empty failed call.
- **No more duplicate favourites.** Contacts are compared by their digits only, so "98400 12345" and "9840012345" are recognised as the same person, and a contact whose number has no digits is skipped instead of saved.
- **Fewer permissions, no cleartext.** The unused POST_NOTIFICATIONS permission was removed (the launcher posts no notifications), and network traffic is HTTPS-only. The launcher is listed honestly as an online app: it checks the official website once a day for public release metadata.
- Update normally without uninstalling or clearing data; uninstalling can erase local data. Existing favourites and the Home role are retained. No independently verified physical test of these exact bytes; tested on an Android 15 emulator.

No physical-device test was performed for this exact release.

## தமிழ்

- **கேமரா அனுமதி இல்லாமல் விளக்கு.** விளக்குப் பொத்தான் இனி CAMERA அனுமதியைக் கேட்காது: Android-இன் விளக்குக் கட்டுப்பாட்டுக்கு அது தேவையில்லை, எனவே ஒளி உடனடியாக மாறும். பொத்தான் உண்மையான நிலையையும் பின்பற்றும் — வெளியில் செய்யப்படும் மாற்றங்களையும் அறியும். பயன்படாத FLASHLIGHT மற்றும் CAMERA அனுமதிகள் நீக்கப்பட்டன.
- **விசித்திர எண்களிலும் வேலை செய்யும் அழைப்புகள்.** அவசர மற்றும் விருப்ப எண்கள் இனி `#` மற்றும் `*` குறிகள் சிதையாமல் கைபேசியிடம் ஒப்படைக்கப்படும், காலி எண் வெற்று அழைப்பை உருவாக்காது.
- **இனி நகல் விருப்பங்கள் இல்லை.** தொடர்புகள் அவற்றின் இலக்கங்களால் மட்டுமே ஒப்பிடப்படும், எனவே "98400 12345" மற்றும் "9840012345" ஒரே நபராக அறியப்படும், இலக்கம் இல்லாத தொடர்பு சேமிக்கப்படாமல் தவிர்க்கப்படும்.
- **குறைந்த அனுமதிகள், cleartext இல்லை.** பயன்படாத POST_NOTIFICATIONS அனுமதி நீக்கப்பட்டது (தொடக்கி அறிவிப்புகளை அனுப்பாது), இணையப் போக்குவரத்து HTTPS மட்டுமே. தொடக்கி நேர்மையாக இணையச் செயலியாகப் பட்டியலிடப்படுகிறது: பொதுப் பதிப்புத் தகவலுக்காக அதிகாரப்பூர்வ இணையதளத்தை நாளுக்கு ஒருமுறை சரிபார்க்கிறது.
- நீக்காமலும் தரவை அழிக்காமலும் வழக்கம்போல் புதுப்பிக்கவும்; நீக்கினால் உள்ளூர் தரவு அழியலாம். ஏற்கனவே உள்ள விருப்பங்களும் முகப்புப் பாத்திரமும் தக்கவைக்கப்படும். இந்தக் கோப்பு நேரடி கைப்பேசியில் தனியாகச் சோதிக்கப்படவில்லை; Android 15 மாதிரிச் சாதனத்தில் சோதிக்கப்பட்டது.

இந்தப் பதிப்பு உண்மையான கைபேசியில் இன்னும் சோதிக்கப்படவில்லை.
