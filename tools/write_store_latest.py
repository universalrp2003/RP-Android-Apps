#!/usr/bin/env python3
"""Write site/store-latest.json (Tamilan Store self-update feed) from a published release.

Run after publishing a Store release, with that release's exact asset facts:
  python3 tools/write_store_latest.py --version 0.33 --size 1234567 --sha256 <64hex> \
      --whats-new-en "..." --whats-new-ta "..."
The string shapes are re-validated here with the same rules SelfUpdateCheck.parseLatestJson
applies, so a typo fails loudly instead of shipping a feed every phone rejects.
"""
import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.compile(r'^[0-9]+(?:\.[0-9]+){1,3}$')
SHA256 = re.compile(r'^[a-f0-9]{64}$')

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--version', required=True)
    parser.add_argument('--size', required=True, type=int)
    parser.add_argument('--sha256', required=True)
    parser.add_argument('--whats-new-en', default='')
    parser.add_argument('--whats-new-ta', default='')
    args = parser.parse_args()
    if not VERSION.match(args.version):
        sys.exit(f'bad version: {args.version}')
    if not SHA256.match(args.sha256):
        sys.exit('sha256 must be 64 lowercase hex characters')
    if not 0 < args.size <= 200_000_000:
        sys.exit(f'size out of range: {args.size}')
    if len(args.whats_new_en) > 400 or len(args.whats_new_ta) > 400:
        sys.exit('whats-new lines must be at most 400 characters')
    tag = f'tamilan-store-v{args.version}'
    data = {
        'version': args.version,
        'apkUrl': f'https://github.com/universalrp2003/RP-Android-Apps/releases/download/{tag}/Tamilan-Store-v{args.version}.apk',
        'size': args.size,
        'sha256': args.sha256,
        'releaseUrl': f'https://github.com/universalrp2003/RP-Android-Apps/releases/tag/{tag}',
        'whatsNewEn': args.whats_new_en,
        'whatsNewTa': args.whats_new_ta,
    }
    out = ROOT / 'site' / 'store-latest.json'
    out.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n')
    print('wrote', out, data['version'], data['size'])

if __name__ == '__main__':
    main()
