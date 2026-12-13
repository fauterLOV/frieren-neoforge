package com.mak.frieren.util;

/** Retriggerable aim envelope: shots extend the hold, never restart the lift. */
public final class StaffAimClock {
    public static final int HOLD_TICKS = 30;
    public static final int RISE_TICKS = 8;
    public static final int FALL_TICKS = 10;
    private float start = Float.NEGATIVE_INFINITY;
    private float lastShot = Float.NEGATIVE_INFINITY;
    private float from;

    public void shot(float now) {
        float current = phase(now);
        if (now > lastShot + HOLD_TICKS) {
            from = current;
            start = now;
        }
        lastShot = now;
    }

    /** A channel update may extend a real cast but can never start a new one. */
    public void sustain(float now) {
        if (now >= lastShot && now <= lastShot + HOLD_TICKS) lastShot = now;
    }

    public float phase(float now) {
        if (!Float.isFinite(lastShot) || now < lastShot) return 0.0F;
        float raised = from + (1.0F - from) * Math.clamp((now - start) / RISE_TICKS, 0.0F, 1.0F);
        float fall = Math.clamp((now - lastShot - HOLD_TICKS) / FALL_TICKS, 0.0F, 1.0F);
        return raised * (1.0F - fall);
    }
}
