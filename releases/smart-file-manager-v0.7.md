# Smart File Manager 0.7

The second public version; it follows 0.5 (0.6 was a test build and was never published). This is the same APK file that was tested, not a rebuild.

## New since 0.5

- **Send the Wi-Fi transfer address by message.** When Wi-Fi transfer is on, "Share the address" and "Address and code" send a message through SMS, WhatsApp or any other app. The first line of the message is a link; the other person presses it and the phone's page opens in the browser. Nobody has to type the address.
- The link is a page of the official website (`wifi.html`) that takes the browser on to the phone's address. Message apps make a link of such an address; of the phone's own address (`http://192.168…:8080`) WhatsApp linked only a part, and a press opened nothing. The phone's address stands after the `#` of the link: the browser reads it there and does not send it to the website. The page accepts only an address of a home network.
- The device that gets the message needs internet for the link, must be on the same Wi-Fi as the phone, and Wi-Fi transfer must still be on. Without internet, type the address; it is also in the message.
- "Share the address" leaves the code out; "Address and code" sends it too. Whoever has both can see the shared folder while the transfer is on, so send the code only to someone who may.
- The dialog of an app file (APK) no longer says that the other app "can install it"; it says what is true (see below).
- The app now looks once a day, when it is opened, whether the official website lists a newer version, and tells you. It downloads and installs nothing itself.

A file manager for Android phones and Android TV, in Tamil and English. Free, open source, no advertising, no account, no tracking. Android 8.0 and later.

## What it does

- Folders with a path bar, up to eight tabs, search by name.
- Copy, move, delete and rename in the background, with progress, pause and stop. It asks before it replaces a file.
- Recycle bin, kept for 7, 15 or 30 days, or until you empty it.
- A home screen with the storage, the kinds of files (pictures, videos, audio, documents, archives, app files), Downloads, recent files, the recycle bin, Wi-Fi transfer, tasks and Settings.
- Opens pictures, audio files and text files inside the app; text can be changed and saved. Other files open in another app.
- Opens and extracts ZIP, 7z, TAR, TAR.GZ, TAR.BZ2 and TAR.XZ; makes ZIP, 7z, TAR and TAR.GZ.
- File details with MD5, SHA-1, SHA-256 and SHA-512.
- **Wi-Fi transfer:** the phone or TV shows an address and a code. A computer, a TV or another phone on the same Wi-Fi opens the address in its browser and takes or sends files. Nothing is installed on the other device.
- Appears on the home screen of an Android TV and works with a remote control.
- Another app can ask it for files (for example a music player that wants songs).
- White by day and dark in the evening, or as you choose in Settings.

## What it does not do

- **It does not install apps.** It does not ask Android for the permission to install, and so it cannot open Android's installer. A tap on an app file (APK) shows its name, version and package, and offers "Look inside" and "Open with another app". "Open with another app" passes the file to another app on the device that accepts app files; what that app does is its own choice. On the owner's phone the other file app showed the contents of the file instead of installing it. To install an app file, open it from the device's own file app or from the app you installed this one with.
- No video player, no PDF or office viewer.
- The audio player stops when its page is left; it does not play in the background.
- No cloud storage, no network drives (SMB, FTP), no RAR, no password-locked ZIP.
- It cannot open `Android/data` and `Android/obb`; Android closes them to every app.
- It has no screen made for a television only: a TV shows the phone's screens.

## Permissions

- **All files access:** to show folders and to copy, move and delete. The files do not leave the device.
- **Network:** for the Wi-Fi transfer page on your own network, and once a day for the list of versions on the official website. Nothing about you or your files is sent.
- **Notifications, a background service and keeping the device awake:** only while a long copy or the Wi-Fi transfer runs.
- The permission to install apps is not requested.

## Wi-Fi transfer: please read

The address the app shows is plain HTTP, without encryption. Someone on the same Wi-Fi who records the traffic can read the files that are sent. Use it only on a network you trust, such as your home Wi-Fi or the phone's own hotspot, and switch it off when you have finished. A browser that changes the address to https by itself is answered with the device's own certificate and warns first; some browsers then also warn before they keep a downloaded file.

