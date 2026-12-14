# Android TV Guard 1.5.10

This is the same APK file that was tested, not a rebuild. It installs over 1.5.7 without uninstalling; favourites, hidden apps and settings are kept.

## Data use on the status strip

- Directly right of the internet-quality word the strip shows today's download and upload, for example `500 MB ↓ 345 MB ↑`.
- While the strip is on, **Tools & Settings** has a **Data usage** card as its first card. It opens a screen with download, upload and total for **today** and **this month**. Today starts again at midnight and the month on the 1st, in the TV's own time zone. The totals survive standby and a restart.
- The numbers are Android's own counters for the whole TV: every app together, traffic inside your home network included. Your internet provider's figure can differ. Counting runs only while the status strip is switched on. No new permission, and nothing leaves the TV.

## Browser remote (Wi-Fi hub)

- **The remote lists the apps of the TV it is opened from.** Before, every TV showed the same four fixed buttons. The list is read from that TV each time the page loads, with icons and a search box, and the page heading names the TV.
- **Touch pad:** swipe for the arrow keys, tap for OK, hold for a long press, two-finger tap for Back. A second mode draws a mouse pointer on the TV.
- **Restart** and **Power off** buttons; both ask first. Also media keys, Enter, and hold-to-repeat.
- **What Android allows.** Android does not let an ordinary app press keys in other apps, click in them, or switch a TV off. Outside TV Guard's own screen these need a rooted TV, or Shizuku running on the TV with TV Guard allowed in it. Without either, the page says so instead of pretending. The mouse pointer also needs "Display over other apps" for TV Guard.
- **Shizuku is now also used by the remote.** Earlier versions used Shizuku only for the read-only diagnostics screen. From this version, when you switch on **Browser remote controls**, the remote sends its keys, clicks, app launches and the restart or power-off command through root or through Shizuku. The diagnostics screen itself is still read-only.

## Safety fixes in the hub

- A plain link, an image on a web page, or another website open on a phone in the same Wi-Fi could press keys or delete files on the TV. Everything that changes the TV now has to be sent by the hub's own page.
- The page said "Launched" when Android had silently blocked the launch. It now says it was blocked and what to allow.
- Delete asks before it deletes.
- Text that Android's typing command cannot type (Tamil and other non-English letters) is refused with an explanation instead of being half typed.

The hub still has **no password and no encryption**. With Browser remote controls on, anyone on the same network can use the remote, including Power off. Keep the switch off when you do not need it.

## What was tested

- The exact file passed 120 unit tests, lint, and on an Android TV emulator: a differently signed APK was refused, updates from 1.5.3 and 1.5.7 kept the launcher data, and the eight remote-navigation tests passed, including one that checks the remote page lists exactly that TV's apps.
- The owner installed it on one physical TV box (RockChip, Android 14) and reported that it works: today's data use on the strip, the Data usage screen, the remote listing that TV's own apps, and Restart.
- **Not tested:** other TV models and remotes; Shizuku on a physical TV (it was tried on an emulator with the real Shizuku app); how Power off behaves on different TVs; the midnight and 1st-of-month restart of the totals; whether the data figures agree with a router or provider. This is not a device-compatibility or security certification.

SHA-256 of `Android-TV-Guard-v1.5.10.apk`: `86abb798d7170e6e4c94fb4a314f0e3d0fa8111db696b91c6543e165d64d3e74`

## தமிழ்

சோதிக்கப்பட்ட அதே APK கோப்புதான் இது; மறுபடி உருவாக்கப்படவில்லை. 1.5.7-இன் மேல் நேரடியாக நிறுவலாம்; பிடித்தவை, மறைத்த செயலிகள், அமைப்புகள் அப்படியே இருக்கும்.

### நிலைப் பட்டையில் டேட்டா பயன்பாடு

- இணையத் தர வார்த்தைக்கு வலப்புறம், இன்றைய பதிவிறக்கமும் பதிவேற்றமும் காட்டப்படும். எடுத்துக்காட்டு: `500 MB ↓ 345 MB ↑`.
- பட்டை இயக்கத்தில் இருக்கும்போது, **கருவிகள் & அமைப்புகள்** பக்கத்தின் முதல் அட்டை **டேட்டா பயன்பாடு**. அதைத் திறந்தால் **இன்று**, **இந்த மாதம்** இரண்டுக்கும் பதிவிறக்கம், பதிவேற்றம், மொத்தம் தெரியும். இன்றைய கணக்கு நள்ளிரவிலும், மாதக் கணக்கு 1-ஆம் தேதியிலும் டிவியின் நேர மண்டலப்படி மீண்டும் தொடங்கும். டிவியை அணைத்து இயக்கினாலும் மொத்தங்கள் இருக்கும்.
- இவை முழு டிவிக்கான Android-இன் சொந்தக் கணக்குகள்: எல்லாச் செயலிகளும், வீட்டு நெட்வொர்க்கிற்குள் நடக்கும் போக்குவரத்தும் சேர்ந்தவை. இணைய நிறுவனத்தின் கணக்கு வேறுபடலாம். பட்டை இயக்கத்தில் இருக்கும்போது மட்டுமே எண்ணப்படும். புதிய அனுமதி இல்லை; எதுவும் டிவியை விட்டு வெளியே போகாது.

### உலாவி ரிமோட் (வைஃபை மையம்)

