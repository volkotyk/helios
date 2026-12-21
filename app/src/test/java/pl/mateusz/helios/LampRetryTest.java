package pl.mateusz.helios;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class LampRetryTest {
    private final List<Long> pauses=new ArrayList<>();
    private final LampRetry.Pause pause=pauses::add;

    @Test public void firstSuccessNeedsNoPause() throws Exception {
        assertEquals("ok",LampRetry.run(()->"ok",pause));
        assertTrue(pauses.isEmpty());
    }

    @Test public void transientOemFailureIsRetried() throws Exception {
        int[] calls={0};
        Boolean result=LampRetry.run(()->{if(++calls[0]<3)throw new NullPointerException("oem");return Boolean.FALSE;},pause);
        assertEquals(Boolean.FALSE,result);
        assertEquals(3,calls[0]);
        assertEquals(2,pauses.size());
        assertEquals(LampRetry.PAUSE_MS,(long)pauses.get(0));
    }

    @Test public void lastFailureReachesTheCaller() {
        int[] calls={0};
        try{
            LampRetry.run(()->{calls[0]++;throw new IllegalStateException("dock "+calls[0]);},pause);
            fail("expected the last failure");
        }catch(Exception e){
            assertEquals("dock "+LampRetry.ATTEMPTS,e.getMessage());
        }
        assertEquals(LampRetry.ATTEMPTS,calls[0]);
        assertEquals(LampRetry.ATTEMPTS-1,pauses.size());
    }
}
