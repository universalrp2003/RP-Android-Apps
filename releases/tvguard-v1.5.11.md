# Android TV Guard 1.5.11

This is the same APK file that was tested, not a rebuild. It installs over 1.5.10 without uninstalling; favourites, hidden apps and settings are kept.

This version changes how the Wi-Fi hub page looks on a phone, and three texts inside the app. Nothing else changed: the launcher, the status strip, data usage and what the remote can do are as in 1.5.10.

## The hub page on a phone

- **The page is readable when the phone browser is in "Desktop site" mode.** In that mode a phone browser lays every page out about 980 px wide. The hub page then showed three columns side by side in tiny print, and after zooming in it had to be dragged sideways. The page now enlarges itself to phone size in that case. A phone in normal mode, a tablet and a laptop are not enlarged.
- **A long file name no longer widens the page.** A name without spaces or hyphens made the page wider than the phone even in normal mode. Such a name now breaks onto the next line.
- **Each file is its own block on a phone:** the name, then size and date, then its buttons. Download, Install on TV and Delete are larger (36 px high, were 27 px) and no longer overlap.
- The page heading and the TV name wrap onto a second line instead of being squeezed side by side.
- The touch pad allows for the enlarged page, so a swipe and the mouse pointer keep the same pace in both modes.

## Power buttons

- **Sleep / Wake** and **Power off** carry a small drawn icon. On some phones the old sign in front of Sleep / Wake was an empty box.

## Shizuku texts inside the app

- Since 1.5.10 the browser remote, when **Browser remote controls** is switched on, sends its keys, restart and power off through root or Shizuku. The app's own Shizuku card and diagnostics screen still called Shizuku read-only. They now say that the remote uses it too, in English and Tamil. The diagnostics screen itself still only reads. No behaviour changed.

The hub still has **no password and no encryption**. With Browser remote controls on, anyone on the same network can use the remote, including Power off. Keep the switch off when you do not need it.

## What was tested

- The exact file passed 120 unit tests, lint, and on an Android TV emulator: a differently signed APK was refused, updates from 1.5.3 and 1.5.10 kept the launcher data, and the eight remote-navigation tests passed. The page's own script passed its 20 tests.
- The page was measured in a desktop Chromium that was told to behave like a phone, in normal mode and in "Desktop site" mode.
- The owner installed it on one physical TV box (RockChip, Android 14) and opened the hub page in Brave on one Android phone. The owner's screenshots show version 1.5.11, the page in one column with readable print, the drawn icons, the file list as blocks and the new Shizuku texts. The owner reported switching between desktop and mobile mode twice with everything fine.
- **Not tested:** other phones and browsers (Safari; Firefox for Android older than version 126 does not support the enlargement, and the page stays as it was in 1.5.10 there); the touch pad and mouse pointer in "Desktop site" mode on a real phone; other TV models and remotes; how Power off behaves on different TVs. Restart and Power off were not sent in any test of this version. This is not a device-compatibility or security certification.

SHA-256 of `Android-TV-Guard-v1.5.11.apk`: `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`

## தமிழ்

சோதிக்கப்பட்ட அதே APK கோப்புதான் இது; மறுபடி உருவாக்கப்படவில்லை. 1.5.10-இன் மேல் நேரடியாக நிறுவலாம்; பிடித்தவை, மறைத்த செயலிகள், அமைப்புகள் அப்படியே இருக்கும்.

இந்தப் பதிப்பில் மாறியவை: வைஃபை மையப் பக்கம் போனில் தோன்றும் விதம், செயலிக்குள் உள்ள மூன்று உரைகள். வேறு எதுவும் மாறவில்லை: launcher, நிலைப் பட்டை, டேட்டா பயன்பாடு, ரிமோட் செய்யக்கூடியவை ஆகியவை 1.5.10-இல் இருந்தபடியே உள்ளன.

### போனில் மையப் பக்கம்

- **போன் உலாவி "Desktop site" முறையில் இருந்தாலும் பக்கத்தைப் படிக்க முடியும்.** அந்த முறையில் போன் உலாவி எல்லாப் பக்கத்தையும் சுமார் 980 px அகலத்தில் அமைக்கும். அப்போது மையப் பக்கம் மூன்று பத்திகளாக, மிகச் சிறிய எழுத்தில் தெரிந்தது; பெரிதாக்கிய பின் பக்கவாட்டில் இழுக்க வேண்டியிருந்தது. இப்போது அந்த நிலையில் பக்கம் தானாகவே போன் அளவுக்குப் பெரிதாகும். சாதாரண முறையில் உள்ள போன், டேப்லெட், லேப்டாப் ஆகியவற்றில் பக்கம் பெரிதாக்கப்படாது.
- **நீண்ட கோப்புப் பெயர் இனி பக்கத்தை அகலமாக்காது.** இடைவெளியோ இணைப்புக்கோடோ இல்லாத பெயர், சாதாரண முறையிலும் பக்கத்தைப் போனை விட அகலமாக்கியது. இப்போது அப்படிப்பட்ட பெயர் அடுத்த வரிக்கு உடையும்.
- **போனில் ஒவ்வொரு கோப்பும் தனித் தொகுதி:** பெயர், பிறகு அளவும் தேதியும், பிறகு அதன் பொத்தான்கள். Download, Install on TV, Delete பொத்தான்கள் பெரிதாக்கப்பட்டன (உயரம் 36 px; முன்பு 27 px); அவை இனி ஒன்றின் மேல் ஒன்று ஏறாது.
- பக்கத் தலைப்பும் டிவியின் பெயரும் பக்கம் பக்கமாக நெருக்கப்படாமல், இரண்டாவது வரிக்கு மடியும்.
- பெரிதாக்கப்பட்ட பக்கத்தைத் தொடு பலகை கணக்கில் கொள்கிறது; ஆகவே இரண்டு முறையிலும் விரல் இழுப்பும் மவுஸ் சுட்டியும் ஒரே வேகத்தில் இருக்கும்.

