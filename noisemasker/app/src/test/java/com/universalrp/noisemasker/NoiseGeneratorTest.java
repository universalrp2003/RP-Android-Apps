package com.universalrp.noisemasker;

import org.junit.Test;
import static org.junit.Assert.*;

public class NoiseGeneratorTest {
    @Test public void colorsAreBoundedStereoAndNonSilent() {
        for (NoiseGenerator.Color color : NoiseGenerator.Color.values()) {
            NoiseGenerator generator = new NoiseGenerator(42); short[] data = new short[44100*2]; generator.fill(data, color, 0.25f);
            boolean audible = false;
            for (int i=0; i<data.length; i+=2) { assertEquals(data[i],data[i+1]); assertTrue(Math.abs((int)data[i]) < 32767); audible |= Math.abs((int)data[i]) > 100; }
            assertTrue(color.toString(), audible);
        }
    }
    @Test public void silenceAndInvalidGain() {
        NoiseGenerator generator = new NoiseGenerator(1); short[] data = new short[1024];
        generator.fill(data, NoiseGenerator.Color.PINK, Float.NaN);
        for (short s : data) assertEquals(0, s);
    }
    @Test public void zeroSeedStillProducesSound() {
        NoiseGenerator generator = new NoiseGenerator(0); short[] data = new short[10000]; generator.fill(data, NoiseGenerator.Color.WHITE, 1f);
        boolean nonzero=false; for (short s : data) nonzero |= s != 0; assertTrue(nonzero);
    }
}
