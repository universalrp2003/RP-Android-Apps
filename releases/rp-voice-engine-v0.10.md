# RP Voice Engine 0.10

## English

The resampler now guards empty input and zero sample rates instead of crashing, and output samples are clamped safely. Cached voice models are released under genuine low-memory pressure, and a deleted voice pack is detected and reloaded instead of being reused blindly. Mixed text now keeps the English clock phrase in English while still converting rupees and numbers to spoken Tamil. Loading a voice now updates the engine's current language immediately. Voice packs are still downloaded only on your explicit request with SHA-256 verification, and synthesis itself is 100% offline once a voice is installed. ARM64 only, zero tracking.

This 0.10 candidate has had no physical-device test and has not been installed on a phone yet; it was verified by unit tests and the repository gate only. Updates signed by the same key install without uninstalling or clearing data. If an older installation uses a different signing key, Android cannot update it in place; uninstalling may erase local data, so back up anything needed before considering migration.

## தமிழ்

மாதிரி-மாற்றி (resampler) இனி வெற்று உள்ளீடு மற்றும் பூஜ்ஜிய மாதிரி வீதத்திற்கு எதிராகப் பாதுகாக்கிறது, வெளியீட்டு மாதிரிகள் பாதுகாப்பாக வரம்பிடப்படுகின்றன. கேஷ் செய்யப்பட்ட குரல் மாதிரிகள் உண்மையான குறைந்த நினைவக அழுத்தத்தில் விடுவிக்கப்படும், நீக்கப்பட்ட குரல் பேக் கண்டறிந்து மீண்டும் ஏற்றப்படும். கலப்பு உரையில் இனி ஆங்கிலக் கடிகாரச் சொற்றொடர் ஆங்கிலத்திலேயே இருக்கும், ரூபாயும் எண்களும் தமிழில் மாற்றப்படும். குரலை ஏற்றுவது இனி இயந்திரத்தின் தற்போதைய மொழியையும் உடனடியாகப் புதுப்பிக்கும். குரல் பேக்குகள் இன்னும் உங்கள் வெளிப்படையான கோரிக்கையின் பேரில் SHA-256 சரிபார்ப்புடன் மட்டுமே பதிவிறக்கப்படும், குரல் நிறுவப்பட்டதும் தொகுப்பு 100% ஆஃப்லைன். ARM64 மட்டும், கண்காணிப்பு இல்லை.

இந்த 0.10 வெளியீட்டு முயற்சி கைபேசியில் சோதிக்கப்படவில்லை; சாதனச் சோதனை எதுவும் செய்யப்படவில்லை — யூனிட் சோதனைகள் மற்றும் களஞ்சியச் சரிபார்ப்பு மட்டுமே நடந்துள்ளது.

அதே விசையால் கையொப்பமிடப்பட்ட புதுப்பிப்புகள் நிறுவல் நீக்கமோ தரவு அழிப்போ இன்றி நிறுவப்படும். பழைய நிறுவல் வேறு விசையைப் பயன்படுத்தினால் Android இடத்திலேயே புதுப்பிக்க முடியாது; நிறுவல் நீக்கம் உள்ளூர் தரவை அழிக்கலாம், எனவே மாற்றுவதற்கு முன் தேவையானவற்றைக் காப்புப் பிரதி எடுக்கவும்.
