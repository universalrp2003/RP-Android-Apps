package com.universalrp.noisemasker;

/** Synthesizes broadband sound. Digital level is not a hearing or speaker safety limit. */
final class NoiseGenerator {
    enum Color { PINK, BROWN, WHITE }
    private long state;
    private double b0, b1, b2, b3, b4, b5, b6, brown;
    private double gain;
    NoiseGenerator(long seed) { state = seed == 0 ? 1 : seed; }
    private double random() {
        state ^= state << 13; state ^= state >>> 7; state ^= state << 17;
        return ((state >>> 11) * 0x1.0p-53) * 2.0 - 1.0;
    }
    /** Mono duplicated to stereo; all state belongs to the playback thread. */
    void fill(short[] samples, Color color, float target) {
        double safeTarget = Math.max(0, Math.min(0.25, Float.isFinite(target) ? target : 0));
        for (int i = 0; i + 1 < samples.length; i += 2) {
            double white = random();
            // Paul Kellet's approximate pink-noise filter, plus leaky-integrated brown noise.
            b0 = 0.99886*b0 + white*0.0555179; b1 = 0.99332*b1 + white*0.0750759;
            b2 = 0.96900*b2 + white*0.1538520; b3 = 0.86650*b3 + white*0.3104856;
            b4 = 0.55000*b4 + white*0.5329522; b5 = -0.7616*b5 - white*0.0168980;
            double pink = (b0+b1+b2+b3+b4+b5+b6+white*0.5362)*0.11;
            b6 = white*0.115926;
            brown = (brown + 0.02*white)/1.02;
            double v = color == Color.WHITE ? white*0.42 : color == Color.BROWN ? brown*1.8 : pink;
            // Approximately 50 ms smoothing at 44.1 kHz, including startup and level changes.
            gain += (safeTarget - gain) * 0.0005;
            v = Math.max(-1.0, Math.min(1.0, v * gain));
            short s = (short)Math.round(v * 32767);
            samples[i] = s; samples[i+1] = s;
        }
    }
}
