package com.universalrp.noisemasker;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhaseSearchTest {
    private PhaseSearch.Meter meter(double source, double output, double phase) {
        PhaseSearch.Meter m = new PhaseSearch.Meter(44100);
        for (int block=0;block<50;block++) {
            short[] samples = new short[441];
            for(int i=0;i<samples.length;i++) {
                double t = 2*Math.PI*500*(block*441+i)/44100;
                samples[i] = (short)Math.round(32767*(source*Math.sin(t)+output*Math.sin(t+phase)));
            }
            m.add(samples, samples.length);
        }
        return m;
    }
    @Test public void simulatedSearchReducesKnownStableTone() {
        double baseline = meter(.04,0,0).tonePower(); double[] trial = new double[8];
        for (int i=0;i<8;i++) trial[i]=meter(.04,.03,2*Math.PI*i/8).tonePower();
        assertEquals(4,PhaseSearch.choose(baseline,baseline,trial));
        assertTrue(trial[4] < baseline*.5); assertTrue(trial[0] > baseline);
    }
    @Test public void refusesUnstableOrWeakBaselinesAndInvalidData() {
        double[] trial = new double[]{.01,.01,.01,.01,.01,.01,.01,.01};
        assertEquals(-1, PhaseSearch.choose(1,3,trial));
        assertEquals(-1, PhaseSearch.choose(0,0,trial));
        trial[2]=Double.NaN; assertEquals(-1,PhaseSearch.choose(1,1,trial));
    }
    @Test public void refusesWhenNoPhaseImprovesByRequiredAmount() {
        double[] trial = new double[]{1,1,1,1,1,1,1,1};
        assertEquals(-1,PhaseSearch.choose(1,1,trial));
    }
    @Test public void meterDetectsToneSilenceAndClipping() {
        PhaseSearch.Meter m=meter(.1,0,0);
        assertEquals(.005,m.tonePower(),.00002); assertTrue(m.coherence()>.99);
        m=new PhaseSearch.Meter(44100); m.add(new short[]{0,Short.MIN_VALUE},2); assertTrue(m.clipped());
        m=new PhaseSearch.Meter(44100); m.add(new short[441],441); assertEquals(0,m.coherence(),0);
    }
}
