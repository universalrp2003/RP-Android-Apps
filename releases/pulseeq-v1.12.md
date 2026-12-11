# PulseEQ 1.12

## Tamil text fit and translation fixes

- The whole-curve chips in the LED spectrum card keep their Tamil labels on one line: the Tamil label for `Quieter −2 dB` was shortened to `குறை −2 dB`, and the chip renders with a single-line no-wrap contract, so a long translation can no longer split into an uneven second row.
- The Menu status card is fully translated: `System effect: not active` / `System effect: ACTIVE`, the not-started-yet line and the unknown band-information line now appear in Tamil instead of raw English inside the Tamil UI. The status default now matches its catalog key exactly — it was missing the trailing period, which is why the catalog lookup missed it.
- No behaviour change: DSP, presets, bass boost, spectrum, cooperating-player sessions and the once-a-day release check are unchanged. The package identity and signing key are the same as 1.11, so this installs as a normal in-place update over 1.11; an install older than 1.11 needs a fresh install after uninstalling the old copy, and uninstalling may erase local data.
- Candidate verification: [Build APK run 48683523007](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48683523007) passed the unit, lint, browser-update policy, APK identity (1.12 / code 13) and digest-recording checks on this source.
- This build was not installed on a phone before publication; verification is CI unit, lint, localization and release-asset checks only. The earlier 1.10 Play Protect block remains unresolved — do not bypass any warning or disable protection.

## தமிழ்

- LED அலைவரிசை அட்டையில் உள்ள முழு வளைவு ஊக்கிகளின் தமிழ் வாசகம் ஒரே வரியில் இருக்கும்: `Quieter −2 dB`-க்கான தமிழ் வாசகம் `குறை −2 dB` எனக் குறைக்கப்பட்டுள்ளது; ஊக்கி ஒரே வரியில், சொற்பிழை இல்லாத முறையில் காட்டப்படுவதால் நீண்ட மொழிபெயர்ப்பு இரண்டாம் வரியாகப் பிரியாது.
- மெனு நிலை அட்டை முழுவதும் மொழிபெயர்க்கப்பட்டுள்ளது: `System effect: not active` / `System effect: ACTIVE`, இன்னும் தொடங்கவில்லை வரி மற்றும் தெரியாத பட்டைத் தகவல் வரி — தமிழ் இடைமுகத்தில் ஆங்கிலம் காட்டப்படாமல் தமிழில் வரும். நிலை முன்னிருப்பு தன் பதிவேட்டு விசையுடன் சரியாகப் பொருந்துகிறது — இறுதிப் புள்ளி இல்லாததால் பதிவேட்டுத் தேடல் தோல்வியுற்றது.
- நடத்தை மாற்றம் இல்லை: DSP, முன்அமைப்புகள், பாஸ் பூஸ்ட், அலைவரிசை, ஒத்துழைக்கும் இயக்கி அமர்வுகள் மற்றும் ஒரு நாளைக்கு ஒரு முறை சோதிக்கும் புதுப்பிப்புச் சோதனை மாறவில்லை. தொகுப்பு அடையாளமும் கையொப்பமும் 1.11-ஐப் போலவே இருப்பதால், 1.11-மீது சாதாரண இடம்பெயர் புதுப்பிப்பாகவே நிறுவும்; 1.11-க்கு முந்தைய நிறுவலைப் பழைய செயலியை நீக்கிய பிறகு புதிதாக நிறுவ வேண்டும், நீக்கினால் உள்ளூர் தரவு அழியலாம்.
- இந்தக் கட்டம் வெளியிடும் முன் தொலைபேசியில் நிறுவப்படவில்லை; சோதனை என்பது CI அலகு, வரிசைப்படுத்துதல், மொழிபெயர்ப்பு மற்றும் வெளியீட்டுச் சொத்துச் சோதனைகள் மட்டும். முந்தைய 1.10 Play Protect தடை தீர்க்கப்படவில்லை — எந்த எச்சரிக்கையையும் மீறவோ பாதுகாப்பை முடக்கவோ வேண்டாம்.
