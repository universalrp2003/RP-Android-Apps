# Smart File Manager 0.8

The third public version; it follows 0.7. This is the same APK file that was tested, not a rebuild.

## New since 0.7

- **A ticked file stays in view.** When you tick a file, the actions (Copy, Move, Delete and so on) take the lower part of the screen. The list now moves so that the file you ticked stands above them, and the names of what is ticked are written over the actions.
- **Every action says "Done".** When a copy, a move, a delete, a move to the recycle bin, a restore, an extract, a compress, a rename, a new folder or a bookmark has ended, a green line with a tick says what was done, for example "Moved to the recycle bin: 1 item". When it did not work, the line has the colour of an error and says so.
- **Without a Wi-Fi router.** Wi-Fi transfer also works over the phone's own hotspot, with no router and no internet: switch the hotspot on, join the other device to it, switch the transfer on, and type the address the page shows into the other device's browser. The Wi-Fi page now explains this and has a button that opens the hotspot settings. For a device that shares no network with the phone, or is far away, the page points to "Share" (Bluetooth or Quick Share beside you; WhatsApp, e-mail or Drive far away).
- **A video player.** A tap on an MP4, M4V, 3GP, WebM, MKV or MOV file plays it inside the app: play and pause, a bar to jump, next and previous video of the folder. It uses Android's own decoder, so which files play depends on the device; a file the device cannot play says so and offers another app. No new permission.

A file manager for Android phones and Android TV, in Tamil and English. Free, open source, no advertising, no account, no tracking. Android 8.0 and later.

## What it does

- Folders with a path bar, up to eight tabs, search by name.
- Copy, move, delete and rename in the background, with progress, pause and stop. It asks before it replaces a file.
- Recycle bin, kept for 7, 15 or 30 days, or until you empty it.
- A home screen with the storage, the kinds of files (pictures, videos, audio, documents, archives, app files), Downloads, recent files, the recycle bin, Wi-Fi transfer, tasks and Settings.
- Opens pictures, audio files, videos and text files inside the app; text can be changed and saved. Other files open in another app.
- Opens and extracts ZIP, 7z, TAR, TAR.GZ, TAR.BZ2 and TAR.XZ; makes ZIP, 7z, TAR and TAR.GZ.
- File details with MD5, SHA-1, SHA-256 and SHA-512.
- **Wi-Fi transfer:** the phone or TV shows an address and a code. A computer, a TV or another phone on the same Wi-Fi, or on the phone's hotspot, opens the address in its browser and takes or sends files. Nothing is installed on the other device. The address can be sent by SMS, WhatsApp or any other app as a link.
- Appears on the home screen of an Android TV and works with a remote control.
- Another app can ask it for files (for example a music player that wants songs).
- White by day and dark in the evening, or as you choose in Settings.

## What it does not do

- **It does not install apps.** It does not ask Android for the permission to install, and so it cannot open Android's installer. A tap on an app file (APK) shows its name, version and package, and offers "Look inside" and "Open with another app". "Open with another app" passes the file to another app on the device that accepts app files; what that app does is its own choice. On the owner's phone the other file app showed the contents of the file instead of installing it. To install an app file, open it from the device's own file app or from the app you installed this one with.
- No PDF or office viewer.
- The audio player and the video player stop when their page is left; they do not play in the background. The video player has no subtitles, no choice of sound track and no speed setting.
- No FTP server and no transfer of its own over the internet. FTP sends the password and the files without encryption and browsers no longer open it; a transfer over the internet would need a server in between, and this project runs none.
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

- The exact file passed 111 unit tests, lint, a check of its permissions and of its signature, and 25 tests on an Android 15 emulator (files, the built-in viewers, the video player with one short H.264 video, the "Done" line, the ticked row above the actions, the file chooser, Wi-Fi transfer). On the same emulator the published 0.7 was updated to this file without removing it; all files access stayed and the app opened.
- The owner installed this version on one physical Android phone on 15 December 2026. His four screenshots show: two ticked folders standing above the actions with their names written over them; the green line "Done · Moved to the recycle bin: 1 item"; the green line "Done · Restored: 1 item" in the recycle bin; and the Wi-Fi page with the block "No Wi-Fi router? Other ways" and the button "Open the hotspot settings". He wrote "All perfect".
- An earlier build, 0.4, had an "Install" button and the install permission. Play Protect blocked it on the owner's phone ("Harmful app blocked"). 0.4 was never published.
- **Not tested with this exact file on a physical device, as far as reported:** the video player (on the emulator it played one small H.264 file, without a sound device); a transfer over a hotspot (the emulator has none); the button to the hotspot settings pressed; copy, move, extract, compress and rename with their "Done" line (the pictures show the recycle bin and a restore); what Play Protect said at this installation; any physical television and remote control; the update notice (no newer version exists yet); other phones and Android versions; memory cards and USB drives; the Tamil texts on a device.

