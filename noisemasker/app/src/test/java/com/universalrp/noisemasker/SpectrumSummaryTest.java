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
}
