"""Reproduce offline supplemental single-script data using wordfreq==3.1.1 (CC BY-SA 4.0)."""
from pathlib import Path
import re, unicodedata
from wordfreq import iter_wordlist
root = Path(__file__).resolve().parents[1]/'app/src/main/assets'
for lang, pattern, limit in [('ta',r'[அ-ஹ][\u0b80-\u0bff]+',150000),('en','[a-z]{2,32}',200000)]:
    known=set((root/f'{lang}.txt').read_text().splitlines())
    more=[]
    for raw in iter_wordlist(lang):
        w=unicodedata.normalize('NFC',raw)
        if w in known or not re.fullmatch(pattern,w) or not w.isalpha() and lang=='en':continue
        if not all(unicodedata.category(c)[0] in 'LM' for c in w):continue
        known.add(w);more.append(w)
        if len(known)>=limit:break
    (root/f'{lang}-extra.txt').write_text('\n'.join(sorted(more))+'\n')
    print(lang,len(known))
