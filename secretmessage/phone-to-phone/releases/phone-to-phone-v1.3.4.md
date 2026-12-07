# Phone to Phone 1.3.4

- Completed file downloads and voice messages are saved in **Downloads/Phone to Phone** as well as the encrypted chat inbox. Public copies are **not encrypted**, remain after chat deletion or expiry, and can be read or retained by other apps. Delete them separately in your file manager. The app uses Android scoped storage on Android 10 and newer; Android 8–9 require shared-storage read and write permission. If saving fails, the chat reports it and offers retry while the encrypted file remains available.
- On Android 8–9, a rare collision with another app changing the same destination at the same time could overwrite that destination; an interruption during reservation can leave an empty file. Check your Downloads folder if a save is interrupted.
- Open uses Android's default app or its app-selection screen, with a read-only grant for the selected file. A suitable viewer must be installed.
- Waiting attachments can be requested and retried, and messages and attachments appear together in time order. Deleting a chat or file here cannot recall copies already received or exported elsewhere.
- Call controls and full-screen video presentation are updated. Android TV audio routing is preserved.

This is an update to `com.rpideas.phonetophone` (version code 8), signed with the same RP Ideas certificate as 1.3.3. Older app versions may not read the newer encrypted chat format; do not downgrade without protecting important data.

The owner previously reported TV audio and video working in an earlier build. The exact 1.3.4 release bytes and the new download behavior have not been independently tested on physical phones or TV devices. Automated checks and an emulator do not prove compatibility on every Android device.

## தமிழ்

முழுமையாகப் பதிவிறக்கப்பட்ட கோப்புகளும் குரல் செய்திகளும் **Downloads/Phone to Phone** கோப்புறையில் குறியாக்கமில்லாத நகலாகச் சேமிக்கப்படும். அரட்டையை அழித்தாலும் அதன் காலம் முடிந்தாலும் இந்தப் பொதுக் கோப்புகள் இருக்கும்; அவற்றைக் கோப்பு மேலாளரில் தனியாக அழிக்கவும். Android 8–9-இல் சேமிப்பக அனுமதி தேவை; சேமிப்பு தோல்வியடைந்தால் அரட்டையில் மீண்டும் முயற்சிக்கலாம்.

Android 8–9-இல் அதே இடத்தில் வேறு செயலி ஒரே நேரத்தில் மாற்றம் செய்தால் அரிதாக அந்தக் கோப்பு மேலெழுதப்படலாம்; சேமிப்பு இடைநிறுத்தப்பட்டால் காலிக் கோப்பு இருக்கலாம். இடைநிறுத்தத்திற்குப் பின் Downloads கோப்புறையைச் சரிபார்க்கவும்.

கோப்பைத் திறக்கும்போது Android-இன் இயல்புச் செயலி அல்லது செயலித் தேர்வு பயன்படுத்தப்படும். பொருத்தமான செயலி நிறுவப்பட்டிருக்க வேண்டும். அரட்டையிலிருந்து நீக்குவது மற்ற தொலைபேசி அல்லது ஏற்கனவே ஏற்றுமதி செய்யப்பட்ட நகல்களை நீக்காது.

இது அதே கையொப்பம் கொண்ட 1.3.4 புதுப்பிப்பு (பதிப்புக் குறியீடு 8). இந்த வெளியீட்டின் துல்லியமான APK மற்றும் புதிய பதிவிறக்கச் சேமிப்பு உண்மையான தொலைபேசிகள் அல்லது தொலைக்காட்சிகளில் தனியாகச் சோதிக்கப்படவில்லை. பழைய பதிப்பிற்கு மீண்டும் மாறினால் புதிய அரட்டைத் தரவைப் படிக்க முடியாமல் போகலாம்.
