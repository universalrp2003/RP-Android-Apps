# Voice Notes 1.3.5 / code 9

- Fixed three swapped Tamil/English labels: the Stop button, the "no speech recogniser" message and the Dictate button now show the right language in each mode.
- The speech recogniser now reads the language live when it reports an error or a result, so switching Tamil/English takes effect immediately instead of staying with the language from when listening started. Dictated text is limited to the existing maximum note length, and a failed save now keeps its error message instead of being cleared straight afterwards.
- Leaving the app or locking the phone now cancels active microphone dictation at once, releasing the microphone instead of leaving it listening in the background of the stopped screen.
- Deleting a note now asks for confirmation first, in both languages, and the Edit and Delete icons are proper IconButton targets of at least 48 dp, so a tap on Edit cannot land on Delete. The app version and the bilingual numbered list of our apps are now shown in Help / About alongside the existing credits and project links.
- Cleartext traffic is disabled in the manifest, and the release APK is built only for arm64-v8a and armeabi-v7a. HD neural playback still needs the internet and sends only the selected note text after the existing disclosure, and automatic update checks remain enabled, so this app is no longer described as offline-only.
- Same package and established signer as 1.3.4; update in place, do not uninstall or clear data. Uninstalling may erase local data; saved notes are intended to remain on a normal update. No new permissions and no old asset replacement. These exact new bytes were not installed on a phone and no physical-device test is claimed.

## தமிழ்

- மூன்று மாறிய தமிழ்/ஆங்கிலச் சொற்கள் சரி செய்யப்பட்டன: நிறுத்துப் பொத்தான், பேச்சு அறிதல் இல்லை என்ற செய்தி மற்றும் பேசுங்கள் பொத்தான் ஒவ்வொரு மொழியிலும் சரியாகத் தெரியும்.
- பேச்சு அறிதல் பிழையையோ முடிவையோ அறிவிக்கும்போது மொழியை உடனடியாகப் படிக்கும்; எனவே தமிழ்/ஆங்கிலத்தை மாற்றுவது உடனே செயல்படும். பேசிய உரை அதிகபட்சக் குறிப்பு நீளத்திற்கு வரம்பிடப்படும்; சேமிப்புத் தோல்விச் செய்தி உடனே அழிக்கப்படாமல் இருக்கும்.
- செயலியை விட்டு வெளியேறும்போதோ போனைப் பூட்டும்போதோ செயலில் உள்ள மைக் பதிவு உடனே நிறுத்தப்படும்; மைக் திறந்தே இருக்காது.
- குறிப்பை நீக்குவதற்கு முன் இரு மொழிகளிலும் உறுதிப்படுத்தல் கேட்கும்; திருத்து மற்றும் நீக்கு சின்னங்கள் பெரிய தொடு இலக்குகளாக இருக்கும். பதிப்பும் எண்ணிடப்பட்ட செயலிப் பட்டியலும் உதவி / பற்றியில் தெரியும்.
- மறைகுறியாக்கம் இல்லா இணையப் போக்குவரத்து முடக்கப்பட்டது; வெளியீட்டுக் கோப்பு இரண்டு வகை செயலிகளுக்கு மட்டுமே உருவாகிறது. HD வாசிப்புக்கு இணையம் தேவை; எனவே இந்தச் செயலி இனி முழு ஆஃப்லைன் என விவரிக்கப்படாது.
- 1.3.4 போன்ற ஒரே கையொப்பத்திலேயே வழக்கமான புதுப்பிப்பு. நீக்கவோ தரவை அழிக்கவோ வேண்டாம்; நீக்கினால் உள்ளூர் தரவு அழியலாம். புதிய அனுமதிகள் இல்லை; பழைய கோப்பு மாற்றப்படாது. இந்தத் துல்லியமான புதிய கோப்பு போனில் நிறுவப்படவில்லை; கைபேசிச் சோதனை கூறப்படவில்லை.