## What was tested

- The exact file passed 111 unit tests, lint, a check of its permissions and of its signature, and 22 tests on an Android 15 emulator (files, the built-in viewers, the file chooser, Wi-Fi transfer). On the same emulator the published 0.5 was updated to this file without removing it; all files access stayed and the app opened.
- The page of the website behind the link passed six browser tests in headless Chromium: it goes on to the phone's address, and it refuses every address that is not on a home network.
- The owner installed this version on one physical Android phone on 15 December 2026 and pressed "Address and code". His screenshots show the message in WhatsApp with the whole first line as one link, and the phone's Wi-Fi transfer page ("Code shown in the app") open in the Brave browser on that phone. He wrote "Its works now". What Play Protect said about this version, he did not report; for 0.5 it showed "This app looks safe" on the same phone.
- An earlier build, 0.4, had an "Install" button and the install permission. Play Protect blocked it on the same phone ("Harmful app blocked"). 0.4 was never published.
- **Not tested with this exact file:** the link pressed on a second device (the picture shows the phone opening its own page); an SMS app and other message apps; any physical television and remote control; sending and taking files over Wi-Fi on real devices (that was tried with 0.4); the update notice (no newer version exists yet); other phones and Android versions; memory cards and USB drives; the Tamil texts on a device. Play Protect's answer is that of one phone on one day; another phone may still ask to scan the app first, because it is new.

SHA-256 of `Smart-File-Manager-v0.7.apk`: `c0f7e652c45ae14f95117ea03713b48a824260ac02d358d9ddeafca93f310650`

## தமிழ்

இரண்டாவது பொது வெளியீடு; 0.5-க்குப் பின் வருகிறது (0.6 ஒரு சோதனை உருவாக்கம்; அது வெளியிடப்படவில்லை). சோதிக்கப்பட்ட அதே APK கோப்புதான் இது; மறுபடி உருவாக்கப்படவில்லை.

### 0.5-க்குப் பின் புதியவை

- **வைஃபை பரிமாற்ற முகவரியைச் செய்தியாக அனுப்பலாம்.** வைஃபை பரிமாற்றம் இயங்கும் போது, "முகவரியைப் பகிர்", "முகவரியும் குறியீடும்" ஆகிய பொத்தான்கள் SMS, WhatsApp அல்லது வேறு செயலி வழியாக ஒரு செய்தியை அனுப்பும். செய்தியின் முதல் வரி ஓர் இணைப்பு; பெறுபவர் அதை அழுத்தினால் போனின் பக்கம் உலாவியில் திறக்கும். முகவரியை யாரும் எழுத வேண்டாம்.
- அந்த இணைப்பு அதிகாரப்பூர்வ இணையதளத்தின் ஒரு பக்கம் (`wifi.html`); அது உலாவியைப் போனின் முகவரிக்குக் கொண்டு செல்லும். செய்திச் செயலிகள் இப்படிப்பட்ட முகவரியை இணைப்பாக்கும்; போனின் சொந்த முகவரியில் (`http://192.168…:8080`) WhatsApp ஒரு பகுதியை மட்டுமே இணைப்பாக்கியது; அழுத்தினால் எதுவும் திறக்கவில்லை. போனின் முகவரி இணைப்பில் `#` குறிக்குப் பின் உள்ளது: உலாவி அதை அங்கேயே படிக்கும்; இணையதளத்துக்கு அனுப்பாது. வீட்டு வலையின் முகவரியை மட்டுமே அந்தப் பக்கம் ஏற்கும்.
- செய்தியைப் பெறும் கருவியில் இணைப்புக்கு இணையம் தேவை; அது போன் இருக்கும் அதே வைஃபையில் இருக்க வேண்டும்; வைஃபை பரிமாற்றம் இன்னும் இயக்கத்தில் இருக்க வேண்டும். இணையம் இல்லையென்றால் முகவரியை எழுதவும்; அதுவும் செய்தியில் உள்ளது.
- "முகவரியைப் பகிர்" குறியீட்டை அனுப்பாது; "முகவரியும் குறியீடும்" அதையும் அனுப்பும். பரிமாற்றம் இயங்கும் வரை, இரண்டும் உள்ளவர் பகிரப்பட்ட கோப்புறையைப் பார்க்கலாம்; எனவே குறியீட்டை அதைப் பார்க்கலாம் என்பவருக்கு மட்டும் அனுப்புங்கள்.
- செயலிக் கோப்பின் (APK) சாளரம், மற்றச் செயலி "நிறுவக்கூடியது" என்று இனி சொல்லாது; உண்மையில் நடப்பதைச் சொல்லும் (கீழே பார்க்கவும்).
- செயலி திறக்கப்படும் போது, நாளுக்கு ஒரு முறை, அதிகாரப்பூர்வ இணையதளத்தில் புதிய பதிப்பு உள்ளதா என்று பார்த்துச் சொல்லும். அது எதையும் பதிவிறக்காது, நிறுவாது.

