# Privacy policy — RP Ideas Android apps

**Last updated: 12 December 2026** · **Developer: Ramesh prathap .R — universalrp2003@gmail.com**

This policy covers RP Ideas Android apps distributed through the official website and their online features. App versions and feature availability vary; older app versions and unreleased builds may behave differently.

## The short version

The developer does not operate an app backend, account system, advertising network, analytics or crash-reporting service. The developer does not receive or see data on your phone. Each app stores its own settings and local content on the device. When you choose an online feature, your phone connects directly to the relevant provider; that provider receives the request and ordinary connection data such as your IP address under its own privacy policy.

**RP Vocal Remover Studio processes selected audio on-device. It has no selected-audio upload path and does not use an external audio-processing service.** Its model may be downloaded from GitHub and verified before use. Non-Store app update checks do not transmit audio or other app content.

## Daily website update notices

Non-Store apps use a minimal Internet connection to check public release metadata at most once per rolling 24 hours when the app is opened or resumed. A notice appears only when a newer stable version is found. Checks require the app to be used, connectivity, and available valid release metadata; they are not guaranteed to run or succeed. The check reads public metadata from the official website and, when needed, GitHub release metadata. It does not send SMS, transaction or ledger entries, selected audio, messages, locations, backups, passwords, or other app content. The website/GitHub provider may receive ordinary request metadata such as the device IP address and user-agent under its own privacy policy. Tapping Update opens the relevant official website section in the browser. The user downloads there and proceeds through Android's normal user-confirmed installation flow; non-Store apps do not download or install update APKs themselves. Tamilan Store's own update and installation behavior is separate and unchanged.

## App-by-app data use

### Live Guard (CleanSweep)

- **Local use:** The app reads device, battery, storage, network and permission information to display its phone-care and review features. Settings, favourites, summaries and any enabled histories are stored in app-private storage. AI provider keys and the optional VirusTotal key are encrypted with Android Keystore before being saved; provider keys can be explicitly forgotten in AI settings, and the VirusTotal key can be removed in the malware-check settings. The optional security, charging and mobile-data histories are user-controlled and remain local. All five apps set Android `allowBackup=false`. The four legacy modules also declare explicit rules excluding app-private files, databases and preferences from cloud backup and device transfer where Android honors those rules; OEM transfer behavior may differ, so review the device's system backup settings as well. Clearing in-app history, clearing app data or uninstalling removes the app-private records; Android controls the lifecycle of the Keystore key. Files exported or changed outside the app remain subject to the chosen destination and Android's storage rules.
- **File cleanup:** All-files access is used to find and review files. The app does not delete files without the user's selection and confirmation.
- **Optional AI and assistant:** When you request an AI analysis, chat answer, or an enabled daily brief, the selected provider receives the question and the phone-care details included in that request. Depending on your sharing choices, this can include device readings and findings, app names or package/service identifiers, available scan results, and network observations. The app provides a “see exactly what was sent” view for the analysis request. Do not include secrets in prompts. Requests go from the phone to the provider you chose; the developer does not proxy them. Provider retention and use are governed by that provider's policy.
- **Free (no key needed) AI is a third-party service too:** If you choose the free option instead of entering your own key, the same request (your question plus the included device details) is sent directly from your phone to whichever public keyless endpoint answers first: Kilo (`api.kilo.ai`), Pollinations (`text.pollinations.ai`) and OVHcloud AI Endpoints (`oai.endpoints.kepler.ai.cloud.ovh.net`), in that order. These are shared community/evaluation services, not the developer's, and they may log, rate-limit or retain requests under their own policies; the app shows which one answered and stops retrying once one does. Nothing is sent to them unless you actually start a request while the free option is selected. If you need a specific provider's terms to apply, enter that provider's own key instead. You can leave the free option unselected; the app's on-device features keep working without any AI request.
- **Other online tools:** User-started malware-hash lookups send APK SHA-256 hashes, not APK files, to MalwareBazaar and optionally VirusTotal when configured. Public-IP, ping and network-quality features contact the selected public endpoints; a speed test sends test traffic only. News refreshes may request public RSS/Atom feeds, including Google News. When the optional **Rain & cyclone alert** feature is turned on, the app sends either the device's cached/quick location (when device location is enabled and permitted) or the user's saved fallback coordinates to Open-Meteo and GDACS public cyclone feeds (and optionally to Tomorrow.io when the user supplies a personal Android-Keystore-encrypted API key), and queries Android's Geocoder, Open-Meteo Geocoding, or the public India PIN directory (`api.postalpincode.in`) when searching a place or PIN code. No location or weather request goes to the developer. These hosts receive their normal request and connection metadata. If you use online text-to-speech, the selected TTS provider may receive the text being spoken. Voice input uses Android's speech-recognition flow; Android's recognizer may process audio under its own provider settings and privacy policy. Live Guard does not save recordings or upload microphone audio to the developer.
- **Permissions:** Depending on the feature and Android version, Live Guard may request all-files access, notifications, location (Android requires it to expose certain Wi-Fi/cell information), phone-state access, usage access, or display-over-other-apps access. Permissions are used for the feature described in the app and can be reviewed or revoked in Android Settings. Live Guard does not use an Accessibility service or notification-listener service and does not request SMS, contacts, call-log or device-admin access.