### மின் பொத்தான்கள்

- **Sleep / Wake**, **Power off** பொத்தான்களில் இப்போது வரையப்பட்ட சிறிய ஐகான் உள்ளது. சில போன்களில் Sleep / Wake-க்கு முன் இருந்த பழைய குறி வெற்றுப் பெட்டியாகத் தெரிந்தது.

### செயலிக்குள் Shizuku உரைகள்

- 1.5.10 முதல், **உலாவி ரிமோட் கட்டுப்பாடுகள்** இயக்கத்தில் இருந்தால், ரிமோட் தன் விசைகள், மறுதொடக்கம், அணைப்பு ஆகியவற்றை ரூட் அல்லது Shizuku வழியாக அனுப்புகிறது. ஆனால் செயலியின் Shizuku அட்டையும் விவரத் திரையும் Shizuku படிக்க மட்டுமே என்று சொல்லிக்கொண்டிருந்தன. இப்போது ரிமோட்டும் அதைப் பயன்படுத்துகிறது என்று ஆங்கிலத்திலும் தமிழிலும் சொல்கின்றன. விவரத் திரை இன்னும் படிக்க மட்டுமே செய்யும். செயல்பாடு எதுவும் மாறவில்லை.

மையத்திற்கு இன்னும் **கடவுச்சொல்லும் குறியாக்கமும் இல்லை**. உலாவி ரிமோட் இயக்கத்தில் இருந்தால், அதே நெட்வொர்க்கில் உள்ள யாரும் ரிமோட்டைப் பயன்படுத்தலாம்; டிவியை அணைக்கவும் முடியும். தேவையில்லாதபோது சுவிட்சை அணைத்து வையுங்கள்.

### சோதிக்கப்பட்டவை

- இதே கோப்பு 120 unit test, lint ஆகியவற்றிலும், Android TV emulator-இலும் தேர்ச்சி பெற்றது: வேறு கையொப்பமுள்ள APK மறுக்கப்பட்டது; 1.5.3, 1.5.10-இலிருந்து புதுப்பித்தபோது launcher தரவு பாதுகாக்கப்பட்டது; எட்டு ரிமோட் வழிசெலுத்தல் சோதனைகளும் தேர்ச்சி பெற்றன. பக்கத்தின் சொந்த script அதன் 20 சோதனைகளிலும் தேர்ச்சி பெற்றது.
- போன் போல நடந்துகொள்ளும்படி அமைக்கப்பட்ட கணினி Chromium-இல், சாதாரண முறையிலும் "Desktop site" முறையிலும் பக்கம் அளக்கப்பட்டது.
- உரிமையாளர் இதை ஒரு உண்மையான டிவி பெட்டியில் (RockChip, Android 14) நிறுவி, ஒரு Android போனில் Brave உலாவியில் மையப் பக்கத்தைத் திறந்தார். அவர் அனுப்பிய திரைப்படங்களில் பதிப்பு 1.5.11, ஒரே பத்தியில் படிக்கக்கூடிய எழுத்துடன் பக்கம், வரையப்பட்ட ஐகான்கள், தொகுதிகளாகக் கோப்புப் பட்டியல், புதிய Shizuku உரைகள் தெரிகின்றன. Desktop, mobile முறைகளுக்கு இடையே இரண்டு முறை மாற்றிப் பார்த்ததாகவும் எல்லாம் சரியாக இருப்பதாகவும் அவர் தெரிவித்தார்.
- **சோதிக்கப்படவில்லை:** பிற போன்கள், உலாவிகள் (Safari; பதிப்பு 126-க்கு முந்தைய Android Firefox இந்தப் பெரிதாக்கலை ஆதரிக்காது, அங்கே பக்கம் 1.5.10-இல் இருந்தபடியே இருக்கும்); உண்மையான போனில் "Desktop site" முறையில் தொடு பலகையும் மவுஸ் சுட்டியும்; பிற டிவி மாடல்கள், ரிமோட்கள்; வெவ்வேறு டிவிகளில் அணைப்பு எப்படி நடக்கும் என்பது. இந்தப் பதிப்பின் எந்தச் சோதனையிலும் மறுதொடக்கமும் அணைப்பும் அனுப்பப்படவில்லை. இது சாதன இணக்கத்தன்மைக்கோ பாதுகாப்புக்கோ ஆன சான்றிதழ் அல்ல.

`Android-TV-Guard-v1.5.11.apk` கோப்பின் SHA-256: `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`