SHA-256 of `Smart-File-Manager-v0.8.apk`: `abe42851a2eea3787edaf6814015d5127413ff5db5044077c10c5e992e812f79`

## தமிழ்

மூன்றாவது பொது வெளியீடு; 0.7-க்குப் பின் வருகிறது. சோதிக்கப்பட்ட அதே APK கோப்புதான் இது; மறுபடி உருவாக்கப்படவில்லை.

### 0.7-க்குப் பின் புதியவை

- **தேர்ந்தெடுத்த கோப்பு கண்ணில் படும்படி இருக்கும்.** ஒரு கோப்பைத் தேர்ந்தெடுத்தால், செயல்கள் (நகலெடு, நகர்த்து, நீக்கு போன்றவை) திரையின் கீழ்ப் பகுதியை எடுத்துக்கொள்ளும். இனி, நீங்கள் தேர்ந்தெடுத்த கோப்பு அவற்றுக்கு மேலே தெரியும்படி பட்டியல் நகரும்; தேர்ந்தெடுத்தவற்றின் பெயர்கள் செயல்களுக்கு மேலே எழுதப்படும்.
- **ஒவ்வொரு செயலும் "முடிந்தது" என்று சொல்லும்.** நகலெடுத்தல், நகர்த்தல், நீக்குதல், மறுசுழற்சித் தொட்டிக்கு நகர்த்தல், மீட்டெடுத்தல், பிரித்தெடுத்தல், சுருக்குதல், பெயர் மாற்றுதல், புதிய கோப்புறை, புத்தகக்குறி ஆகியவை முடிந்ததும், என்ன நடந்தது என்பதைச் சரிக்குறியுடன் ஒரு பச்சை வரி சொல்லும். நடக்கவில்லை என்றால், அந்த வரி பிழையின் நிறத்தில் அதைச் சொல்லும்.
- **வைஃபை ரவுட்டர் இல்லாமல்.** போனின் சொந்த ஹாட்ஸ்பாட்டிலும் வைஃபை பரிமாற்றம் இயங்கும்; ரவுட்டரும் இணையமும் தேவையில்லை: ஹாட்ஸ்பாட்டை இயக்கி, மற்றக் கருவியை அதில் இணைத்து, பரிமாற்றத்தை இயக்கி, பக்கம் காட்டும் முகவரியை மற்றக் கருவியின் உலாவியில் எழுதுங்கள். வைஃபை பக்கம் இப்போது இதை விளக்குகிறது; ஹாட்ஸ்பாட் அமைப்புகளைத் திறக்கும் பொத்தானும் உள்ளது. போனுடன் ஒரே பிணையத்தில் இல்லாத, அல்லது தொலைவில் உள்ள கருவிக்கு "பகிர்" என்பதைப் பக்கம் காட்டுகிறது (அருகில் Bluetooth அல்லது Quick Share; தொலைவில் WhatsApp, மின்னஞ்சல் அல்லது Drive).
- **வீடியோ இயக்கி.** MP4, M4V, 3GP, WebM, MKV அல்லது MOV கோப்பைத் தொட்டால் அது செயலிக்குள்ளேயே இயங்கும்: இயக்கு, இடைநிறுத்து, தாவுவதற்கான பட்டை, கோப்புறையின் அடுத்த மற்றும் முந்தைய வீடியோ. இது ஆண்ட்ராய்டின் சொந்த டிகோடரைப் பயன்படுத்துகிறது; எனவே எந்தக் கோப்புகள் இயங்கும் என்பது சாதனத்தைப் பொறுத்தது; சாதனத்தால் இயக்க முடியாத கோப்புக்கு அதைச் சொல்லி வேறு செயலியைக் காட்டும். புதிய அனுமதி எதுவும் இல்லை.

ஆண்ட்ராய்டு போன்களுக்கும் ஆண்ட்ராய்டு டிவிக்கும் ஆன கோப்பு மேலாளர்; தமிழிலும் ஆங்கிலத்திலும். இலவசம், திறந்த மூலம்; விளம்பரம் இல்லை, கணக்கு இல்லை, கண்காணிப்பு இல்லை. ஆண்ட்ராய்டு 8.0 முதல்.

### என்ன செய்யும்