### Ramesh Radio

- Station audio streams directly from the station selected by the user. HTTPS is preferred when a station offers it; legacy HTTP streams remain available for compatibility. HTTP audio is not encrypted in transit, so other parties on the network may be able to observe or alter the stream. The station and hosting provider receive the connection and normal network metadata.
- The bundled station list is available offline. A public Radio-Browser directory search is made only when the user starts a search; the directory receives the search terms and normal connection metadata.
- Local songs are selected and played on-device. The app does not upload local audio. Audio/media permissions or Android's file picker are used to choose local files.
- **Strictly optional Mobile Tower permission (`ACCESS_COARSE_LOCATION`):** Because Android classifies Mobile Signal Tower town lookup inside the system `Location` permission group, `Ramesh Radio` never requests Location permission automatically on launch, when opening Rain Settings, or when checking forecasts. Saving a 6-digit PIN code or town/village works with Location permission completely turned off (`Don't allow`). `ACCESS_COARSE_LOCATION` is requested only if the user explicitly taps **`Enable Mobile Tower (Optional)`** inside **Rain & Cyclone Voice Alert**, never uses GPS (`0%` GPS drain), never tracks or stores movement history, and can be revoked at any time in Android App Permissions.

### PulseEQ

- Local audio playback and equalization are processed on-device. Selected audio is not uploaded by the app.
- A once-daily foreground release check reads public metadata from the official website (with GitHub release metadata as a fallback). It sends no audio; the provider may receive ordinary request metadata such as the device IP address. A newer version opens the official website in the browser; PulseEQ does not download or install APKs.
- Whether effects apply outside PulseEQ depends on Android audio sessions and the device/ROM. System-wide processing is not guaranteed.

### Daily Vault

- **Local data:** Manual spending records, notes, the encrypted vault and exported backup contents remain on the device or at the user-selected backup destination. The app does not upload ledger, note, password or backup data.
- **Update metadata:** INTERNET is used only for the once-daily foreground public release-metadata check described above. No SMS permission is requested. The official website/GitHub may receive ordinary request metadata such as the device IP address. Update actions open the official website in the browser; the app does not download or install APKs.

### Daily Vault / தினக்கணக்கு (0.5)

