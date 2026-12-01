package com.universalrp.noisemasker;

final class TestToneWave {
    static final int RATE = 44100;
    static final int FREQUENCY = 500;
    static final long FRAMES = RATE * 15L;
    static short sample(long frame) {
        if (frame < 0 || frame >= FRAMES) return 0;
        double fade = Math.min(1.0, Math.min(frame / 2205.0, (FRAMES - 1 - frame) / 2205.0));
        return (short)Math.round(32767 * 0.025 * Math.max(0, fade) * Math.sin(2 * Math.PI * FREQUENCY * frame / RATE));
    }
}
