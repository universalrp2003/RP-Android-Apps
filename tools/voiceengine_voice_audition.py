#!/usr/bin/env python3
"""Research-only voice auditions. No APK build, model distribution, or private text."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import urllib.request
import wave

VOICES = (
    ('Tamil-Rasa-Female', 'tinisoft/piper-ta_IN-rasa_female-medium',
     '89e15edafc8b31e66ddf25f2adbe3bd3f20a9496', 'ta_IN-rasa_female-medium',
     63511037, '1befd7c4034429cecf3143d5eab4810b29833420aedb951bef4092779d074d59',
     'வணக்கம். இன்று உங்கள் வீட்டிற்கு ஒரு புதிய செய்தி வந்துள்ளது. நாளை காலை ஒன்பது மணிக்கு சந்திப்போம்.'),
    ('Tamil-Rasa-Male', 'tinisoft/piper-ta_IN-rasa_male-medium',
     '0b041f8e882b1e6f41f427169be25bcb0e94f352', 'ta_IN-rasa_male-medium',
     63511037, '0df057808d684ce59e3fd1cb02d6bfd5ef860d14a9e3c515c65ca5c61062ce39',
     'வணக்கம். இன்று உங்கள் வீட்டிற்கு ஒரு புதிய செய்தி வந்துள்ளது. நாளை காலை ஒன்பது மணிக்கு சந்திப்போம்.'),
    ('Indian-English-SPICOR', 'navgurukul-ai-labs/text-to-speech-en-IN-piper',
     'a4ff93ef95684b5dafc3800b99fb78a6b4c30235', 'en_IN-dataset=spicor-english-base=ljspeech-epochs=1089',
     63516050, 'e19debae94b70ecc9d22603820373c4dc9bfceb4de8675e1138d2072fca11494',
     'Hello. You have a new message. Your appointment is tomorrow at nine thirty in the morning.'),
)


def download(url: str, path: Path, max_size: int) -> tuple[int, str]:
    digest = hashlib.sha256()
    size = 0
    request = urllib.request.Request(url, headers={'User-Agent': 'RP-Voice-Engine-voice-audition/1.0'})
    with urllib.request.urlopen(request, timeout=120) as response, path.open('wb') as output:
        while chunk := response.read(1024 * 1024):
            size += len(chunk)
            if size > max_size:
                raise ValueError('Download exceeds expected size')
            digest.update(chunk)
            output.write(chunk)
    return size, digest.hexdigest()


def main() -> int:
    out = Path(os.environ.get('AUDITION_OUTPUT', 'voice-audition-results'))
    out.mkdir(parents=True, exist_ok=True)
    results = []
    for title, repo, revision, stem, expected_size, expected_hash, text in VOICES:
        result = {'voice': title, 'repository': repo, 'revision': revision, 'model_sha256': expected_hash,
                  'purpose': 'research audition, not app or model release', 'status': 'failed'}
        print('Auditioning', title, flush=True)
        try:
            with tempfile.TemporaryDirectory(prefix='rp-voice-') as temp:
                temp = Path(temp)
                model = temp / (stem + '.onnx')
                config = temp / (stem + '.onnx.json')
                base = f'https://huggingface.co/{repo}/resolve/{revision}/{stem}.onnx'
                actual_size, actual_hash = download(base, model, expected_size)
                if (actual_size, actual_hash) != (expected_size, expected_hash):
                    raise ValueError('Model bytes or SHA-256 differ from the pinned source')
                result['config_bytes'], result['config_sha256'] = download(base + '.json', config, 100_000)
                print(f"::notice title=Voice configuration::{title} bytes={result['config_bytes']} sha256={result['config_sha256']}", flush=True)
                data = json.loads(config.read_text(encoding='utf-8'))
                result['config_espeak_voice'] = data.get('espeak', {}).get('voice')
                wav = out / (title + '.wav')
                started = time.monotonic()
                proc = subprocess.run([sys.executable, '-m', 'piper', '-m', str(model), '-c', str(config), '-f', str(wav)],
                                      input=text, text=True, capture_output=True, timeout=180)
                result['elapsed_seconds'] = round(time.monotonic() - started, 3)
                (out / (title + '.log')).write_text(proc.stdout + '\n' + proc.stderr, encoding='utf-8')
                if proc.returncode:
                    raise RuntimeError(f'Piper exited {proc.returncode}; see audition log')
                with wave.open(str(wav), 'rb') as audio:
                    result['sample_rate'] = audio.getframerate()
                    result['channels'] = audio.getnchannels()
                    result['duration_seconds'] = round(audio.getnframes() / audio.getframerate(), 3)
                    if audio.getnframes() < audio.getframerate() // 4:
                        raise ValueError('Generated WAV is too short')
                result['wav_sha256'] = hashlib.sha256(wav.read_bytes()).hexdigest()
                result['status'] = 'generated; not a device or intelligibility test'
        except Exception as exc:
            result['error'] = f'{type(exc).__name__}: {exc}'
            print('FAILED:', title, result['error'], flush=True)
        results.append(result)
    (out / 'results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    (out / 'README.txt').write_text(
        'Research-only computer-generated voice samples; no APK was built or published.\n'
        'Tamil-Rasa-Female and Tamil-Rasa-Male: model cards state CC BY 4.0; credit tinisoft and AI4Bharat Rasa.\n'
        'Indian-English-SPICOR: research audition only, license and training-data terms not cleared for distribution.\n'
        'Synthetic sentences contain no personal data. Audio quality and phone performance require listening and on-device testing.\n', encoding='utf-8')
    print(json.dumps(results, ensure_ascii=False, indent=2), flush=True)
    return int(any(row['status'] == 'failed' for row in results))


if __name__ == '__main__':
    raise SystemExit(main())
