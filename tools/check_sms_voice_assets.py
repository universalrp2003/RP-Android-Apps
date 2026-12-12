#!/usr/bin/env python3
"""Check the exact public SMS Guard voice assets against the Android catalog, without app data."""
import hashlib
import re
import tempfile
import urllib.request
import zipfile
from pathlib import Path

CATALOG = Path(__file__).resolve().parents[1] / 'smsguard/src/main/java/com/universalrp/smsguard/tts/SherpaVoiceCatalog.kt'


def assets():
    source = CATALOG.read_text()
    bases = dict(re.findall(r'private const val (\w+_BASE) =\s*"([^"]+)"', source))
    if not re.fullmatch(r'https://huggingface\.co/Jeyaram-K/piper-tamil-voices/resolve/[0-9a-f]{40}', bases['TAMIL_BASE']):
        raise ValueError('Tamil files require a fixed revision')
    if bases['TTS_MODELS_BASE'] != 'https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models':
        raise ValueError('Unrecognized voice publisher')
    pins = {}
    blocks = source.split('VerifiedVoiceFile(')[1:]
    for block in blocks:
        entry = block.split(')', 1)[0]
        base, path = re.search(r'url = "\$(\w+_BASE)/([^"\s]+)"', entry).groups()
        url = f'{bases[base]}/{path}'
        size = int(re.search(r'bytes = (\d+)L', entry)[1])
        digest = re.search(r'sha256 = "([0-9a-f]{64})"', entry)[1]
        if pins.setdefault(url, (size, digest)) != (size, digest):
            raise ValueError('Conflicting archive pins')
    if len(pins) != 10:
        raise ValueError('Review changed voice file list')
    return pins


def verify(url, size, expected):
    digest = hashlib.sha256()
    with tempfile.TemporaryFile() as copy:
        with urllib.request.urlopen(url, timeout=90) as response:
            while chunk := response.read(65536):
                if copy.tell() + len(chunk) > size:
                    raise ValueError('Oversized voice file')
                digest.update(chunk)
                copy.write(chunk)
        if copy.tell() != size or digest.hexdigest() != expected:
            raise ValueError('Voice checksum or size mismatch')
        if url.endswith('.zip'):
            with zipfile.ZipFile(copy) as archive:
                if not any(name.endswith('espeak-ng-data/phondata') for name in archive.namelist()):
                    raise ValueError('Missing eSpeak phoneme data')
    print(f'::notice title=Verified voice::{url.split("/")[-1]} {size} {expected}', flush=True)


if __name__ == '__main__':
    for url, (size, expected) in assets().items():
        verify(url, size, expected)