- Manual spending and notes stay in app-private, atomically written encrypted storage. No SMS, contacts, microphone, location, advertising SDK or app-opening biometric permission. An Android-Keystore-wrapped local credential enables automatic opening without a login password. Device-key/app-data loss can make local records unreadable; a separate exported backup is needed for recovery.
- There is no app-opening authentication gate in0.5, by owner choice. Screenshots, recordings and recent-app previews are permitted. Anyone using the unlocked phone can view/capture records. Use the phone's screen lock. An old password-only file may require its previous password once to recover existing records, without silently erasing them.
- Export explicitly asks for a backup password and confirmation. The portable TDV-v1 backup uses AES-GCM and PBKDF2-HMAC-SHA256 independently of the device-local credential. Restore requires that file's password and explicit acknowledgement that current records will be replaced, not merged. The whole archive is authenticated/validated before replacement. No forgotten-password recovery; keep the file and password separately and test restore. Export provider failures may leave incomplete files. Automatic Android backup is disabled; clearing app data/uninstalling may erase records.
- INTERNET is only for the existing daily foreground public release-metadata check. Records, notes, passwords and backup contents are never included. The official site/GitHub may receive normal connection metadata such as IP. Update actions open the external browser; Daily Vault does not download/install APKs. User-selected backup files go to the Android document provider chosen by the user; a cloud document provider handles that encrypted file under its own policy.

### Expense Tracker

- **Local financial data:** Bank and UPI SMS are read and parsed on-device; transaction, balance and ledger contents are not sent to the developer or included in update checks. SMS access is used for the expense-tracking feature.
- **Update metadata:** INTERNET is used only for the once-daily foreground public release-metadata check described above. The official website/GitHub may receive ordinary request metadata such as the device IP address. Update actions open the official website in the browser; the app does not download or install APKs.

### Oor Arivippu (Place Announcer)

- **Location and tracking:** When the user starts a trip, the app reads location from Android's location services. Foreground location is required; background location is a separate optional Android permission for screen-off tracking. The app processes current readings on-device for place announcements and distance checks against the selected destination. It does not send location to a developer-operated backend or receive it at the developer.
- **Geocoder lookups:** The app passes coordinates to Android's Geocoder to resolve place names and passes a user-entered place name to the Geocoder when setting a destination. Depending on the Android/OEM Geocoder implementation, a system or provider service may perform the lookup online and receive relevant coordinates or search text under that provider's privacy policy. This behavior is outside the app developer's control and can vary by device. If validated internet is unavailable, Oor Arivippu pauses new place/district/highway and destination announcements; GPS tracking can continue.
- **Voice output:** Spoken place and destination alerts use the Android Text-to-Speech engine selected on the phone. The user can choose from up to four Tamil or English voices exposed by that engine, including voices Android marks as network-dependent. If a network voice is selected, its TTS provider may receive the text being spoken; handling is controlled by that provider. The app does not operate a speech server.
- **Offline reminders:** The user may choose Off, 5, 10, 15 or 30 minutes (15-minute default) for reminders while tracking without internet. The reminder says that internet is unavailable and that place/destination speech is paused. It uses a locally available on-device TTS voice or a short local beep; the app does not use an online voice service for the reminder.
- **Local data and permissions:** Preferences, the selected destination name/coordinates and a bounded announcement history are stored in app-private storage. The app requests foreground location, notifications as required by Android, internet/network state, and optionally background location. Release notices open the official website in the browser; the app does not download or install update APKs. Oor Arivippu does not request microphone, contacts, phone or call-log permissions.
- **Rain & cyclone alerts (Live Guard, Ramesh Radio, and Oor Arivippu):** When enabled, the app sends only the selected coordinates (live location in Live Guard / Oor Arivippu, connected mobile cell-tower approximate location `ACCESS_COARSE_LOCATION` when permitted in Ramesh Radio, or a user-saved PIN/village fallback when Location is off) directly over HTTPS to Tomorrow.io's keyless `/v4/timelines` 1-minute radar endpoint by default (or authenticated with an optional personal API key encrypted locally using Android Keystore), with automatic fallback to MET Norway (`api.met.no`), Open-Meteo, and GDACS public cyclone feeds if rate-limited. Optional 6-digit Indian PIN lookups query the public India Post postal directory and Open-Meteo geocoding. Ramesh Radio checks forecasts strictly while its window is open or radio audio is actively playing, Oor Arivippu strictly while its announcer is active or window is open, and Live Guard supports optional 24×7 background alerts. No location or weather history is sent to the developer.

