# SMS Guard (குறுஞ்செய்தி காவலன்)

**Package:** `com.universalrp.smsguard` · Android 8.0+ · [Version 1.1.25 / code 31](../releases/sms-guard-v1.1.25.md), published 12 December 2026. [Public releases](https://github.com/universalrp2003/RP-Android-Apps/releases?q=sms-guard&expanded=true).

**Candidate 1.1.26 / code 32 (not published, not phone-tested):** fixes a received message not being read aloud, or being read aloud minutes late. See [the candidate notes](../releases/sms-guard-v1.1.26.md). It adds two no-prompt permissions, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, for a short "Reading message aloud" notice that exists only while the voice is speaking.

## Read before installing or sharing

**Earlier sensitive-data blocks were followed by an owner 1.1.15 scan saying “This app looks safe” and a running-app screenshot. This is one phone, not universal Google clearance.** The owner reports blocked older APKs and explicitly authorized publishing bug fixes for family/friends with this disclosure. The app still declares SMS read/receive permissions. Installation may remain blocked; keep Play Protect enabled and respect warnings. No Google clearance, malware-free guarantee or exact new-build phone test is claimed. Update same-key installations normally; do not uninstall/reset to force installation and risk local data loss.

[Full warning, privacy choices and audit access](../docs/sms-guard-play-protect.md) · [Privacy policy](../PRIVACY.md) · [1.1.18 notes](../releases/sms-guard-v1.1.18.md) · [1.1.17 notes](../releases/sms-guard-v1.1.17.md). Public source enables review, not a safety certification.

## Features and limitations

- Tamil/English SMS inbox companion, on-device bill reminders, optional voice announcements, sleep schedule and manual/global Stop. Automatic outgoing-message echoes are suppressed; manual sent-message replay is explicitly user-started and privacy-screened.
- **Delivery reports (1.1.18).** Each sent SMS shows the radio's own answer — Sending… / Sent ✓ / Delivered ✓✓, or Not sent ✗ / Not delivered ✗ with the carrier's reason — read from the message store, never assumed. A carrier that sends no delivery report leaves the message at "Sent". Only the default-SMS role can write these states; messages sent by earlier versions are shown as plain "Sent".
- **Message archive (1.1.18).** Per-message Archive/Unarchive backed by a list of message ids inside the app; the message is never moved or deleted, archived messages are listed under the 📦 Archived chip, and a conversation disappears from the main list only while all of its messages are archived.
- **Incoming MMS is incomplete**. New default-SMS setup requires explicit SMS-only acknowledgement before Android's chooser. MMS may be missed and not recoverable; keep a complete messaging app as default if you need MMS. Incoming notices only create a content-free local warning, not MMS download/recovery. This is not a full-featured replacement for all messaging.
- Local suspicious-link rules plus Internet-controlled HEAD-only redirect checks, system DNS and Cloudflare security DNS-over-HTTPS, with domain-existence checks via cloudflare-dns.com and dns.google; optional Google Safe Browsing with the user's API key. URLs/hostnames/request metadata leave the phone for online checks. No threat detected is not a guarantee; failed/offline checks stay pending. Durable bounded background work resumes deferred checks; failed rescans invalidate old green results.
- **Speech is local.** SMS Guard uses installed offline Android voices or Sherpa voice packs. On fresh installs with Internet enabled the app can automatically download Valluvar and Amy once. These and manual downloads contact GitHub and Hugging Face and their delivery services, which see the requested model and IP address, not the message text. No compatible local voice means no speech. Android voice availability and engine behavior vary.
- Full-body and common final speech screening suppress detected OTP/PIN/password-bearing text and mask account/masked/other long numbers while preserving bounded labelled amounts. These are **heuristics, not perfect secret detection**; do not share messages you cannot share. Nearby people can hear speech. Optional sender-only private-message announcements contain no message body/code.
- The finance ledger was removed in 1.1.19. Bill reminders use local heuristics, not bank verification. Questionable bills stay reviewable but are excluded from reminders.
- Companion setup explains read/receive/notifications. Contacts and Phone/SIM labels are separate optional permission actions. Send permission is requested only on actual Send; a grant keeps the draft and requires another Send tap. Existing messages, accounts and records are preserved on same-key updates.

## Voice integrity in the working source

New downloads are verified before extraction or model preparation. English voices and the shared eSpeak ZIP use fixed sizes and SHA-256 values from the upstream sherpa-onnx `tts-models` release. Tamil models and their configuration files use fixed SHA-256 values, sizes and an immutable upstream revision. [Verification run 48937562285](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48937562285) measured the bytes and compared them with publisher metadata. These checks do not retroactively verify previously installed packs or modify the published APK.

## Build and audit

```sh
./gradlew :smsguard:testReleaseUnitTest :smsguard:lintRelease :smsguard:assembleRelease
```

Deterministic regressions, native compilation/lint, signature/hash checks, optional external voice probes, phone feature tests and Google installation verdicts are separate evidence. See `SpeechPrivacyTest`, the queue/link/bill regressions, and the immutable release receipt. No Google/VirusTotal upload or appeal was performed for this work.

## தமிழ்

Google Play Protect நிறுவல் எச்சரிக்கை இன்னும் தீர்க்கப்படவில்லை. பாதுகாப்பை அணைக்கவோ எச்சரிக்கையை மீறவோ வேண்டாம். உரை போனிலேயே வாசிக்கப்படும். இணையம் இயக்கப்பட்டிருந்தால் முதல் நிறுவலில் வள்ளுவர், ஏமி குரல்கள் ஒருமுறை தானாகப் பதிவிறங்கலாம். குரல் பதிவிறக்கத்திற்கு GitHub, Hugging Face சேவைகள் பயன்படுத்தப்படும்; செய்தி உரை அனுப்பப்படாது. ரகசியம் கண்டறிதல் முழுமையானதல்ல. MMS பெறுதல் முழுமையாக இல்லை; முழுமையான செய்திச் செயலியை இயல்புநிலையாக வைத்திருங்கள். அதே கையொப்பப் பதிப்பை புதுப்பிக்கவும்; நிறுவுவதற்காக நீக்கி உள்ளூர் தரவை இழக்க வேண்டாம். மேலுள்ள இணைப்புகளில் மூலநிரலையும் வரம்புகளையும் ஆய்வு செய்யலாம்.

Historical 28 October owner feedback concerned 1.1.9/code15, not 1.1.15; the supplied later blocked-install screenshots supersede any assumption that an older install proves current installability. No screenshots are APK-hash-matched.

[தமிழ் / English help and other applications](../docs/three-app-help.md) · [Official website](https://universalrp2003.github.io/RP-Android-Apps/)