ஆண்ட்ராய்டு போன்களுக்கும் ஆண்ட்ராய்டு டிவிக்கும் ஆன கோப்பு மேலாளர்; தமிழிலும் ஆங்கிலத்திலும். இலவசம், திறந்த மூலம்; விளம்பரம் இல்லை, கணக்கு இல்லை, கண்காணிப்பு இல்லை. ஆண்ட்ராய்டு 8.0 முதல்.

### என்ன செய்யும்

- கோப்புறைகள், பாதைப் பட்டை, எட்டு தாவல்கள் வரை, பெயரால் தேடல்.
- நகலெடுத்தல், நகர்த்தல், நீக்குதல், பெயர் மாற்றுதல் பின்னணியில் நடக்கும்; முன்னேற்றம் தெரியும்; இடைநிறுத்தலாம், நிறுத்தலாம். ஒரு கோப்பை மாற்றி எழுதும் முன் கேட்கும்.
- மறுசுழற்சித் தொட்டி: 7, 15 அல்லது 30 நாட்கள், அல்லது நீங்கள் காலி செய்யும் வரை.
- முகப்புத் திரையில் சேமிப்பகம், கோப்பு வகைகள் (படங்கள், வீடியோக்கள், ஒலி, ஆவணங்கள், காப்பகங்கள், செயலிக் கோப்புகள்), பதிவிறக்கங்கள், சமீபத்திய கோப்புகள், மறுசுழற்சித் தொட்டி, வைஃபை பரிமாற்றம், பணிகள், அமைப்புகள்.
- படங்கள், ஒலிக் கோப்புகள், உரைக் கோப்புகள் செயலிக்குள்ளேயே திறக்கும்; உரையை மாற்றிச் சேமிக்கலாம். மற்ற கோப்புகள் வேறு செயலியில் திறக்கும்.
- ZIP, 7z, TAR, TAR.GZ, TAR.BZ2, TAR.XZ ஆகியவற்றைத் திறந்து பிரித்தெடுக்கும்; ZIP, 7z, TAR, TAR.GZ உருவாக்கும்.
- கோப்பு விவரங்களில் MD5, SHA-1, SHA-256, SHA-512.
- **வைஃபை பரிமாற்றம்:** போன் அல்லது டிவி ஒரு முகவரியையும் ஒரு குறியீட்டையும் காட்டும். அதே வைஃபையில் உள்ள கணினி, டிவி அல்லது வேறு போன் அந்த முகவரியைத் தன் உலாவியில் திறந்து கோப்புகளை எடுக்கலாம், அனுப்பலாம். அந்தச் சாதனத்தில் எதையும் நிறுவ வேண்டாம்.
- ஆண்ட்ராய்டு டிவியின் முகப்புத் திரையில் தோன்றும்; ரிமோட்டால் இயக்கலாம்.
- வேறு செயலி இதனிடம் கோப்புகளைக் கேட்கலாம் (எடுத்துக்காட்டாக, பாடல்களைக் கேட்கும் இசைச் செயலி).
- பகலில் வெள்ளை, மாலையில் இருள்; அல்லது அமைப்புகளில் நீங்கள் தேர்ந்தெடுப்பது.

