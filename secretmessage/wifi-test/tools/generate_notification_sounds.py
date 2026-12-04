#!/usr/bin/env python3
"""Generate the app-owned, royalty-free PCM notification assets deterministically."""
from pathlib import Path
import math
import struct
import wave

RATE = 44100
OUT = Path(__file__).resolve().parents[1] / 'app/src/main/res/raw'

def write(name, samples):
    OUT.mkdir(parents=True, exist_ok=True)
    with wave.open(str(OUT / name), 'wb') as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(RATE)
        out.writeframes(b''.join(struct.pack('<h', max(-32767, min(32767, round(s * 32767)))) for s in samples))

def edge(t, duration):
    return max(0.0, min(1.0, t / .004)) * max(0.0, min(1.0, (duration - t) / .012))

# Same waveform and envelopes as ToneSynthesizer.STEALTH_TAP.
phase = 0.0
stealth = []
for i in range(round(.32 * RATE)):
    t = i / RATE
    start = 0.0 if t < .07 else .14 if .14 <= t < .21 else -1
    if start < 0:
        stealth.append(0.0)
    else:
        local = t - start
        stealth.append(math.sin(phase) * math.exp(-22 * local) * edge(local, .07) * .8 * edge(t, .32))
        phase = (phase + 2 * math.pi * 440 / RATE) % (2 * math.pi)
write('stealth_double_tap.wav', stealth)

# Secret Message signature: three gently ascending bell-like notes, then a short pause.
notes = [(0.00, .26, 659.25), (.31, .26, 880.0), (.62, .42, 1046.50), (1.35, .26, 880.0), (1.66, .42, 1046.50)]
ring = []
for i in range(round(2.5 * RATE)):
    t = i / RATE
    value = 0.0
    for start, duration, freq in notes:
        local = t - start
        if 0 <= local < duration:
            value += (math.sin(2 * math.pi * freq * local) + .22 * math.sin(2 * math.pi * freq * 2.01 * local)) * math.exp(-4 * local) * edge(local, duration) * .52
    ring.append(value)
write('secret_message_ring.wav', ring)
