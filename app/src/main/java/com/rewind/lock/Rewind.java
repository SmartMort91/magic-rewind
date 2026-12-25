package com.rewind.lock;

/** The trick's timing, in whole minutes. No Android code here. */
final class Rewind {
    static final long WAIT_MS = 10_000;   // silence after the last press
    static final long STEP_MS = 850;      // one minute backwards

    private long ahead;        // minutes ahead while waiting
    private long shown;        // minute on screen while rewinding
    private boolean rewinding;

    /** The minute to display, given the real current minute. */
    long display(long now) {
        return rewinding ? Math.max(shown, now) : now + ahead;
    }

    /** A volume-up press. The caller restarts the WAIT_MS timer. */
    void press(long now) {
        ahead = display(now) - now + 1;
        rewinding = false;
    }

    /** One backwards step. Returns true if another step is needed. */
    boolean step(long now) {
        if (!rewinding) {
            if (ahead == 0) return false;
            shown = now + ahead;
            ahead = 0;
            rewinding = true;
        }
        shown--;
        if (shown <= now) rewinding = false;   // back to live time
        return rewinding;
    }
}