### என்ன செய்யாது

- **இது செயலிகளை நிறுவாது.** நிறுவுவதற்கான அனுமதியை இது ஆண்ட்ராய்டிடம் கேட்பதில்லை; அதனால் ஆண்ட்ராய்டின் நிறுவியை இதனால் திறக்க முடியாது. செயலிக் கோப்பை (APK) தொட்டால் அதன் பெயர், பதிப்பு, தொகுப்புப் பெயர் தெரியும்; "உள்ளே பார்", "வேறு செயலியில் திற" ஆகியவை கிடைக்கும். "வேறு செயலியில் திற" என்பது, செயலிக் கோப்புகளை ஏற்கும் வேறொரு செயலியிடம் அந்தக் கோப்பைக் கொடுக்கும்; அந்தச் செயலி என்ன செய்யும் என்பது அதன் விருப்பம். உரிமையாளரின் போனில், மற்றக் கோப்புச் செயலி நிறுவாமல் கோப்பின் உள்ளடக்கத்தைக் காட்டியது. செயலிக் கோப்பை நிறுவ, சாதனத்தின் சொந்தக் கோப்புச் செயலியிலிருந்தோ, இந்தச் செயலியை நீங்கள் நிறுவிய செயலியிலிருந்தோ அதைத் திறக்கவும்.
- வீடியோ இயக்கி இல்லை; PDF, அலுவலக ஆவணக் காட்சி இல்லை.
- ஒலி இயக்கி அதன் பக்கத்தை விட்டு வெளியேறியதும் நின்றுவிடும்; பின்னணியில் இயங்காது.
- மேகச் சேமிப்பகம் இல்லை, பிணைய இயக்ககங்கள் (SMB, FTP) இல்லை, RAR இல்லை, கடவுச்சொல் பூட்டிய ZIP இல்லை.
- `Android/data`, `Android/obb` ஆகியவற்றைத் திறக்க முடியாது; ஆண்ட்ராய்டு அவற்றை எல்லாச் செயலிகளுக்கும் மூடியுள்ளது.
- டிவிக்கென்று தனித் திரை இல்லை: போனின் திரைகளையே டிவி காட்டும்.

### அனுமதிகள்

- **அனைத்துக் கோப்புகளுக்கும் அணுகல்:** கோப்புறைகளைக் காட்டவும், நகலெடுக்கவும், நகர்த்தவும், நீக்கவும். கோப்புகள் சாதனத்தை விட்டு வெளியே போவதில்லை.
- **பிணையம்:** உங்கள் சொந்த வைஃபையில் பரிமாற்றப் பக்கத்தைத் தரவும், நாளுக்கு ஒரு முறை அதிகாரப்பூர்வ இணையதளத்தின் பதிப்புப் பட்டியலைப் பார்க்கவும். உங்களைப் பற்றியோ உங்கள் கோப்புகளைப் பற்றியோ எதுவும் அனுப்பப்படுவதில்லை.
- **அறிவிப்புகள், பின்னணிச் சேவை, சாதனத்தை விழித்திருக்க வைத்தல்:** நீண்ட நகலெடுப்போ வைஃபை பரிமாற்றமோ நடக்கும் போது மட்டும்.
- செயலிகளை நிறுவுவதற்கான அனுமதி கேட்கப்படவில்லை.

### வைஃபை பரிமாற்றம்: தயவுசெய்து படிக்கவும்

செயலி காட்டும் முகவரி மறையாக்கம் இல்லாத HTTP. அதே வைஃபையில் போக்குவரத்தைப் பதிவு செய்யும் ஒருவரால் அனுப்பப்படும் கோப்புகளைப் படிக்க முடியும். உங்கள் வீட்டு வைஃபை, போனின் சொந்த ஹாட்ஸ்பாட் போன்ற நீங்கள் நம்பும் பிணையத்தில் மட்டும் பயன்படுத்துங்கள்; முடிந்ததும் அணைத்துவிடுங்கள். முகவரியைத் தானாக https ஆக மாற்றும் உலாவிக்குச் சாதனத்தின் சொந்தச் சான்றிதழுடன் பதில் கிடைக்கும்; உலாவி முதலில் எச்சரிக்கும்; சில உலாவிகள் பதிவிறக்கிய கோப்பை வைத்துக்கொள்ளும் முன்பும் எச்சரிக்கும்.

