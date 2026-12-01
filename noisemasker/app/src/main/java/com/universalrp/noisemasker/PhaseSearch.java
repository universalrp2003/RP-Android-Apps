package com.universalrp.noisemasker;

/** Fixed-amplitude exploratory search. No microphone samples leave the device. */
final class PhaseSearch {
    static final int PHASES = 8;
    // RMS tone power divided by broadband input power; excludes diffuse input.
    static final double MIN_COHERENCE = 0.60;
    static final double MIN_POWER = 1e-7;
    static final double MAX_BASELINE_RATIO = 2.0; // about 3 dB
    static final double REQUIRED_IMPROVEMENT = 0.5; // 3 dB digital, exploratory only

    static final class Meter {
        private final int rate;
        private long n;
        private double inPhase, quadrature, total;
        private boolean clipped;
        Meter(int rate) { this.rate = rate; }
        void add(short[] samples, int count) {
            for (int i=0; i<count; i++, n++) {
                double value = samples[i] / 32768.0;
                if (Math.abs((int) samples[i]) >= 32760) clipped = true;
                double angle = 2 * Math.PI * 500 * n / rate;
                inPhase += value * Math.cos(angle);
                quadrature += value * Math.sin(angle);
                total += value * value;
            }
        }
        long count() { return n; }
        boolean clipped() { return clipped; }
        double tonePower() { return n == 0 ? 0 : 2*(inPhase*inPhase+quadrature*quadrature)/(n*(double)n); }
        double coherence() { return total == 0 || n == 0 ? 0 : Math.min(1, tonePower()/(total/n)); }
    }

    static int choose(double before, double after, double[] powers) {
        if (!Double.isFinite(before) || !Double.isFinite(after) || before < MIN_POWER || after < MIN_POWER
            || Math.max(before,after) / Math.min(before,after) > MAX_BASELINE_RATIO || powers.length != PHASES) return -1;
        int best = -1;
        double reference = Math.min(before, after), least = reference * REQUIRED_IMPROVEMENT;
        for (int i=0; i<powers.length; i++) {
            if (!Double.isFinite(powers[i]) || powers[i] < 0) return -1;
            if (powers[i] < least) { least = powers[i]; best = i; }
        }
        return best;
    }
}
