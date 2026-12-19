# RP Voice Engine 0.9 — test candidate, not a release

The owner auditioned the three synthetic samples in run 50501993910 and said “All 3 are good”. The installed application and these packs have not yet been tested together on a phone. HemaLatha is excluded by owner preference. The current public release remains 0.8; do not publish 0.9 without separate owner approval and the release gates.

- Two optional Tamil Piper packs: Rasa female and Rasa male. Model cards state CC BY 4.0; attribute tinisoft and AI4Bharat Rasa, and review the exact model/data and dependency licenses before public release. Existing Valluvar and English voices are retained; preferences and voice files are not intentionally reset.
- Indian English SPICOR is an experimental owner-test option only. The model repository lists AGPL-3.0, and the underlying SPICOR dataset and LJSpeech base checkpoint terms have **not** been cleared for distribution. Stop before public release unless these terms and all obligations are verified; the candidate downloads the model from its upstream source and does not bundle it in the APK.
- On-demand files use immutable source revisions, pinned byte lengths and SHA-256 values, including the Piper configuration and existing eSpeak archive. Samples were generated with Piper on a Linux runner, not by this Android app's Sherpa-ONNX runtime. Phone download, offline speech, upgrade, accessibility/TTS voice selection, `en-IN`, mixed Tamil/English, sound quality, memory and latency remain to be checked.
- The APK is arm64-v8a only. Do not uninstall or clear data to force installation: incompatible signing identities cannot update in place, and uninstalling may erase data.

## Candidate build evidence

- Source commit `d13c642e` and [candidate run 50502743734](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50502743734) succeeded: app-only unit tests, lint, release assembly, package/version/ABI and signing checks. The run's display name still says 0.8 (the registered default-branch workflow name); the artifact is explicitly 0.9/code 9.
- Artifact `17316070289`, archive SHA-256 `7ce84273bda24c7e0842fdf3de0da8b2b55592320892634e1880cc6073b3b495`, expires 2027-01-02T15:08:39Z; `RP-Voice-Engine-v0.9.apk`, 34,379,314 bytes, SHA-256 `26c9c6f4b82d435322f449236616abef70b523e25651107b04e75e5ff1d5e368`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Local repository source checks: 1,213 tests passed before this candidate. No Android emulator, physical-device install, or Sherpa speech synthesis for the new packs has been run as part of this candidate workflow.
