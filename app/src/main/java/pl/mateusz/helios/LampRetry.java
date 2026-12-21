package pl.mateusz.helios;

/**
 * Retries one dock lamp call. The OEM binder can refuse a call and accept the next one
 * (2026-12-21: turnOff returned NullPointerException and the lamp stayed on). Fork-only.
 */
final class LampRetry {
    interface Call<T>{T run() throws Exception;}
    interface Pause{void sleep(long ms) throws InterruptedException;}
    static final int ATTEMPTS=3;
    static final long PAUSE_MS=300;
    private LampRetry(){}
    /** Runs the call up to ATTEMPTS times with PAUSE_MS between attempts; the last failure goes to the caller. */
    static <T> T run(Call<T> call,Pause pause) throws Exception {
        for(int attempt=1;;attempt++){
            try{return call.run();}
            catch(Exception e){if(attempt>=ATTEMPTS)throw e;pause.sleep(PAUSE_MS);}
        }
    }
}
