package com.universalrp.noisemasker;

/** Offline DSP only. Values are relative digital energy, never dB SPL. */
final class SpectrumSummary {
    static final int SIZE = 2048;
    private final int sampleRate;
    private final double[] bins = new double[SIZE / 2];
    private int frames;
    private long nearFullScaleSamples;
    // Symmetric Hann window mean-square; corrects window energy loss.
    private static final double WINDOW_POWER = 3.0 * (SIZE - 1) / (8.0 * SIZE);
    SpectrumSummary(int sampleRate) { this.sampleRate = sampleRate; }

    void add(short[] pcm) {
        if (pcm.length != SIZE) throw new IllegalArgumentException("Expected a complete frame");
        double[] real = new double[SIZE], imag = new double[SIZE];
        for (int i = 0; i < SIZE; i++) {
            if (Math.abs((int) pcm[i]) >= 32760) nearFullScaleSamples++;
            real[i] = (pcm[i] / 32768.0) * (0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / (SIZE - 1)));
        }
        for (int i = 1, j = 0; i < SIZE; i++) {
            int bit = SIZE >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double tmp = real[i]; real[i] = real[j]; real[j] = tmp; }
        }
        for (int len = 2; len <= SIZE; len <<= 1) {
            double angle = -2 * Math.PI / len, wrBase = Math.cos(angle), wiBase = Math.sin(angle);
            for (int start = 0; start < SIZE; start += len) {
                double wr = 1, wi = 0;
                for (int j = 0; j < len / 2; j++) {
                    int a = start + j, b = a + len / 2;
                    double tr = wr * real[b] - wi * imag[b], ti = wr * imag[b] + wi * real[b];
                    real[b] = real[a] - tr; imag[b] = imag[a] - ti; real[a] += tr; imag[a] += ti;
                    double next = wr * wrBase - wi * wiBase; wi = wr * wiBase + wi * wrBase; wr = next;
                }
            }
        }
        for (int i = 0; i < bins.length; i++) bins[i] += (real[i] * real[i] + imag[i] * imag[i]) / (SIZE * (double) SIZE);
        frames++;
    }
    Result result() {
        double[] band = new double[3]; double max = 0, testPower = 0; int strongest = 0;
        for (int i = 1; i < bins.length; i++) {
            double hz = i * sampleRate / (double) SIZE;
            if (hz < 80 || hz > 8000) continue;
            double p = bins[i] / Math.max(1, frames);
            band[hz < 250 ? 0 : hz < 2000 ? 1 : 2] += p;
            if (hz >= 400 && hz <= 600) testPower += p;
            if (p > max) { max = p; strongest = i; }
        }
        double total = band[0] + band[1] + band[2];
        // One-sided power (DC/Nyquist are outside the test band), RMS relative
        // to a full-scale PCM sample. This is NOT acoustic SPL.
        double testMeanSquare = 2.0 * testPower / WINDOW_POWER;
        double testDbfs = testMeanSquare >= 1e-10 ? 10.0 * Math.log10(testMeanSquare) : Double.NEGATIVE_INFINITY;
        boolean nearClipping = nearFullScaleSamples > 0;
        if (frames == 0 || total < 1e-9) return new Result(false, 0, 0, 0, 0, testDbfs, nearClipping);
        return new Result(true, strongest * sampleRate / (double) SIZE,
                100 * band[0] / total, 100 * band[1] / total, 100 * band[2] / total, testDbfs, nearClipping);
    }
    static final class Result {
        final boolean signal, nearClipping; final double peak, low, mid, high, testDbfs;
        Result(boolean signal, double peak, double low, double mid, double high, double testDbfs, boolean nearClipping) {
            this.signal = signal; this.peak = peak; this.low = low; this.mid = mid; this.high = high;
            this.testDbfs = testDbfs; this.nearClipping = nearClipping;
        }
    }
}