- கோப்புறைகள், பாதைப் பட்டை, எட்டு தாவல்கள் வரை, பெயரால் தேடல்.
- நகலெடுத்தல், நகர்த்தல், நீக்குதல், பெயர் மாற்றுதல் பின்னணியில் நடக்கும்; முன்னேற்றம் தெரியும்; இடைநிறுத்தலாம், நிறுத்தலாம். ஒரு கோப்பை மாற்றி எழுதும் முன் கேட்கும்.
- மறுசுழற்சித் தொட்டி: 7, 15 அல்லது 30 நாட்கள், அல்லது நீங்கள் காலி செய்யும் வரை.
- முகப்புத் திரையில் சேமிப்பகம், கோப்பு வகைகள் (படங்கள், வீடியோக்கள், ஒலி, ஆவணங்கள், காப்பகங்கள், செயலிக் கோப்புகள்), பதிவிறக்கங்கள், சமீபத்திய கோப்புகள், மறுசுழற்சித் தொட்டி, வைஃபை பரிமாற்றம், பணிகள், அமைப்புகள்.
- படங்கள், ஒலிக் கோப்புகள், வீடியோக்கள், உரைக் கோப்புகள் செயலிக்குள்ளேயே திறக்கும்; உரையை மாற்றிச் சேமிக்கலாம். மற்ற கோப்புகள் வேறு செயலியில் திறக்கும்.
- ZIP, 7z, TAR, TAR.GZ, TAR.BZ2, TAR.XZ ஆகியவற்றைத் திறந்து பிரித்தெடுக்கும்; ZIP, 7z, TAR, TAR.GZ உருவாக்கும்.
- கோப்பு விவரங்களில் MD5, SHA-1, SHA-256, SHA-512.
- **வைஃபை பரிமாற்றம்:** போன் அல்லது டிவி ஒரு முகவரியையும் ஒரு குறியீட்டையும் காட்டும். அதே வைஃபையில், அல்லது போனின் ஹாட்ஸ்பாட்டில் உள்ள கணினி, டிவி அல்லது வேறு போன் அந்த முகவரியைத் தன் உலாவியில் திறந்து கோப்புகளை எடுக்கலாம், அனுப்பலாம். அந்தச் சாதனத்தில் எதையும் நிறுவ வேண்டாம். முகவரியை SMS, WhatsApp அல்லது வேறு செயலி வழியாக இணைப்பாக அனுப்பலாம்.
- ஆண்ட்ராய்டு டிவியின் முகப்புத் திரையில் தோன்றும்; ரிமோட்டால் இயக்கலாம்.
- வேறு செயலி இதனிடம் கோப்புகளைக் கேட்கலாம் (எடுத்துக்காட்டாக, பாடல்களைக் கேட்கும் இசைச் செயலி).
- பகலில் வெள்ளை, மாலையில் இருள்; அல்லது அமைப்புகளில் நீங்கள் தேர்ந்தெடுப்பது.

### என்ன செய்யாது

- **இது செயலிகளை நிறுவாது.** நிறுவுவதற்கான அனுமதியை இது ஆண்ட்ராய்டிடம் கேட்பதில்லை; அதனால் ஆண்ட்ராய்டின் நிறுவியை இதனால் திறக்க முடியாது. செயலிக் கோப்பை (APK) தொட்டால் அதன் பெயர், பதிப்பு, தொகுப்புப் பெயர் தெரியும்; "உள்ளே பார்", "வேறு செயலியில் திற" ஆகியவை கிடைக்கும். "வேறு செயலியில் திற" என்பது, செயலிக் கோப்புகளை ஏற்கும் வேறொரு செயலியிடம் அந்தக் கோப்பைக் கொடுக்கும்; அந்தச் செயலி என்ன செய்யும் என்பது அதன் விருப்பம். உரிமையாளரின் போனில், மற்றக் கோப்புச் செயலி நிறுவாமல் கோப்பின் உள்ளடக்கத்தைக் காட்டியது. செயலிக் கோப்பை நிறுவ, சாதனத்தின் சொந்தக் கோப்புச் செயலியிலிருந்தோ, இந்தச் செயலியை நீங்கள் நிறுவிய செயலியிலிருந்தோ அதைத் திறக்கவும்.
- PDF, அலுவலக ஆவணக் காட்சி இல்லை.
- ஒலி இயக்கியும் வீடியோ இயக்கியும் தம் பக்கத்தை விட்டு வெளியேறியதும் நின்றுவிடும்; பின்னணியில் இயங்காது. வீடியோ இயக்கியில் வசன வரிகள் இல்லை; ஒலித் தடத் தேர்வு இல்லை; வேக அமைப்பு இல்லை.
- FTP சேவையகம் இல்லை; இணையம் வழியான சொந்தப் பரிமாற்றம் இல்லை. FTP கடவுச்சொல்லையும் கோப்புகளையும் மறையாக்கம் இல்லாமல் அனுப்பும்; உலாவிகள் அதை இனி திறப்பதில்லை. இணையம் வழியான பரிமாற்றத்துக்கு இடையில் ஒரு சேவையகம் தேவை; இந்தத் திட்டம் அப்படி எதையும் நடத்துவதில்லை.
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

