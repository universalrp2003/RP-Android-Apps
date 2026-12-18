# RP Speech Recognition Engine 0.2

Standalone ARM64 Android 8+ microphone benchmark. Run `bash speechengine/model.sh` before `gradle :speechengine:assembleDebug`. The script verifies the multilingual Whisper Tiny and Base archives from k2-fsa and extracts only the quantised encoder, decoder and token list. These files are bundled, not downloaded on the phone. Model: OpenAI Whisper (MIT); runtime: sherpa-onnx (Apache 2.0) and ONNX Runtime (MIT). Notices in assets.

Grant microphone access, tap Start again, speak for 3–8 seconds and stop. Compare Tamil, English and one-language Auto. Repeat a sentence twice to compare cold load and warm decode. Check accuracy independently; synthetic CI speech only exercises inference. Try airplane mode. Cancel or leave the screen to stop capture and discard pending output; native decoding already underway may finish on the worker. Only Copy sends text to the clipboard. No background service, network permission, automatic storage, keyboard integration or TTS dependency.

English retains Tiny. Tamil and Auto use Base. Mix forces Tamil decoding with Base and formats a small list of loanwords, showing the raw text when changed. It cannot recover words the model missed. Compare warm timing separately from model load.
