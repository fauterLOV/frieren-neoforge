package com.mak.frieren.client;

/**
 * The free hand's "catch the staff" curve.
 *
 * A plain rest-to-aim lerp reads as a hand sliding along a rail. The reference
 * two-handed animation does something else: the hand swings PAST the shaft,
 * draws back onto it, and the wrist rolls closed a beat later. Four beats in
 * the cast phase:
 *
 *   0.00 -> 0.24   lift off the resting pose
 *   0.24 -> 0.52   cross to the staff, overshooting the grip
 *   0.52 -> 0.78   draw back onto the shaft
 *   0.78 -> 1.00   hold, wrist finishes closing
 *
 * It is a pure function of the cast phase, so the player and Frieren run the
 * identical curve from their own numbers, and it reverses cleanly as the cast
 * ends. Nothing is read from an animation library — that is what keeps it out
 * of the PlayerAnimator conflict we hit earlier.
 */
public final class StaffCatch {

    private StaffCatch() {}

    private static float smooth(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    /**
     * How far the arm has travelled: 0 at rest, 1 on the grip. The value briefly
     * exceeds 1 in the middle — that is the overshoot that makes the motion read
     * as a catch rather than a slide. 0.92 on the way back leaves a small recoil.
     */
    public static float reach(float phase, float windup) {
        if (phase <= 0.0F) return 0.0F;
        if (phase >= 1.0F) return 1.0F;
        float peak = Math.max(1.0F, windup);
        if (phase < 0.24F) {
            return 0.35F * smooth(phase / 0.24F);
        }
        if (phase < 0.52F) {
            return 0.35F + (peak - 0.35F) * smooth((phase - 0.24F) / 0.28F);
        }
        if (phase < 0.78F) {
            return peak + (0.92F - peak) * smooth((phase - 0.52F) / 0.26F);
        }
        return 0.92F + 0.08F * smooth((phase - 0.78F) / 0.22F);
    }

    /**
     * Wrist closing. Starts once the hand is nearly at the staff, and finishes
     * just after the hold, so the grip visibly closes after the reach.
     */
    public static float grip(float phase, float lag) {
        float t = (phase - lag) / Math.max(0.05F, 1.0F - lag);
        return smooth(Math.max(0.0F, Math.min(1.0F, t)));
    }
}
