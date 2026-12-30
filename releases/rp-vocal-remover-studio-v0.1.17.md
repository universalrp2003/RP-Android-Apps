# RP Vocal Remover Studio 0.1.17 — stems, multi-format audio, player controls, and reliability fixes

**Version:** 0.1.17 · **versionCode:** 18 · **Package:** `com.universalrp.vocalremover`.

This update keeps on-device UVR MDX-Net separation in `com.universalrp.vocalremover` and adds multi-stem modes, multi-format audio and MP4 video input, in-app seek/speed/pitch player controls, and Android 15/16 foreground service timeout and WakeLock hardening.

- **Single-inference stem modes:** Music only, Vocals only, Both stems (`_instrumental` and `_vocals`), and Karaoke guide (`_karaoke_guide`, 100% music + 15% vocals) without running a second model pass.
- **Broad audio and MP4 video input:** Decodes MP3, M4A/AAC, WAV, FLAC, OGG/Opus, and MP4/MKV audio tracks via Android's `MediaExtractor` and `MediaCodec`.
- **In-app player controls:** Added a seek bar (`mm:ss / mm:ss`) plus speed (`0.75x`–`1.25x`) and pitch (`-4` to `+4` semitones) controls.
- **Android 15/16 reliability & About updates:** Fixed `MEDIA_PROCESSING` `onTimeout(startId, fgsType)` cleanup and per-chunk WakeLock renewal, wired `BuildConfig.VERSION_NAME` in `ModelRepository` and the bilingual About dialog (`RpIdeasAboutSection`), and verified `"offlineOnly": false` in the catalog.

**Install & verification note:** Stop if Play Protect warns; do not bypass an Android security warning. Uninstalling an older installation may erase local app data. This candidate was checked by JVM unit tests and the release Gradle build; this exact APK was not installed on a phone.

## தமிழ்

**பதிப்பு:** 0.1.17 · **versionCode:** 18 · **செயலி அடையாளம்:** `com.universalrp.vocalremover`.

இந்தப் பதிப்பு சாதனத்திலேயே இயங்கும் UVR MDX-Net பிரிப்பைத் தொடர்ந்து, பல வெளியீட்டு வகைகள், பல ஒலி மற்றும் MP4 காணொலி வடிவங்கள், செயலியுள்ளே தேடல்/வேகம்/சுருதி கட்டுப்பாடுகள் மற்றும் Android 15/16 முன்னணி சேவை நேர வரம்பு பாதுகாப்பைச் சேர்க்கிறது.

- **ஒரே செயலாக்கத்தில் வெளியீட்டு வகைகள்:** இசை மட்டும், குரல் மட்டும், இசை + குரல் இரண்டும் (`_instrumental` மற்றும் `_vocals`), மற்றும் கரோக்கி வழிகாட்டி (`_karaoke_guide`, 100% இசை + 15% குரல்).
- **பல ஒலி மற்றும் MP4 உள்ளீடு:** MP3, M4A/AAC, WAV, FLAC, OGG/Opus மற்றும் MP4/MKV கோப்புகளின் ஒலியை Android குறியாக்க நீக்கி வழியாகப் பிரிக்கலாம்.
- **செயலியுள் ஒலிப்புக் கட்டுப்பாடுகள்:** நேரத் தேடல் பட்டை (`mm:ss / mm:ss`), வேகம் (`0.75x`–`1.25x`) மற்றும் சுருதி (`-4` முதல் `+4` வரை) சேர்க்கப்பட்டுள்ளன.
- **பாதுகாப்பு மற்றும் விவரம் மேம்பாடுகள்:** Android 15/16 `onTimeout` நிறுத்தம் மற்றும் பகுதி வாரியான WakeLock புதுப்பிப்பு, `BuildConfig.VERSION_NAME` இணைப்பு மற்றும் தமிழ் `RpIdeasAboutSection` அறிமுகம்.

**நிறுவல் மற்றும் சரிபார்ப்பு குறிப்பு:** Play Protect எச்சரித்தால் நிறுத்துங்கள்; Android பாதுகாப்பு எச்சரிக்கையைத் தவிர்க்க வேண்டாம். பழைய பதிப்பை நீக்கினால் உள்ளூர் தரவு அழியலாம். இந்தப் பதிப்பு JVM அலகுச் சோதனைகள் மற்றும் Gradle வெளியீட்டு கட்டமைப்பு மூலம் சரிபார்க்கப்பட்டது; இந்தக் குறிப்பிட்ட APK கைபேசியில் நிறுவிச் சோதிக்கப்படவில்லை.
