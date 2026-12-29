# SMS Guard 1.1.28

## English

Link Scanner hardening + Shield fixes. Redirect probing now resolves every hop and blocks private/local network destinations (loopback, 10/8, 172.16/12, 192.168/16, link-local, unique-local IPv6) as UNSAFE before connecting — a hostile redirector can no longer bounce the probe into your home network. Safe Browsing lookups now send only scheme/host/path; query strings and fragments (tokens, phone numbers) never leave the phone. A failed online check (HTTP 403/405, timeout, DNS) now keeps its real reason for 15 minutes, so refreshing the Shield shows "Server blocked (HTTP 405) — tap Re-scan" instead of a misleading "No internet right now". Each pending inbox link card gets a one-tap Re-scan button, the queue card shows the total unverified inbox link count, and the Live Test Lab card is collapsed by default. Cleartext traffic is explicitly disabled in the manifest; the INTERNET permission stays because the Link Scanner needs it. The store catalog now correctly lists SMS Guard as not offline-only.

This 1.1.28 candidate has not been installed on a phone yet and has had no device test; it was verified by unit tests and the repository gate only.

Updates signed by the same key install without uninstalling or clearing data. If an older installation uses a different signing key, Android cannot update it in place; uninstalling may erase local data, so back up anything needed before considering migration.

## தமிழ்

இணைப்பு ஸ்கேனர் பாதுகாப்பு + ஷீல்ட் சரிப்படுத்தல்கள். வழிமாற்று சோதனை இனி ஒவ்வொரு தாவலிலும் முகவரியைத் தீர்த்து, தனிப்பட்ட/உள்ளூர் நெட்வொர்க் முகவரிகளை (loopback, 10/8, 172.16/12, 192.168/16, link-local, IPv6 unique-local) இணைப்பதற்கு முன்பே UNSAFE ஆகத் தடுக்கிறது — தீங்கு வழிமாற்றி இனி உங்கள் வீட்டு நெட்வொர்க்கிற்குள் சோதனையைத் திருப்பிவிட முடியாது. Safe Browsing சோதனை இனி scheme/host/path மட்டுமே அனுப்புகிறது; வினவல் மற்றும் துண்டுகள் (டோக்கன்கள், தொலைபேசி எண்கள்) கைபேசியை விட்டு வெளியேறாது. தோல்வியடைந்த இணையச் சோதனை (HTTP 403/405, காலாவதி, DNS) இனி அதன் உண்மையான காரணத்தை 15 நிமிடம் வைத்திருக்கும், எனவே ஷீல்டைப் புதுப்பித்தால் "இணையம் இல்லை" என்ற தவறான வரிக்குப் பதிலாக "சேவையகம் தடுத்தது (HTTP 405) — மீண்டும் சரிபார்க்கவும்" தெரியும். ஒவ்வொரு நிலுவை இணைப்பு அட்டையிலும் ஒரு-தட்டு மீண்டும்-சரிபார் பொத்தான், வரிசை அட்டையில் மொத்த சரிபார்க்கப்படாத இன்பாக்ஸ் இணைப்புகளின் எண்ணிக்கை, மற்றும் நேரடி சோதனை ஆய்வக அட்டை இயல்பாக மூடப்பட்டிருக்கும். Manifest-இல் cleartext போக்குவரத்து வெளிப்படையாக முடக்கப்பட்டுள்ளது; இணைப்பு ஸ்கேனருக்கு இணைய அனுமதி தொடர்ந்து தேவை என்பதால் அது நீக்கப்படவில்லை. ஸ்டோர் பட்டியல் இனி SMS Guard-ஐ சரியாக "ஆஃப்லைன்-மட்டும் அல்ல" எனக் காட்டுகிறது.

இந்த 1.1.28 வெளியீட்டு முயற்சி இன்னும் எந்த கைபேசியிலும் நிறுவப்படவில்லை; சாதனச் சோதனை எதுவும் செய்யப்படவில்லை — யூனிட் சோதனைகள் மற்றும் களஞ்சியச் சரிபார்ப்பு மட்டுமே நடந்துள்ளது.

அதே விசையால் கையொப்பமிடப்பட்ட புதுப்பிப்புகள் நிறுவல் நீக்கமோ தரவு அழிப்போ இன்றி நிறுவப்படும். பழைய நிறுவல் வேறு விசையைப் பயன்படுத்தினால் Android இடத்திலேயே புதுப்பிக்க முடியாது; நிறுவல் நீக்கம் உள்ளூர் தரவை அழிக்கலாம், எனவே மாற்றுவதற்கு முன் தேவையானவற்றைக் காப்புப் பிரதி எடுக்கவும்.