### என்ன சோதிக்கப்பட்டது

- இதே கோப்பு 111 அலகுச் சோதனைகள், lint, அனுமதிகள் மற்றும் கையொப்பச் சரிபார்ப்பு, ஆண்ட்ராய்டு 15 எமுலேட்டரில் 22 சோதனைகள் (கோப்புகள், உள்ளமைந்த காட்சிகள், கோப்புத் தேர்வி, வைஃபை பரிமாற்றம்) ஆகியவற்றில் தேறியது. அதே எமுலேட்டரில், வெளியிடப்பட்ட 0.5 நீக்கப்படாமல் இந்தக் கோப்பாகப் புதுப்பிக்கப்பட்டது; அனைத்துக் கோப்புகளுக்கும் அணுகல் அப்படியே இருந்தது; செயலி திறந்தது.
- இணைப்புக்குப் பின்னால் உள்ள இணையதளப் பக்கம், headless Chromium உலாவியில் ஆறு சோதனைகளில் தேறியது: அது போனின் முகவரிக்குச் செல்கிறது; வீட்டு வலையில் இல்லாத எந்த முகவரியையும் மறுக்கிறது.
- உரிமையாளர் இந்தப் பதிப்பை 2026 டிசம்பர் 15 அன்று ஒரு ஆண்ட்ராய்டு போனில் நிறுவி, "முகவரியும் குறியீடும்" பொத்தானை அழுத்தினார். அவருடைய திரைப்பிடிப்புகளில், WhatsApp-இல் முதல் வரி முழுவதும் ஒரே இணைப்பாக உள்ள செய்தியும், அந்தப் போனின் Brave உலாவியில் திறந்த போனின் வைஃபை பரிமாற்றப் பக்கமும் ("Code shown in the app") உள்ளன. "Its works now" என்று அவர் எழுதினார். இந்தப் பதிப்பைப் பற்றி Play Protect என்ன சொன்னது என்று அவர் தெரிவிக்கவில்லை; 0.5-க்கு அதே போனில் அது "This app looks safe" என்று காட்டியது.
- முந்தைய 0.4 உருவாக்கத்தில் "நிறுவு" பொத்தானும் நிறுவும் அனுமதியும் இருந்தன. அதே போனில் Play Protect அதைத் தடுத்தது ("Harmful app blocked"). 0.4 ஒருபோதும் வெளியிடப்படவில்லை.
- **இதே கோப்பைக் கொண்டு சோதிக்கப்படவில்லை:** இரண்டாவது கருவியில் இணைப்பை அழுத்துவது (படத்தில் போன் தன் சொந்தப் பக்கத்தையே திறக்கிறது); SMS செயலியும் மற்றச் செய்திச் செயலிகளும்; எந்த டிவியும் ரிமோட்டும் (physical television); புதுப்பிப்பு அறிவிப்பு (இதைவிடப் புதிய பதிப்பு இன்னும் இல்லை); உண்மையான சாதனங்களில் வைஃபை வழியாகக் கோப்புகளை அனுப்புவதும் எடுப்பதும் (அது 0.4-இல் முயன்று பார்க்கப்பட்டது); வேறு போன்கள், வேறு ஆண்ட்ராய்டு பதிப்புகள்; மெமரி கார்டு, USB டிரைவ்; சாதனத்தில் தமிழ் உரைகள். Play Protect-இன் பதில் ஒரு போனில் ஒரு நாளில் கிடைத்த பதில்; செயலி புதியது என்பதால் வேறொரு போன் முதலில் ஸ்கேன் செய்யக் கேட்கலாம்.

`Smart-File-Manager-v0.7.apk` கோப்பின் SHA-256: `c0f7e652c45ae14f95117ea03713b48a824260ac02d358d9ddeafca93f310650`