- **எந்த டிவியிலிருந்து பக்கம் திறக்கப்படுகிறதோ அந்த டிவியின் செயலிகளையே ரிமோட் காட்டும்.** முன்பு எல்லா டிவியிலும் அதே நான்கு நிலையான பொத்தான்கள் இருந்தன. இப்போது பக்கம் திறக்கும் ஒவ்வொரு முறையும் அந்த டிவியிலிருந்து பட்டியல் படிக்கப்படும்; ஐகான்களும் தேடல் பெட்டியும் உண்டு; பக்கத் தலைப்பில் டிவியின் பெயர் இருக்கும்.
- **தொடு பலகை:** அம்பு விசைகளுக்கு விரலை இழுக்கவும், OK-க்கு தட்டவும், நீண்ட அழுத்தத்திற்கு அழுத்திப் பிடிக்கவும், Back-க்கு இரண்டு விரலால் தட்டவும். இரண்டாவது முறையில் டிவியில் மவுஸ் சுட்டி தோன்றும்.
- **மறுதொடக்கம்**, **அணை** பொத்தான்கள்; இரண்டும் முதலில் உறுதி கேட்கும். மீடியா விசைகள், Enter, அழுத்திப் பிடித்தால் தொடர்ந்து அனுப்புதல் ஆகியவையும் உண்டு.
- **Android அனுமதிப்பது.** சாதாரண செயலி வேறு செயலிகளில் விசை அழுத்தவோ, கிளிக் செய்யவோ, டிவியை அணைக்கவோ Android அனுமதிக்காது. TV Guard திரைக்கு வெளியே இவற்றுக்கு ரூட் செய்யப்பட்ட டிவி, அல்லது டிவியில் இயங்கும் Shizuku-வில் TV Guard-க்கு அனுமதி தேவை. இரண்டும் இல்லையென்றால், நடந்ததுபோல் காட்டாமல் பக்கம் அதைச் சொல்லும். மவுஸ் சுட்டிக்கு TV Guard-க்கு "பிற செயலிகளின் மேல் காட்டு" அனுமதியும் தேவை.
- **இப்போது ரிமோட்டும் Shizuku-வைப் பயன்படுத்துகிறது.** முந்தைய பதிப்புகள் Shizuku-வைப் படிக்க மட்டுமான விவரத் திரைக்கு மட்டும் பயன்படுத்தின. இந்தப் பதிப்பிலிருந்து, **உலாவி ரிமோட் கட்டுப்பாடுகள்** இயக்கப்பட்டால், விசைகள், கிளிக், செயலி திறப்பு, மறுதொடக்கம் அல்லது அணைப்புக் கட்டளை ஆகியவை ரூட் அல்லது Shizuku வழியாக அனுப்பப்படும். விவரத் திரை இன்னும் படிக்க மட்டுமே.

### மையத்தில் பாதுகாப்புத் திருத்தங்கள்

- ஒரு சாதாரண இணைப்பு, இணையப் பக்கத்திலுள்ள படம், அல்லது அதே வைஃபையில் உள்ள போனில் திறந்திருக்கும் வேறு இணையதளம் டிவியில் விசை அழுத்தவோ கோப்புகளை அழிக்கவோ முடிந்தது. இனி டிவியை மாற்றும் எதுவும் மையத்தின் சொந்தப் பக்கத்திலிருந்தே அனுப்பப்பட வேண்டும்.
- Android அமைதியாகத் தடுத்தபோதும் பக்கம் "திறக்கப்பட்டது" என்றது. இப்போது தடுக்கப்பட்டது என்றும் எதை அனுமதிக்க வேண்டும் என்றும் சொல்லும்.
- அழிக்கும் முன் உறுதி கேட்கும்.
- Android-இன் தட்டச்சுக் கட்டளையால் எழுத முடியாத உரை (தமிழ் மற்றும் பிற ஆங்கிலம் அல்லாத எழுத்துகள்) பாதி எழுதப்படாமல், விளக்கத்துடன் மறுக்கப்படும்.

மையத்திற்கு இன்னும் **கடவுச்சொல்லும் குறியாக்கமும் இல்லை**. உலாவி ரிமோட் இயக்கத்தில் இருந்தால், அதே நெட்வொர்க்கில் உள்ள யாரும் ரிமோட்டைப் பயன்படுத்தலாம்; டிவியை அணைக்கவும் முடியும். தேவையில்லாதபோது சுவிட்சை அணைத்து வையுங்கள்.

### சோதிக்கப்பட்டவை

- இதே கோப்பு 120 unit test, lint ஆகியவற்றிலும், Android TV emulator-இலும் தேர்ச்சி பெற்றது: வேறு கையொப்பமுள்ள APK மறுக்கப்பட்டது; 1.5.3, 1.5.7-இலிருந்து புதுப்பித்தபோது launcher தரவு பாதுகாக்கப்பட்டது; எட்டு ரிமோட் வழிசெலுத்தல் சோதனைகளும் தேர்ச்சி பெற்றன.
- உரிமையாளர் இதை ஒரு உண்மையான டிவி பெட்டியில் (RockChip, Android 14) நிறுவி, வேலை செய்கிறது என்று தெரிவித்தார்: பட்டையில் இன்றைய டேட்டா, டேட்டா பயன்பாட்டுத் திரை, அந்த டிவியின் சொந்தச் செயலிகளைக் காட்டும் ரிமோட், மறுதொடக்கம்.
- **சோதிக்கப்படவில்லை:** பிற டிவி மாடல்கள், ரிமோட்கள்; உண்மையான டிவியில் Shizuku (உண்மையான Shizuku செயலியுடன் emulator-இல் மட்டும் சோதிக்கப்பட்டது); வெவ்வேறு டிவிகளில் அணைப்பு எப்படி நடக்கும் என்பது; நள்ளிரவிலும் 1-ஆம் தேதியிலும் மொத்தங்கள் மீண்டும் தொடங்குவது; டேட்டா எண்கள் ரௌட்டர் அல்லது நிறுவனக் கணக்குடன் ஒத்துப்போகுமா என்பது. இது சாதன இணக்கத்தன்மை அல்லது பாதுகாப்புச் சான்று அல்ல.
