# Tamilan Store 0.33

- **Much smaller Store.** App screenshots are no longer bundled inside the Store APK; they are fetched from the official website only when you open a card's screenshots, and kept on the phone afterwards. Offline, a not-yet-fetched picture shows an empty tile instead of a fake image.
- **App categories.** Filter pills for Daily, Tamil & Culture (ஜோதிடம் & தமிழ்), Privacy, Audio/Media and Seniors. Apps that work fully without internet carry a "100% Offline · Zero Ads" badge.
- **What's new (புதியது).** Each app's latest change is summarised on its card when an update is waiting, and inside the Update-all confirmation before anything downloads.
- **Store self-update without the rate limit.** The Store now reads the website's small `store-latest.json` first instead of scanning GitHub releases pages, and can download, verify (size, SHA-256, signer) and offer the update itself. The releases page stays one tap away as the manual fallback.
- **Mobile-data guard.** Downloads over 50 MB on a metered connection ask first and show the exact MB size; Wi-Fi and small downloads never prompt.
- **Cheaper catalog checks.** Refreshes send conditional requests (ETag) instead of re-downloading the whole list every time, and a newly released app can join the list from the live feed without waiting for a Store update. Package names, versions and hashes are still checked exactly as before, and a known app can never change its package or roll back.
- Installs over 0.32 without uninstalling or clearing data, with the same signing key. Uninstalling may erase local data. Upgrade from 0.32 checked on an Android 15 emulator; no independently verified physical test of these exact bytes.

## தமிழ்

- **மிகச் சிறிய அங்காடி.** செயலித் திரைப் படங்கள் இனி அங்காடிக் கோப்பினுள் இருக்காது; அட்டையின் படங்களைத் திறக்கும்போது மட்டும் அதிகாரப்பூர்வ இணையதளத்திலிருந்து பெறப்பட்டு கைபேசியில் சேமிக்கப்படும். இணையம் இல்லாதபோது, இன்னும் பெறாத படம் வெற்றுச் சட்டமாகக் காட்டப்படும்; போலிப் படம் காட்டப்படாது.
- **செயலி வகைகள்.** தினசரி, ஜோதிடம் & தமிழ், தனியுரிமை, ஆடியோ / ஊடகம், முதியவர் என்ற வடிப்பான்கள். முழுமையாக இணையமின்றி வேலை செய்யும் செயலிகளில் "100% ஆஃப்லைன் · விளம்பரம் இல்லை" என்ற குறி இருக்கும்.
- **புதியது.** புதுப்பிப்பு காத்திருக்கும் செயலியின் அட்டையிலும், அனைத்தையும் புதுப்பி என்பதன் உறுதிப்படுத்தலிலும் அந்தப் பதிப்பின் மாற்றம் சுருக்கமாகக் காட்டப்படும்.
- **வரம்பின்றி அங்காடிப் புதுப்பிப்பு.** அங்காடி இனி இணையதளத்தின் சிறிய `store-latest.json` கோப்பை முதலில் படிக்கும்; புதுப்பிப்பைத் தானே பதிவிறக்கி (அளவு, SHA-256, கையொப்பம்) சரிபார்த்து வழங்கும். வெளியீட்டுப் பக்கம் கைமுறை வழியாகவே இருக்கும்.
- **மொபைல் டேட்டா எச்சரிக்கை.** அளக்கப்பட்ட இணைப்பில் 50 MB-க்கு மேற்பட்ட பதிவிறக்கங்கள் முதலில் கேட்டு, சரியான MB அளவைக் காட்டும்; Wi-Fi-யிலும் சிறிய பதிவிறக்கங்களிலும் கேள்வி இருக்காது.
- **குறைந்த செலவில் பட்டியல் சரிபார்ப்பு.** புதுப்பிப்பில் முழுப் பட்டியலையும் மீண்டும் இறக்காமல், மாற்றம் உள்ளதா என்று மட்டும் கேட்கும் (ETag). புதிய செயலி அங்காடிப் புதுப்பிப்பிற்குக் காத்திராமல் நேரடிப் பட்டியலில் சேரலாம். செயலி அடையாளம், பதிப்பு, கைப்பேசி பெயர் மற்றும் கைரேகை (hash) சரிபார்ப்பு முன்போலவே கண்டிப்பாக இருக்கும்; அறிந்த செயலி தன் அடையாளத்தை மாற்றவோ பின்செல்லவோ முடியாது.
- 0.32-இன் மேல் நீக்காமலும் தரவை அழிக்காமலும், அதே கையொப்பத் திறவியுடன் நிறுவலாம். நீக்கினால் உள்ளூர் தரவு அழியலாம். 0.32-இலிருந்து மேம்படுத்துதல் Android 15 மாதிரிச் சாதனத்தில் சரிபார்க்கப்பட்டது; இந்தக் கோப்பு நேரடி கைப்பேசியில் தனியாகச் சோதிக்கப்படவில்லை.
