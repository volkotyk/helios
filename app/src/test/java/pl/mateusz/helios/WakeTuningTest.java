package pl.mateusz.helios;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class WakeTuningTest {
    @Test public void followUpOnlyWhenHaAsksAQuestion(){
        assertEquals(0,WakeTuning.followUp(false));
        assertEquals(15000,WakeTuning.followUp(true));
    }
    @Test public void thresholdsAreStricterThanStock(){
        assertTrue(WakeTuning.CUTOFF>0.85f&&WakeTuning.CUTOFF<1f);
        assertTrue(WakeTuning.WINDOW>5);
    }
}