- இதே கோப்பு 111 அலகுச் சோதனைகள், lint, அனுமதிகள் மற்றும் கையொப்பச் சரிபார்ப்பு, ஆண்ட்ராய்டு 15 எமுலேட்டரில் 25 சோதனைகள் (கோப்புகள், உள்ளமைந்த காட்சிகள், ஒரு சிறிய H.264 வீடியோவுடன் வீடியோ இயக்கி, "முடிந்தது" வரி, செயல்களுக்கு மேலே தேர்ந்தெடுத்த வரி, கோப்புத் தேர்வி, வைஃபை பரிமாற்றம்) ஆகியவற்றில் தேறியது. அதே எமுலேட்டரில், வெளியிடப்பட்ட 0.7 நீக்கப்படாமல் இந்தக் கோப்பாகப் புதுப்பிக்கப்பட்டது; அனைத்துக் கோப்புகளுக்கும் அணுகல் அப்படியே இருந்தது; செயலி திறந்தது.
- உரிமையாளர் இந்தப் பதிப்பை 2026 டிசம்பர் 15 அன்று ஒரு ஆண்ட்ராய்டு போனில் நிறுவினார். அவருடைய நான்கு திரைப்பிடிப்புகளில் உள்ளவை: தேர்ந்தெடுத்த இரண்டு கோப்புறைகள் செயல்களுக்கு மேலே தெரிகின்றன, அவற்றின் பெயர்கள் செயல்களுக்கு மேலே எழுதப்பட்டுள்ளன; "Done · Moved to the recycle bin: 1 item" என்ற பச்சை வரி; மறுசுழற்சித் தொட்டியில் "Done · Restored: 1 item" என்ற பச்சை வரி; "No Wi-Fi router? Other ways" பகுதியும் "Open the hotspot settings" பொத்தானும் உள்ள வைஃபை பக்கம். "All perfect" என்று அவர் எழுதினார்.
- முந்தைய 0.4 உருவாக்கத்தில் "நிறுவு" பொத்தானும் நிறுவும் அனுமதியும் இருந்தன. உரிமையாளரின் போனில் Play Protect அதைத் தடுத்தது ("Harmful app blocked"). 0.4 ஒருபோதும் வெளியிடப்படவில்லை.
- **தெரிவிக்கப்பட்ட வரை, இதே கோப்பைக் கொண்டு உண்மையான சாதனத்தில் (physical device) சோதிக்கப்படவில்லை:** வீடியோ இயக்கி (எமுலேட்டரில் அது ஒரு சிறிய H.264 கோப்பை, ஒலிச் சாதனம் இல்லாமல் இயக்கியது); ஹாட்ஸ்பாட் வழியான பரிமாற்றம் (எமுலேட்டரில் ஹாட்ஸ்பாட் இல்லை); ஹாட்ஸ்பாட் அமைப்புகளுக்கான பொத்தானை அழுத்துவது; நகலெடுத்தல், நகர்த்தல், பிரித்தெடுத்தல், சுருக்குதல், பெயர் மாற்றுதல் ஆகியவற்றின் "முடிந்தது" வரி (படங்களில் மறுசுழற்சித் தொட்டியும் மீட்டெடுத்தலும் உள்ளன); இந்த நிறுவலின் போது Play Protect என்ன சொன்னது; எந்த டிவியும் ரிமோட்டும்; புதுப்பிப்பு அறிவிப்பு (இதைவிடப் புதிய பதிப்பு இன்னும் இல்லை); வேறு போன்கள், வேறு ஆண்ட்ராய்டு பதிப்புகள்; மெமரி கார்டு, USB டிரைவ்; சாதனத்தில் தமிழ் உரைகள்.

`Smart-File-Manager-v0.8.apk` கோப்பின் SHA-256: `abe42851a2eea3787edaf6814015d5127413ff5db5044077c10c5e992e812f79`
