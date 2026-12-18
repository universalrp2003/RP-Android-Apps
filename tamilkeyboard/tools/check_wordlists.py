#!/usr/bin/env python3
"""Structural checks only: passing is not proof that dictionary content is suitable."""
from pathlib import Path
import unicodedata
root = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
for name in ('en', 'ta'):
    words = (root / f'{name}.txt').read_text(encoding='utf-8').splitlines()
    assert len(words) == len(set(words)) == 12000, name
    for word in words:
        assert word == unicodedata.normalize('NFC', word) and word, (name, word)
        assert not any(unicodedata.category(c).startswith('C') for c in word), (name, word)
        if name == 'en':
            assert all('a' <= c <= 'z' for c in word), word
        else:
            assert all('\u0b80' <= c <= '\u0bff' for c in word), word
    print(f'{name}: {len(words)} unique, NFC, single-script entries; content remains uncurated')
    extra = (root / f'{name}-extra.txt').read_text(encoding='utf-8').splitlines()
    assert extra == sorted(set(extra)) and not set(extra).intersection(words)
    assert len(extra)+len(words) == (200000 if name == 'en' else 64524)
    for w in extra:
        assert w and unicodedata.normalize('NFC', w) == w
        assert all(('a' <= c <= 'z' if name == 'en' else '\u0b80' <= c <= '\u0bff') for c in w)
