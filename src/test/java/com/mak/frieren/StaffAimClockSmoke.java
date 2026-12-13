package com.mak.frieren;

import com.mak.frieren.util.StaffAimClock;

/** Only a confirmed shot can start the clock. Held input sustains it until release. */
public final class StaffAimClockSmoke {
    private static int checks;

    public static void main(String[] args) {
        StaffAimClock clock = new StaffAimClock();
        near(clock.phase(0), 0, "idle");
        clock.shot(100);
        near(clock.phase(100), 0, "first shot starts lift");
        near(clock.phase(104), .5F, "half lift");
        clock.shot(104);
        near(clock.phase(104), .5F, "repeat shot must not rewind lift");
        near(clock.phase(108), 1, "lift finishes");
        for (int tick = 108; tick <= 400; tick += 4) {
            clock.shot(tick);
            near(clock.phase(tick), 1, "held firing must stay aimed");
        }
        near(clock.phase(430), 1, "hold exactly 30 ticks after last shot");
        near(clock.phase(435), .5F, "smooth lowering");
        float before = clock.phase(435);
        clock.shot(435);
        near(clock.phase(435), before, "shot during lowering must not snap");
        near(clock.phase(443), 1, "recover aim after resumed fire");
        near(clock.phase(475), 0, "refused/absent shots must allow lowering");
        clock.shot(500);
        near(clock.phase(500), 0, "new series starts from rest");
        StaffAimClock second = new StaffAimClock();
        second.sustain(500);
        near(second.phase(504), 0, "independent caster clocks");
        second.shot(510);
        for (int tick=520; tick<=800; tick+=10) {
            second.sustain(tick);
            near(second.phase(tick), 1, "a long held channel must stay up between casts");
        }
        near(second.phase(830), 1, "release grace");
        second.sustain(835);
        near(second.phase(835), .5F, "late update must not restart the animation");
        near(second.phase(840), 0, "released hand returned to rest");
        near(clock.phase(99), 0, "time before shot");
        System.out.println("AIM CLOCK PASS: " + checks + " checks; repeat, 1.5s hold, resume, timeout, independent casters");
    }

    private static void near(float value, float expected, String why) {
        checks++;
        if (!Float.isFinite(value) || Math.abs(value - expected) > 1e-5F) {
            throw new AssertionError(why + ": " + value + " != " + expected);
        }
    }
}
