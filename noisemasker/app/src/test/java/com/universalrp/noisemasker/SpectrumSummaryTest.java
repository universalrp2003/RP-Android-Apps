package com.universalrp.noisemasker;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpectrumSummaryTest {
    @Test public void silentInputDoesNotInventPeak() {
        SpectrumSummary s = new SpectrumSummary(44100); s.add(new short[SpectrumSummary.SIZE]); assertFalse(s.result().signal);
    }
    @Test public void locatesKnownToneAndBand() {
        int rate = 44100; short[] pcm = new short[SpectrumSummary.SIZE];
        for (int i=0; i<pcm.length; i++) pcm[i] = (short)(10000 * Math.sin(2*Math.PI*500*i/rate));
        SpectrumSummary s = new SpectrumSummary(rate); s.add(pcm); SpectrumSummary.Result r = s.result();
        assertTrue(r.signal); assertEquals(500, r.peak, 22); assertTrue(r.mid > 99); assertEquals(100, r.low+r.mid+r.high, 0.001);
    }
    @Test public void tracksLowAndHighTones() {
        int rate = 44100;
        for (int hz : new int[]{129, 4000}) {
            SpectrumSummary s = new SpectrumSummary(rate); short[] pcm = new short[SpectrumSummary.SIZE];
            for (int i=0;i<pcm.length;i++) pcm[i]=(short)(12000 * Math.sin(2*Math.PI*hz*i/rate));
            s.add(pcm); SpectrumSummary.Result r=s.result();
            assertEquals(hz, r.peak, 22); assertTrue(hz<250 ? r.low > 95 : r.high > 95);
        }
    }
    private SpectrumSummary.Result tone(double amplitude, int hz) {
        SpectrumSummary s = new SpectrumSummary(44100);
        for (int f=0; f<4; f++) {
            short[] pcm = new short[SpectrumSummary.SIZE];
            for (int i=0; i<pcm.length; i++) pcm[i] = (short)(amplitude * Math.sin(2*Math.PI*hz*(f*pcm.length+i)/44100));
            s.add(pcm);
        }
        return s.result();
    }
    @Test public void measuresKnownBandRmsAndAmplitudeDifference() {
        SpectrumSummary.Result loud = tone(16000, 500), quiet = tone(8000, 500);
        assertEquals(20*Math.log10(16000/32768.0/Math.sqrt(2)), loud.testDbfs, 0.05);
        assertEquals(20*Math.log10(2), loud.testDbfs - quiet.testDbfs, 0.05);
        assertFalse(loud.nearClipping);
    }
    @Test public void reportsFloorForSilenceAndRejectsOutOfBandTone() {
        SpectrumSummary s = new SpectrumSummary(44100); s.add(new short[SpectrumSummary.SIZE]);
        assertEquals(Double.NEGATIVE_INFINITY, s.result().testDbfs, 0);
        assertTrue(tone(16000, 2000).testDbfs < -70);
    }
    @Test public void flagsNearFullScaleInput() {
        SpectrumSummary s = new SpectrumSummary(44100); short[] pcm = new short[SpectrumSummary.SIZE];
        pcm[0] = Short.MIN_VALUE; s.add(pcm); assertTrue(s.result().nearClipping);
    }
}
