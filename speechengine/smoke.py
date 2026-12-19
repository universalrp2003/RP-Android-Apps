"""Decode synthetic audio on CI; not a phone performance or accuracy test."""
import subprocess, wave, numpy as np, sherpa_onnx
for lang, voice, phrase in [('en','en','Hello, how are you today?'),('ta','ta','வணக்கம் நீங்கள் எப்படி இருக்கிறீர்கள்'),('','en','Good morning everyone'),('ta','ta','நாளைக்கு மார்னிங் ஆபீஸ் போக வேண்டும்')]:
    base = 'speechengine/src/main/assets/whisper/' + ('tiny-' if lang=='en' else 'base-')
    subprocess.run(['espeak-ng','-v',voice,'-w','/tmp/check.wav',phrase],check=True)
    with wave.open('/tmp/check.wav','rb') as w:
        audio=np.frombuffer(w.readframes(w.getnframes()),dtype='<i2').astype('float32')/32768
        rate=w.getframerate()
    model=sherpa_onnx.OfflineRecognizer.from_whisper(encoder=base+'encoder.int8.onnx', decoder=base+'decoder.int8.onnx',tokens=base+'tokens.txt',language=lang,task='transcribe',num_threads=3)
    for limit in ([6,16] if lang=='ta' else [6]):
        stream=model.create_stream()
        stream.set_option('max_tokens_per_second',str(limit))
        stream.accept_waveform(rate,audio)
        model.decode_stream(stream)
        print(f'::notice::Synthetic {lang or "auto"} {limit}/s → {stream.result.text}')
        assert stream.result.text.strip()
    if lang == 'ta':
        prefix='speechengine/src/main/assets/indic/indicconformer-ta-'
        tamil=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=prefix+'int8-matmul.onnx',tokens=prefix+'tokens.txt',num_threads=3)
        sample=tamil.create_stream()
        sample.accept_waveform(rate,audio)
        tamil.decode_stream(sample)
        print('::notice::Indic Tamil → '+sample.result.text)
        assert any('\u0b80'<=c<='\u0bff' for c in sample.result.text)
