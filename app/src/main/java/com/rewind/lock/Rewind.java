package com.rewind.lock;

/** The trick's timing, in whole minutes. No Android code here. */
final class Rewind {
    static final long WAIT_MS = 10_000;   // silence after the last press
    static final long STEP_MS = 850;      // one minute backwards

    Rewind() {
        this(false);
    }

    Rewind(boolean future) {
        way = future ? -1 : 1;
    }

    static final String[] CURVES = {
            "Steady", "Speed up", "Slow down", "Smooth", "Heartbeat", "Big finish"};

    private final int way;     // 1: show a later time and rewind. -1: earlier, wind forward
    private long ahead;        // minutes ahead while waiting
    private long shown;        // minute on screen while rewinding
    private boolean rewinding;

    boolean rewinding() {
        return rewinding;
    }

    /**
     * The pause after step number index of a total-step rewind. Curves only move time
     * around: the whole rewind lasts as long as a steady one.
     */
    static long delay(int curve, int index, int total, long base) {
        int gaps = total - 1;
        if (gaps < 1) return base;
        double sum = 0;
        for (int i = 0; i < gaps; i++) sum += weight(curve, i, gaps);
        index = Math.min(index, gaps - 1);
        return Math.round(base * gaps * weight(curve, index, gaps) / sum);
    }

    private static double weight(int curve, int i, int gaps) {
        double x = gaps == 1 ? 0.5 : i / (double) (gaps - 1);
        switch (curve) {
            case 1: return 1.8 - 1.5 * x;                          // speed up
            case 2: return 0.3 + 1.5 * x;                          // slow down
            case 3: return 1 + 0.7 * Math.cos(2 * Math.PI * x);    // smooth
            case 4: return i % 2 == 0 ? 0.5 : 1.5;                 // heartbeat
            case 5: return i == gaps - 1 ? 3 : 1;                  // big finish
            default: return 1;
        }
    }

    /** The minute to display, given the real current minute. */
    long display(long now) {
        if (!rewinding) return now + way * ahead;
        return way > 0 ? Math.max(shown, now) : Math.min(shown, now);
    }

    /** A volume-up press. The caller restarts the WAIT_MS timer. */
    void press(long now) {
        ahead = way * (display(now) - now) + 1;
        rewinding = false;
    }

    /** Takes back one press. Returns false if there was nothing to take back. */
    boolean undo() {
        if (rewinding || ahead == 0) return false;
        ahead--;
        return true;
    }

    boolean waiting() {
        return !rewinding && ahead > 0;
    }

    /** One step back towards the real time. Returns true if another step is needed. */
    boolean step(long now) {
        if (!rewinding) {
            if (ahead == 0) return false;
            shown = now + way * ahead;
            ahead = 0;
            rewinding = true;
        }
        shown -= way;
        if (way * (shown - now) <= 0) rewinding = false;   // back to live time
        return rewinding;
    }
}
