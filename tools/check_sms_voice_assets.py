#!/usr/bin/env python3
"""Verify the two public Tamil Piper models against their upstream revision before pinning."""
import hashlib
import json
import re
import urllib.parse
import urllib.request

REPO = 'Jeyaram-K/piper-tamil-voices'


def inspect(revision='main'):
    with urllib.request.urlopen(f'https://huggingface.co/api/models/{REPO}/revision/{revision}?blobs=true', timeout=30) as response:
        metadata = json.load(response)
    sha = metadata['sha']
    if not re.fullmatch('[0-9a-f]{40}', sha) or revision not in ('main', sha):
        raise ValueError('Unexpected voice repository revision')
    print(f'::notice title=Tamil voices::revision={sha}', flush=True)
    count = 0
    for item in metadata['siblings']:
        path = item['rfilename']
        if not re.fullmatch(r'[a-zA-Z0-9_. /-]+\.onnx(?:\.json)?', path) or '..' in path:
            continue
        if not re.search('valluv|hema', path, re.I):
            continue
        size = item['size']
        if not 0 < size <= 150_000_000:
            raise ValueError('Unexpected voice file size')
        url = f'https://huggingface.co/{REPO}/resolve/{sha}/{urllib.parse.quote(path)}?download=true'
        digest = hashlib.sha256()
        blob = hashlib.sha1(f'blob {size}\0'.encode(), usedforsecurity=False)
        total = 0
        with urllib.request.urlopen(url, timeout=90) as response:
            while chunk := response.read(65536):
                total += len(chunk)
                if total > size:
                    raise ValueError('Oversized voice file')
                digest.update(chunk)
                blob.update(chunk)
        match = (digest.hexdigest() == item['lfs']['sha256'] if item.get('lfs') else
                 path.endswith('.json') and blob.hexdigest() == item['blobId'])
        if total != size or not match:
            raise ValueError('Voice checksum or size mismatch')
        print(f'::notice title=Verified voice::{path} {total} {digest.hexdigest()}', flush=True)
        count += 1
    if count != 4:
        raise ValueError('Review changed voice file list')


if __name__ == '__main__':
    inspect()