### RP Vocal Remover Studio

- Selected songs are processed on-device. The original is left unchanged; the first pass creates an instrumental WAV. A second vocal-reduction pass is optional and user-started. A separate 320 kb/s CBR MP3 export is optional; MP3 is lossy and the WAV is retained.
- The model is downloaded from the upstream GitHub release and checked against its pinned checksum. GitHub receives normal download request metadata. The model download is not an audio upload.
- The app does not send the selected audio to the developer, GitHub, an AI provider or an audio-processing service. Output files are written to the location selected by the user and remain subject to Android storage and backup settings.

### SMS Guard (குறுஞ்செய்தி காவலன்)

- **Local records and permission choices:** SMS Guard reads stored/incoming SMS for inbox, link checks and bill reminders through Android's SMS provider. App-private link verdicts and reminder settings stay on-device (Android declares `allowBackup=false`; OEM transfer behavior can differ); ordinary preferences/records are app-private, not additionally encrypted by this module. The optional Safe Browsing API key uses separate AES-GCM storage backed by Android Keystore. Initial companion setup explains SMS read/receive and notifications only. Contacts for saved names and Phone for SIM labels are separate optional actions; SMS sending permission is requested on Send, with no automatic send after granting. MMS is not implemented. Beginning in 1.1.16, default-SMS setup is offered only after an explicit SMS-only acknowledgement that MMS can be missed and may not be recoverable; users needing MMS should retain a full default messaging application. An incoming MMS WAP notice only increments a local content-free warning count; the app does not parse/store its PDU, sender or message body, download it or claim recovery. This warning may also be shown as a notification if permitted.
- **Online link checks (Internet toggle):** Local rules run on-device. With Internet Access ON, URLs extracted from non-OTP messages can be sent in header-only redirect probes; the destination/redirect services receive the URL (including any embedded identifiers) and normal IP/request metadata. Hostnames are resolved using Android's configured DNS/Private DNS and checked through Cloudflare's security DNS-over-HTTPS hostname (`security.cloudflare-dns.com`). If system resolution fails, domain existence checks can also query `cloudflare-dns.com` and `dns.google`. These services receive the relevant domain/request metadata; the app does not send the entire SMS body to them. If the user configures an optional Google Safe Browsing key, final URLs, the API key and request metadata are sent to `safebrowsing.googleapis.com` for that check. System DNS is not bypassed with raw-IP requests. Failed/offline checks remain Pending; failures invalidate cached safe results. Internet OFF blocks subsequent link-verification requests; it cannot recall an already issued request. Link checks are not a safety guarantee.
- **Local speech (1.1.19 onward):** SMS Guard no longer offers Microsoft cloud speech or network-backed system voices. It uses Android voices reported as offline or installed Sherpa models. The app cannot independently verify third-party engine behavior. If no compatible voice is available, messages remain readable. This change does not retract data sent by older versions.
- **Offline voice packs (1.1.21 onward):** Starting in 1.1.24, fresh installs with Internet enabled may automatically request Valluvar and Amy once in the background, using mobile data or Wi-Fi. Other downloads are user-initiated. Finding and downloading models uses GitHub (`github.com`), Hugging Face (`huggingface.co`) and their delivery services. They receive the selected model path, IP address and request metadata, not SMS text for synthesis. Downloaded voices run locally.
- **Speech screening and limits:** The app screens for OTPs, PINs and passwords and masks long numbers. Labelled amounts may remain audible. These heuristics are not a universal secret detector. People nearby may hear private information.
- **Version history:** The finance ledger and its separate lock were removed in 1.1.19. The app still identifies bills for local reminders. Removing the feature is not a guarantee of erasure of older app data.
- **Installation warning and audit:** Earlier owner attempts showed Play Protect's sensitive-data block; a later 1.1.15 scan said “This app looks safe” and the app was shown running. This is device-specific evidence, not universal Google clearance or an independently measured installed hash. SMS read/receive declarations remain necessary; other devices or future scans may differ. The static unresolved-status banner is removed in 1.1.16, not replaced with a fabricated live status. Keep protection enabled and respect warnings; do not uninstall/reset to force installation. [Warning, limitations and source-audit access](docs/sms-guard-play-protect.md). Public source enables inspection, not a safety certification.

