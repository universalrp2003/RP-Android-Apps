# Sooktam 2 investigation — private testing

The owner requested adding Sooktam for testing while retaining SPICOR and all existing voices. No Sooktam voice is implemented or tested yet; do not label another synthesizer as Sooktam. The existing 0.9 candidate and its SPICOR publication hold remain unchanged.

## Findings

- [BharatGen's Sooktam 2 model card](https://huggingface.co/bharatgenai/sooktam2) describes Indian English support, F5-TTS, reference-guided synthesis, and an Apache 2.0 license with attribution to NOTICE. Model access is gated; the user must log in and review the conditions before obtaining files. This review has not inspected or pinned the actual model, NOTICE, dependencies, or exact checkpoint terms.
- The documented inference interface requires Python, custom model code, a reference audio clip and its transcript. A reference clip must have a suitable permission for the intended use. The existing Android catalog and synthesis path uses Piper/Sherpa model packs: a Sooktam checkpoint is not a Piper ONNX pack and cannot be added as a working catalog entry merely by changing a URL.
- [BharatGen's model page](https://bharatgen.com/models/) recommends an 8 GB GPU for Sooktam 2. This is not an Android benchmark. A separate [AIKosh listing](https://aikosh.indiaai.gov.in/home/models/details/sooktam2_2.html) reports 1.25 GB, but without access to the exact downloadable files this is not an independently verified checkpoint size or Android RAM measurement.
- An external [mobile experiment](https://github.com/Gpsingh154/Mobile-Language-App) describes using Kokoro as a fallback, not an actual Sooktam 2 mobile inference model. It is not evidence of a ready-to-use Sooktam Android conversion.

## Next steps

1. Obtain the actual checkpoint, model code, NOTICE and terms through authorized access; record revision, file sizes and hashes. Do not ask for or store account credentials or access tokens.
2. Obtain a clearly licensed Indian English reference recording and verbatim transcript. Verify the rights for testing and potential redistribution separately.
3. In a private environment, run the official inference and compare speech with SPICOR. Review dependencies and checkpoint provenance. Do not execute model-supplied code blindly.
4. Investigate conversion and a compatible on-device backend, then measure real Android download size, memory, latency and offline synthesis. Only add a selectable voice after an end-to-end synthesis test; preserve all existing voices and settings.
5. Before publication, independently resolve Sooktam's licensing and distribution obligations, the SPICOR hold in `rp-voice-engine-0.9-candidate.md`, and Android release gates. No public release is authorized as a substitute for those checks.

## Owner size decision and further search — 19 December 2026

The owner declined Sooktam because the desired voice must be under 100 MB. Do not download or integrate Sooktam in this round. The owner's file-list screenshot shows `model_1250000.pt` as 5.38 GB and `sooktam.safetensors` as 1.34 GB; the supplied `config.json` names the former. No quantized under-100-MB checkpoint or phone measurement was identified. The owner-uploaded LICENSE is Apache 2.0 and NOTICE identifies BharatGen; this does not verify the model's full dependency or training lineage.

SPICOR remains the owner-test choice. Its pinned ONNX is 63,516,050 bytes; the config and shared eSpeak archive bring the initial download to 72,557,928 bytes (decimal), under 100 MB. This is download size, not a measured installed footprint, peak memory, or complete APK-plus-data size. Android synthesis and release clearance remain outstanding as documented in the 0.9 candidate notes. A third party's assertion that the data is CC BY 4.0 is useful leads, not primary evidence of the exact corpus terms. NavGurukul's [speech-to-speech service page](https://labs.navgurukul.org/) describes separate deployment and reporting terms; their applicability to the independently downloaded model is not established.

A further candidate is [WinUzer/piper-en-in v1.0](https://github.com/WinUzer/piper-en-in/releases/tag/v1.0): GitHub's release API reports a 67,194,041-byte archive and SHA-256 `3be56e348a3cf4441f8cae455321c148b895cc1e93a8e5867bc69608e1684acf`. The [repository](https://github.com/WinUzer/piper-en-in) calls it an Indian English Piper voice for Android but gives no model card, training provenance or license. The archive has not been downloaded, inspected, or auditioned, so its contents, format, sound and rights are unverified. Do not add it as a substitute on this evidence. A different [Indic TTS project](https://github.com/h2210316651/indic-tts) explicitly says its Indian-English selection falls back to a British voice, so its Indian-English label is not proof of an Indian-accent model.

Next useful step is primary clarification from NavGurukul/IISc on the exact SPICOR checkpoint and data permissions and a real Android candidate test, not a claim of clearance based on an AGPL label or general availability. The public release stays on hold.
