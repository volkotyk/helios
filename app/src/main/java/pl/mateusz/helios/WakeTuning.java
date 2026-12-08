package pl.mateusz.helios;

/**
 * Fork-only: wake-word thresholds and the follow-up rule of one voice session.
 * The owner reported up to 10 wake-ups a day without "Okay Nabu" (2026-12-08). The stock values (cutoff 0.85, window 5) are
 * the most lenient preset of the model, and the unconditional 6 s follow-up turned one false wake-up into chains of up to 20 runs.
 */
final class WakeTuning {
    private WakeTuning(){}
    /** Mean model probability over the sliding window that counts as a detection. Stock: 0.85. */
    static final float CUTOFF=0.95f;
    /** Inference steps in the sliding window. Stock: 5. */
    static final int WINDOW=7;
    /** Time to start speaking after an answer that asks a question. */
    static final long FOLLOW_UP_MS=15000;
    /** Listen again without the wake word only when HA asks a question; 0 ends the session. */
    static long followUp(boolean continueConversation){return continueConversation?FOLLOW_UP_MS:0;}
}
