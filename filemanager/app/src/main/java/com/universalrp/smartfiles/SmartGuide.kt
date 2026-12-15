package com.universalrp.smartfiles

import com.universalrp.updates.GuideContent
import com.universalrp.updates.GuideTopic

/** The built-in guide: short topics, each complete in Tamil and in English. */
object SmartGuide {
    private fun topic(title: String, titleTa: String, body: String, bodyTa: String) = GuideTopic(title, titleTa, body, bodyTa)

    val content = GuideContent(
        intro = "Smart File Manager shows the files on your phone, memory card and USB drive, and lets you copy, move, delete, find and pack them. Everything happens on the phone. Tap a topic to open it.",
        introTa = "ஸ்மார்ட் கோப்பு மேலாளர் உங்கள் போன், மெமரி கார்டு, USB டிரைவ் ஆகியவற்றில் உள்ள கோப்புகளைக் காட்டுகிறது; நகலெடுக்க, நகர்த்த, நீக்க, தேட, சுருக்க உதவுகிறது. எல்லாம் போனிலேயே நடக்கிறது. ஒரு தலைப்பைத் தொட்டுத் திறக்கவும்.",
        topics = listOf(
            topic(
                "The permission it asks for", "கேட்கும் அனுமதி",
                "A file manager can only work when Android lets it see all files, so the app asks for \"All files access\" once. It uses this only on the phone: nothing is uploaded, there is no account and no advertising. Android itself keeps the folders Android/data and Android/obb closed to every app; this version cannot open them.",
                "ஆண்ட்ராய்டு அனைத்துக் கோப்புகளையும் பார்க்க அனுமதித்தால்தான் கோப்பு மேலாளர் வேலை செய்யும்; ஆகவே \"அனைத்துக் கோப்புகளுக்கும் அணுகல்\" ஒரு முறை கேட்கப்படுகிறது. இது போனுக்குள் மட்டுமே பயன்படுகிறது: எதுவும் பதிவேற்றப்படாது, கணக்கு இல்லை, விளம்பரம் இல்லை. Android/data, Android/obb கோப்புறைகளை ஆண்ட்ராய்டே எல்லாச் செயலிகளுக்கும் மூடி வைத்துள்ளது; இந்தப் பதிப்பால் அவற்றைத் திறக்க முடியாது.",
            ),
            topic(
                "Home screen", "முகப்புத் திரை",
                "The top shows each storage with a bar for how full it is; tap one to open it. Below are the kinds of files (images, videos, audio, documents, archives, app files) with their number and size, your Downloads folder, and the files changed most recently. Folders you have bookmarked come right under the storage. The recycle bin, Wi-Fi transfer, the task list and Settings are at the bottom; the gear at the top opens Settings too.",
                "மேலே ஒவ்வொரு சேமிப்பகமும், எவ்வளவு நிரம்பியுள்ளது என்ற பட்டையுடன் தெரியும்; தொட்டால் திறக்கும். அதன் கீழ் கோப்பு வகைகள் (படங்கள், வீடியோக்கள், ஒலி, ஆவணங்கள், சுருக்கக் கோப்புகள், செயலிக் கோப்புகள்) எண்ணிக்கை, அளவுடன் உள்ளன; பதிவிறக்கங்கள் கோப்புறையும், சமீபத்தில் மாறிய கோப்புகளும் உள்ளன. புக்மார்க் செய்த கோப்புறைகள் சேமிப்பகத்தின் கீழேயே வரும். மறுசுழற்சித் தொட்டி, வைஃபை பரிமாற்றம், பணிப் பட்டியல், அமைப்புகள் ஆகியவை கீழே உள்ளன; மேலே உள்ள பற்சக்கரக் குறியும் அமைப்புகளைத் திறக்கும்.",
            ),
            topic(
                "Moving around in folders", "கோப்புறைகளில் நகர்தல்",
                "Tap a folder to go in. The line under the title shows the way you came, one step per name: tap any step to jump straight there, or press and hold the line to copy the full path. The Back key returns to the folder you were in before. The house button returns to the home screen.",
                "கோப்புறையைத் தொட்டால் உள்ளே செல்லும். தலைப்பின் கீழ் உள்ள வரி நீங்கள் வந்த வழியை, ஒவ்வொரு படியாகக் காட்டுகிறது: எந்தப் படியைத் தொட்டாலும் நேராக அங்கே செல்லும்; அந்த வரியை அழுத்திப் பிடித்தால் முழுப் பாதை நகலெடுக்கப்படும். பின் பொத்தான் முன்பு இருந்த கோப்புறைக்குத் திரும்பும். வீடு பொத்தான் முகப்புத் திரைக்குத் திரும்பும்.",
            ),
            topic(
                "Tabs", "தாவல்கள்",
                "Choose \"New tab\" in the ⋮ menu to keep a second folder open, for example the folder you copy from and the folder you copy to. Tap a tab to switch; the × on a tab closes it. Up to eight tabs can be open.",
                "⋮ பட்டியலில் \"புதிய தாவல்\" என்பதைத் தேர்ந்தால், இரண்டாவது கோப்புறையைத் திறந்து வைத்திருக்கலாம்; எடுத்துக்காட்டாக, நகலெடுக்கும் இடமும் சேர்க்கும் இடமும். தாவலைத் தொட்டால் மாறும்; தாவலில் உள்ள × அதை மூடும். எட்டு தாவல்கள் வரை திறக்கலாம்.",
            ),
            topic(
                "Selecting, copying and moving", "தேர்ந்தெடுத்தல், நகலெடுத்தல், நகர்த்தல்",
                "Press and hold a file to tick it, then tap others to tick more. All the actions then stand together under the list; nothing has to be slid sideways. Choose Copy or Move, open the folder where they should go, and press \"Paste here\". The work runs in the background: a line at the bottom shows the progress, and you can keep using the app. A copy is written under a temporary name and gets its real name only when it is complete, so a copy that is stopped never leaves half a file behind.",
                "ஒரு கோப்பை அழுத்திப் பிடித்தால் அது தேர்வாகும்; பின் மற்றவற்றைத் தொட்டு மேலும் தேர்ந்தெடுக்கலாம். அப்போது எல்லாச் செயல்களும் பட்டியலின் கீழே ஒன்றாகத் தெரியும்; பக்கவாட்டில் நகர்த்த வேண்டியதில்லை. \"நகலெடு\" அல்லது \"நகர்த்து\" தேர்ந்து, சேர வேண்டிய கோப்புறையைத் திறந்து, \"இங்கே ஒட்டு\" அழுத்தவும். வேலை பின்னணியில் நடக்கும்: கீழே உள்ள வரி முன்னேற்றத்தைக் காட்டும்; நீங்கள் செயலியைத் தொடர்ந்து பயன்படுத்தலாம். நகல் முதலில் தற்காலிகப் பெயரில் எழுதப்பட்டு, முழுமையான பிறகே உண்மையான பெயரைப் பெறும்; ஆகவே இடையில் நின்ற நகல் அரைகுறைக் கோப்பை விட்டுச் செல்லாது.",
            ),
            topic(
                "When the name is already there", "அதே பெயர் ஏற்கனவே இருந்தால்",
                "If a file with the same name is in the destination, the task stops and asks. \"Keep both\" gives the new one a number, \"Skip\" leaves it out, \"Replace\" overwrites the old one, and only after the new one has arrived completely. Tick \"Do the same for all that follow\" to answer once. Folders with the same name are merged; a folder never replaces a file.",
                "சேரும் இடத்தில் அதே பெயரில் கோப்பு இருந்தால், பணி நின்று உங்களைக் கேட்கும். \"இரண்டையும் வைத்திரு\" புதியதற்கு எண் சேர்க்கும்; \"தவிர்\" அதை விட்டுவிடும்; \"மாற்றி எழுது\" பழையதை மாற்றும், அதுவும் புதியது முழுமையாக வந்த பிறகே. ஒரே முறை பதில் சொல்ல \"மீதமுள்ள எல்லாவற்றுக்கும் இதையே செய்\" என்பதைத் தேர்ந்தெடுக்கவும். ஒரே பெயருள்ள கோப்புறைகள் இணைக்கப்படும்; கோப்புறை ஒருபோதும் கோப்பை மாற்றாது.",
            ),
            topic(
                "Tasks: pause, resume, stop", "பணிகள்: இடைநிறுத்து, தொடர், நிறுத்து",
                "Tap the progress line to open the task list. Each task shows its speed and the time left and can be paused, resumed or stopped. Tasks run one after another. When a task ends with problems, the list names the files and the reason. A notification shows the progress while the app is not on the screen.",
                "முன்னேற்ற வரியைத் தொட்டால் பணிப் பட்டியல் திறக்கும். ஒவ்வொரு பணியும் வேகத்தையும் மீதமுள்ள நேரத்தையும் காட்டும்; அதை இடைநிறுத்தலாம், தொடரலாம், நிறுத்தலாம். பணிகள் ஒன்றன் பின் ஒன்றாக நடக்கும். பணி சிக்கல்களுடன் முடிந்தால், எந்தக் கோப்புகள், என்ன காரணம் என்று பட்டியல் சொல்லும். செயலி திரையில் இல்லாதபோது அறிவிப்பு முன்னேற்றத்தைக் காட்டும்.",
            ),
            topic(
                "Deleting and the recycle bin", "நீக்குதல், மறுசுழற்சித் தொட்டி",
                "Delete moves things to the recycle bin, from where they can be restored to their old place. The bin keeps them for 30 days unless you choose 7 or 15 days or \"until I empty it\" in Settings. In the bin, the two signs beside an item restore it or delete it for good with one tap; tap the item itself to tick several. The bin is a hidden folder named .SmartFileManagerBin on the same storage, so binned files still take room until the bin is emptied. Tick \"Delete for good\" to skip the bin; that cannot be undone.",
                "\"நீக்கு\" என்பது உருப்படிகளை மறுசுழற்சித் தொட்டிக்கு நகர்த்தும்; அங்கிருந்து பழைய இடத்திற்கே மீட்கலாம். தொட்டி அவற்றை 30 நாள் வைத்திருக்கும்; 7 அல்லது 15 நாள், அல்லது \"நானே காலி செய்யும் வரை\" என்றும் அமைப்புகளில் தேர்வு செய்யலாம். தொட்டியில், ஓர் உருப்படியின் அருகிலுள்ள இரண்டு குறிகள் ஒரே தொடுதலில் அதை மீட்கும் அல்லது நிரந்தரமாக நீக்கும்; பலவற்றைத் தேர்ந்தெடுக்க உருப்படியையே தொடவும். தொட்டி என்பது அதே சேமிப்பகத்தில் உள்ள .SmartFileManagerBin என்ற மறைந்த கோப்புறை; ஆகவே தொட்டியைக் காலி செய்யும் வரை அவை இடத்தை எடுத்துக்கொள்ளும். தொட்டியைத் தவிர்க்க \"நிரந்தரமாக நீக்கு\" என்பதைத் தேர்ந்தெடுக்கவும்; அதைத் திரும்பப் பெற முடியாது.",
            ),
            topic(
                "Search", "தேடல்",
                "Tap the magnifier and type part of a name. Words can be in any order and capital letters do not matter. * stands for any letters and ? for one letter, so *.pdf finds every PDF. Search \"In this folder\" or \"On the whole phone\". Tap a found folder to open it, or press and hold a result to tick it.",
                "உருப்பெருக்கியைத் தொட்டு, பெயரின் ஒரு பகுதியை எழுதவும். சொற்கள் எந்த வரிசையிலும் இருக்கலாம்; பெரிய, சிறிய எழுத்து வேறுபாடு இல்லை. * என்பது எத்தனை எழுத்துகளுக்கும், ? என்பது ஒரு எழுத்துக்கும் பதிலாக நிற்கும்; *.pdf என்று எழுதினால் எல்லா PDF கோப்புகளும் கிடைக்கும். \"இந்தக் கோப்புறையில்\" அல்லது \"முழு போனிலும்\" தேடலாம். கிடைத்த கோப்புறையைத் தொட்டால் திறக்கும்; முடிவை அழுத்திப் பிடித்தால் தேர்வாகும்.",
            ),
            topic(
                "Bookmarks", "புக்மார்க்குகள்",
                "Open a folder you use often and choose \"Bookmark this folder\" in the ⋮ menu, or tick a folder and choose Bookmark. It then appears on the home screen. The × beside a bookmark removes the bookmark only, never the folder.",
                "அடிக்கடி பயன்படுத்தும் கோப்புறையைத் திறந்து, ⋮ பட்டியலில் \"இந்தக் கோப்புறையைப் புக்மார்க் செய்\" என்பதைத் தேர்ந்தெடுக்கவும்; அல்லது கோப்புறையைத் தேர்ந்து \"புக்மார்க்\" அழுத்தவும். அது முகப்புத் திரையில் தோன்றும். புக்மார்க்கின் அருகிலுள்ள × புக்மார்க்கை மட்டுமே நீக்கும்; கோப்புறையை அல்ல.",
            ),
            topic(
                "Memory card and USB drive", "மெமரி கார்டு, USB டிரைவ்",
                "A memory card or a USB drive appears on the home screen as soon as Android has mounted it. On Android 11 and later it can be read and changed like the phone's own storage. On Android 8 to 10, Android lets this app read a card but not change it. Before pulling out a drive, wait until no task is running.",
                "மெமரி கார்டு அல்லது USB டிரைவை ஆண்ட்ராய்டு இணைத்தவுடன், அது முகப்புத் திரையில் தோன்றும். ஆண்ட்ராய்டு 11 மற்றும் அதன் பிறகு, போனின் சொந்தச் சேமிப்பகம் போலவே அதைப் படிக்கலாம், மாற்றலாம். ஆண்ட்ராய்டு 8 முதல் 10 வரை, கார்டைப் படிக்க மட்டுமே இந்தச் செயலிக்கு ஆண்ட்ராய்டு அனுமதிக்கிறது; மாற்ற முடியாது. டிரைவை அகற்றும் முன், எந்தப் பணியும் நடக்கவில்லை என்பதை உறுதி செய்யவும்.",
            ),
            topic(
                "Archives: ZIP, 7z, TAR", "சுருக்கக் கோப்புகள்: ZIP, 7z, TAR",
                "Tap a ZIP, 7z or TAR file to look inside without unpacking it. \"Extract everything\" puts the contents into a new folder next to the archive; tick entries first to extract only those. The quick way: press and hold the archive in its folder and choose Extract; one tap puts everything into a new folder in the same place. To make an archive, tick files or folders and choose Compress: ZIP, 7z, TAR.GZ or TAR. A 7z file with a password can be opened; making password-locked archives and opening password-locked ZIP files are not in this version, and RAR files cannot be opened.",
                "ZIP, 7z அல்லது TAR கோப்பைத் தொட்டால், பிரிக்காமலே உள்ளே பார்க்கலாம். \"அனைத்தையும் பிரித்தெடு\" என்பது உள்ளடக்கத்தை அந்தக் கோப்பின் அருகில் புதிய கோப்புறையில் வைக்கும்; சிலவற்றை மட்டும் பிரிக்க, முதலில் அவற்றைத் தேர்ந்தெடுக்கவும். விரைவான வழி: கோப்புறையில் அந்தக் கோப்பை அழுத்திப் பிடித்து \"பிரித்தெடு\" அழுத்தவும்; ஒரே தொடுதலில் எல்லாம் அதே இடத்தில் புதிய கோப்புறைக்குச் செல்லும். சுருக்கக் கோப்பு உருவாக்க, கோப்புகளை அல்லது கோப்புறைகளைத் தேர்ந்து \"சுருக்கு\" அழுத்தவும்: ZIP, 7z, TAR.GZ அல்லது TAR. கடவுச்சொல் உள்ள 7z கோப்பைத் திறக்கலாம்; கடவுச்சொல் பூட்டுடன் உருவாக்குவதும், கடவுச்சொல் பூட்டிய ZIP கோப்புகளைத் திறப்பதும் இந்தப் பதிப்பில் இல்லை; RAR கோப்புகளைத் திறக்க முடியாது.",
            ),
            topic(
                "File details and checksums", "கோப்பு விவரங்கள், சரிபார்ப்புத் தொகைகள்",
                "Tick one or more items and choose Details to see the place, kind, date and exact size; for folders the files inside are counted. For a single file, \"Checksums\" works out MD5, SHA-1, SHA-256 and SHA-512, which you can compare with the values a website publishes to be sure a download is unchanged. Tap a value to copy it.",
                "ஒன்று அல்லது பல உருப்படிகளைத் தேர்ந்து \"விவரங்கள்\" அழுத்தினால், இடம், வகை, நாள், துல்லியமான அளவு தெரியும்; கோப்புறைகளுக்கு உள்ளே உள்ள கோப்புகள் எண்ணப்படும். ஒரு கோப்புக்கு, \"சரிபார்ப்புத் தொகைகள்\" என்பது MD5, SHA-1, SHA-256, SHA-512 ஆகியவற்றைக் கணக்கிடும்; பதிவிறக்கிய கோப்பு மாறவில்லை என்பதை உறுதி செய்ய, இணையதளம் வெளியிடும் மதிப்புகளுடன் ஒப்பிடலாம். மதிப்பைத் தொட்டால் நகலெடுக்கப்படும்.",
            ),
            topic(
                "Wi-Fi transfer to a computer, TV or phone", "கணினி, டிவி, போனுக்கு வைஃபை பரிமாற்றம்",
                "Choose Wi-Fi transfer on the home screen, pick the folder the other device may see, and switch it on. The phone shows an address and a six-digit code. Type the address into the browser of a computer, a TV or another phone on the same Wi-Fi, exactly as shown, and enter the code. If the browser changes the address to https by itself, it first shows a warning about the certificate, because the certificate is the phone's own; choose \"Advanced\" and then \"Continue\", and the page opens. That device can then download files and, if you allow it, send files to the phone. While the address is on show the phone's screen stays on, and the page says whether another device has reached the phone; when the address does not open, that line and the hints under it show where to look. Five wrong codes lock the page until you press \"New code\". It switches itself off after 30 minutes without use.",
                "முகப்புத் திரையில் \"வைஃபை பரிமாற்றம்\" தேர்ந்து, மற்ற கருவிக்குத் தெரிய வேண்டிய கோப்புறையைத் தேர்ந்து, இயக்கவும். போன் ஒரு முகவரியையும் ஆறு இலக்கக் குறியீட்டையும் காட்டும். அதே வைஃபையில் உள்ள கணினி, டிவி அல்லது வேறொரு போனின் உலாவியில் அந்த முகவரியைக் காட்டியபடியே எழுதி, குறியீட்டை உள்ளிடவும். உலாவி தானாகவே முகவரியை https ஆக மாற்றினால், சான்றிதழ் போனின் சொந்தமானது என்பதால் முதலில் ஓர் எச்சரிக்கையைக் காட்டும்; \"Advanced\" தேர்ந்து, பின் \"Continue\" தேர்ந்தால் பக்கம் திறக்கும். பின் அந்தக் கருவி கோப்புகளைப் பதிவிறக்கலாம்; நீங்கள் அனுமதித்தால் போனுக்குக் கோப்புகளை அனுப்பலாம். முகவரி காட்டப்படும் வரை போனின் திரை அணையாது; வேறொரு கருவி போனை அடைந்ததா என்பதையும் அந்தப் பக்கம் சொல்லும்; முகவரி திறக்காவிட்டால், அந்த வரியும் அதன் கீழுள்ள குறிப்புகளும் எங்கே பார்க்க வேண்டும் என்று காட்டும். ஐந்து தவறான குறியீடுகள் வந்தால், \"புதிய குறியீடு\" அழுத்தும் வரை பக்கம் பூட்டப்படும். 30 நிமிடம் பயன்படுத்தாவிட்டால் தானாக அணையும்.",
            ),
            topic(
                "Wi-Fi transfer: what to be careful about", "வைஃபை பரிமாற்றம்: கவனிக்க வேண்டியவை",
                "The page works only inside your local network, and only the folder you chose is visible. But the address the phone shows is not encrypted: someone on the same Wi-Fi who records the traffic can read the files being sent. When a browser uses https instead, the traffic is encrypted with the phone's own certificate, which is made anew each time and which the browser cannot verify; that stops a listener, but not someone on the network who pretends to be the phone. Use it at home or over the phone's own hotspot, not on public Wi-Fi, and switch it off when you have finished. The phone lists every sign-in and every file taken or sent.",
                "இந்தப் பக்கம் உங்கள் உள்ளூர் வலைக்குள் மட்டுமே வேலை செய்யும்; நீங்கள் தேர்ந்த கோப்புறை மட்டுமே தெரியும். ஆனால் போன் காட்டும் முகவரி மறையாக்கம் செய்யப்படாதது: அதே வைஃபையில் போக்குவரத்தைப் பதிவு செய்யும் ஒருவர், அனுப்பப்படும் கோப்புகளைப் படிக்க முடியும். உலாவி https பயன்படுத்தினால், போக்குவரத்து போனின் சொந்தச் சான்றிதழால் மறையாக்கப்படும்; அந்தச் சான்றிதழ் ஒவ்வொரு முறையும் புதிதாக உருவாகும், உலாவியால் அதைச் சரிபார்க்க முடியாது. அது ஒட்டுக்கேட்பவரைத் தடுக்கும்; ஆனால் வலையில் இருந்துகொண்டு போனாக நடிப்பவரைத் தடுக்காது. வீட்டிலோ போனின் சொந்த ஹாட்ஸ்பாட்டிலோ பயன்படுத்துங்கள்; பொது வைஃபையில் வேண்டாம்; முடிந்ததும் அணையுங்கள். ஒவ்வொரு இணைப்பையும், எடுக்கப்பட்ட, அனுப்பப்பட்ட ஒவ்வொரு கோப்பையும் போன் பட்டியலிடும்.",
            ),
            topic(
                "App files (APK)", "செயலிக் கோப்புகள் (APK)",
                "This app does not install apps and does not ask Android for the permission to do so. You can copy, move, share and look inside an APK file. To install one, open it in the phone's own Files app, and install only what comes from a source you trust.",
                "இந்தச் செயலி, செயலிகளை நிறுவாது; அதற்கான அனுமதியையும் ஆண்ட்ராய்டிடம் கேட்காது. APK கோப்பை நகலெடுக்கலாம், நகர்த்தலாம், பகிரலாம், உள்ளே பார்க்கலாம். நிறுவ, போனின் சொந்த Files செயலியில் அதைத் திறக்கவும்; நீங்கள் நம்பும் இடத்திலிருந்து வந்ததை மட்டுமே நிறுவுங்கள்.",
            ),
            topic(
                "Language, colours and updates", "மொழி, நிறம், புதுப்பிப்புகள்",
                "The app opens in Tamil. Settings (the gear at the top of the home screen) switches between Tamil and English. Settings also chooses the colours: a white page by day that turns dark by itself from 7 in the evening to 6 in the morning, or the phone's own dark mode, or always white, or always dark. Once the app is published, it looks at most once a day on the official website for a newer version and, if there is one, offers to open the website in your browser. It never downloads or installs an update itself.",
                "செயலி தமிழில் திறக்கும். அமைப்புகள் (முகப்புத் திரையின் மேலே உள்ள பற்சக்கரக் குறி) தமிழ், ஆங்கிலம் இடையே மாற்றும். நிறத்தையும் அமைப்புகளிலேயே தேர்வு செய்யலாம்: பகலில் வெள்ளைப் பின்னணி, மாலை 7 மணி முதல் காலை 6 மணி வரை தானாக இருண்ட பின்னணி; அல்லது போனின் சொந்த இருள் முறை; அல்லது எப்போதும் வெள்ளை; அல்லது எப்போதும் இருள். செயலி வெளியிடப்பட்ட பிறகு, நாளுக்கு அதிகபட்சம் ஒரு முறை அதிகாரப்பூர்வ இணையதளத்தில் புதிய பதிப்பு உள்ளதா என்று பார்க்கும்; இருந்தால், உங்கள் உலாவியில் இணையதளத்தைத் திறக்க முன்வரும். புதுப்பிப்பைத் தானாகப் பதிவிறக்காது, நிறுவாது.",
            ),
        ),
    )
}
