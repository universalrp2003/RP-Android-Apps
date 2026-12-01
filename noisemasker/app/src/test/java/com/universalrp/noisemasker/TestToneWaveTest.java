package com.universalrp.noisemasker;
import org.junit.Test;
import static org.junit.Assert.*;
public class TestToneWaveTest {
    @Test public void isBoundedAndFades() {
        assertEquals(0,TestToneWave.sample(0)); assertEquals(0,TestToneWave.sample(TestToneWave.FRAMES-1));
        assertEquals(0,TestToneWave.sample(-1)); assertEquals(0,TestToneWave.sample(TestToneWave.FRAMES));
        for (int i=0;i<TestToneWave.FRAMES;i++) assertTrue(Math.abs((int)TestToneWave.sample(i)) <= 820);
    }
    @Test public void is500Hz() {
        int crosses=0; short last=TestToneWave.sample(TestToneWave.RATE);
        for(int i=TestToneWave.RATE+1;i<2*TestToneWave.RATE;i++) {
            short next=TestToneWave.sample(i); if (last<=0 && next>0) crosses++; last=next;
        }
        assertEquals(500,crosses);
    }
}