## Encrypted transport

Every app talks to its providers over HTTPS. Two exceptions exist and both are described above where
they apply:

- **Ramesh Radio** streams legacy `http://` station audio, because a large share of Tamil FM streams
  are still plaintext. Only the audio and ordinary connection metadata are affected.
- **Live Guard's custom AI provider** accepts a user-entered base URL. Built-in providers are all
  HTTPS; if you point the custom provider at a plaintext address, your prompts and the provider's
  replies travel unencrypted, and Android 9 and later will usually refuse the connection outright.

No app sends credentials, saved content or location over plaintext. The exact per-app posture, and
the two follow-ups that would tighten it, are recorded in
[`docs/investigations/2026-12-cleartext-posture.md`](docs/investigations/2026-12-cleartext-posture.md).

## Release checks and APK installation

Non-Store apps check public stable-release metadata at most once per rolling 24 hours when opened or resumed. Checks depend on app use, connectivity and available release metadata and are not guaranteed to succeed. The checks do not include app content; the website/GitHub provider may receive ordinary request metadata such as the device IP address. When a newer stable release is found, the notice opens the relevant official website section in the browser. The user downloads the APK there and follows Android's normal user-confirmed installation flow. The app itself does not download or install update APKs. Tamilan Store's own update/install behavior is separate and unchanged. These apps do not bypass Play Protect or Android's signature checks.

## Data retention and deletion

- Settings, credentials and locally generated records stay within each app's storage unless you explicitly export or share them. Credential storage is local to the app; users should still protect their device and avoid sharing screenshots or exports that contain secrets.
- Optional Live Guard histories remain until cleared, app data is removed, or the app is uninstalled. Turning a history off stops new collection but does not necessarily erase existing records; use the relevant Clear control to delete them.
- Radio favourites, Oor Arivippu settings, its selected destination and its announcement history remain local. Oor history can be cleared in the app; clearing app data or uninstalling also removes its private preferences. Radio audio files and vocal-removal outputs are in locations chosen through Android and are not removed by uninstalling the app unless Android or the user removes them.
- Online providers may retain requests under their own terms and retention policies. To ask a provider about its records, contact that provider; the app developer has no copy to delete.

## Children

These general-purpose utilities are not designed specifically for children. The apps do not knowingly collect personal data for the developer.

## Changes and contact

Changes to this policy will be published in this file with its date updated. Questions can be sent to **Ramesh prathap .R** at **universalrp2003@gmail.com**.

Official website: <https://universalrp2003.github.io/RP-Android-Apps/>
Source code and issue tracker: <https://github.com/universalrp2003/RP-Android-Apps> (legacy mirror: <https://github.com/universalrp2003/InternetRadio>)

## Offline dictation · குரல் தட்டச்சு

RP Speech Recognition Engine requests microphone access. Tamilan Keyboard itself does not request microphone or Internet permission. Tapping its microphone asks the matching signed engine to recognise a short recording locally. Stop inserts the result into the active editor; Cancel discards it. The receiving app controls what happens to text once inserted. The keyboard disables dictation in private mode and restricted fields. The Get app link opens the website only when tapped.

The engine has no Internet permission. Standalone Lab retains the latest clip in memory for replay until cleared or the activity pauses. Teach saves spelling rules locally until removed. The inline cache reuses model weights, not a recording history. Copying a transcript places it on the system clipboard.

ஒலிவாங்கி அனுமதி குரல் செயலிக்கு மட்டுமே தேவை. குரல் இந்தச் சாதனத்திலேயே உரையாக மாற்றப்படும். விசைப்பலகை மூலம் உள்ளிட்ட உரையைப் பயன்படுத்துவது அந்தந்தச் செயலியின் பொறுப்பு. தனியுரிமை முறையில் குரல் தட்டச்சு முடக்கப்படும்.
