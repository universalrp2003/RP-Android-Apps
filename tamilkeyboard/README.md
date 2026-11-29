# Tamil & English Keyboard — 0.1 experimental

An independent, non-published Android input method for Android 8+. Enable it in Android's keyboard settings, then select it. A system warning appears for all third-party keyboards; install only software you trust. Use the globe to choose another installed input method, including Google voice typing if available. No voice service is included.

- Switch English/Tamil with EN/தமிழ். Tamil is a direct-script layout: tap a consonant to show its 12 vowel/virama forms in the three left columns; tap a form to replace that active syllable. When no consonant is active, independent vowels appear there. It is **not transliteration**. ?123 provides numbers and symbols. Tap suggestions to replace; nothing is autocorrected.
- Offline English/Tamil prefix suggestions and simple one-edit spelling candidates use the top 12,000 single-script words from each language's wordfreq frequency list. These are uncurated corpus frequencies, not verified dictionaries; they may omit valid words or contain undesirable/inaccurate entries. There is no context prediction, personal learning, morphological analysis, comprehensive spellchecker or full grammar engine.
- Offline grammar is a single possible repeated-word hint in either language; repetition can be correct, especially in Tamil. It is not a diagnosis. Review before tapping.
- No internet permission, networking, telemetry, typing-history storage, clipboard collection, or backups. Suggestions are turned off for password, email, URI, numeric, autocomplete, no-suggestions and no-personalized-learning fields. Some editors may not expose cursor context or honor edits. Android still sends keystrokes to the selected IME so it can type; a keyboard cannot independently prove a host app's field classifications.
- Optional online grammar help is **not implemented**. No provider has been chosen; any future implementation requires separate explicit opt-in and disclosure of provider, transmitted text and policy. Google's voice typing is another keyboard, not a service embedded here.

## Build and test

`./gradlew :tamilkeyboard:testDebugUnitTest :tamilkeyboard:assembleDebug` (Android SDK 36 and JDK 17). This is a debug-signed experimental build, not an upgrade-compatible or public release. Real device/editor testing is needed, including Tamil text composition and accessibility. No automatic release or site integration.

## Dictionary attribution and data provenance

Generated from **wordfreq 3.1.1 by Robyn Speer**, https://github.com/rspeer/wordfreq, PyPI package `wordfreq==3.1.1`. For each language, `top_n_list(lang, 35000)` was filtered to Unicode Tamil or lowercase ASCII English letters, deduplicated, and truncated to the first 12,000 entries; Tamil words were normalized to NFC. This is a frequency-ranked modified selection, not the complete source. Upstream describes code as Apache 2.0 and data as distributable under **CC BY-SA 4.0**, https://creativecommons.org/licenses/by-sa/4.0/ ; see `third-party/wordfreq-licensing-and-citations.txt`, including notices and citations for the underlying datasets. SUBTLEX data is freely available and its authors are credited there. These notices are also packaged with the app. The list needs quality, offensive-content and licensing review before any public distribution.
