package com.mak.frieren.ai;

import java.util.EnumSet;
import java.util.Random;

/**
 * Her personality. Small, deliberate numbers instead of a huge state machine:
 * she is calm, slow to anger, curious, and quietly sad. The lines she picks
 * depend on mood, so the same situation never quite reads the same twice.
 */
public final class Personality {

    public enum Mood {
        CALM,
        CURIOUS,
        WISTFUL,
        ANNOYED,
        GRIEVING,
        SLEEPY
    }

    private final Random random = new Random();

    private Mood mood = Mood.CALM;
    private int moodTicks;

    /** How much she likes you, -100..100. Falls when you die or run off. */
    private int affinity = 20;
    /** Her private running total of souls guided. She keeps count. */
    private int soulsGuided;
    /** Days she has travelled with you. */
    private int daysTogether;

    /**
     * Canon Frieren, in two numbers.
     *
     * grimoireHunger — she collects spells the way other people collect debts.
     * It rises on its own and only a book settles it.
     *
     * sleepiness — she has all the time in the world and spends a fair part of
     * it asleep. Rises at night, falls in the morning.
     */
    private int grimoireHunger = 35;
    private int sleepiness;

    public Mood mood() {
        return mood;
    }

    public int affinity() {
        return affinity;
    }

    public int soulsGuided() {
        return soulsGuided;
    }

    public int daysTogether() {
        return daysTogether;
    }

    public int grimoireHunger() {
        return grimoireHunger;
    }

    public int sleepiness() {
        return sleepiness;
    }

    /** A book found, or at least a chest that might have been one. */
    public void satisfyGrimoire() {
        grimoireHunger = Math.max(0, grimoireHunger - 70);
        setMood(Mood.CURIOUS, 600);
    }

    public void addDay() {
        daysTogether++;
    }

    public void addSoul() {
        soulsGuided++;
    }

    /** Restore totals in O(1), not a loop for every saved day/soul. */
    public void restoreTotals(int affinity, int souls, int days) {
        this.affinity = Math.clamp(affinity, -100, 100);
        this.soulsGuided = Math.max(0, souls);
        this.daysTogether = Math.max(0, days);
    }

    public void adjustAffinity(int delta) {
        affinity = Math.max(-100, Math.min(100, affinity + delta));
    }

    public void setMood(Mood m, int ticks) {
        if (m == mood) {
            moodTicks = Math.max(moodTicks, ticks);
            return;
        }
        mood = m;
        moodTicks = ticks;
    }

    public void tick() {
        if (moodTicks > 0) {
            moodTicks--;
            if (moodTicks == 0 && mood != Mood.GRIEVING) {
                mood = Mood.CALM;
            }
        }
    }

    /** Once a second or so, her own two appetites move on their own. */
    public void slowTick(boolean night) {
        if (random.nextInt(120) == 0) {
            grimoireHunger = Math.min(100, grimoireHunger + 1);
        }
        if (night) {
            if (random.nextInt(90) == 0) {
                sleepiness = Math.min(100, sleepiness + 1);
            }
        } else if (random.nextInt(150) == 0) {
            sleepiness = Math.max(0, sleepiness - 1);
        }
    }

    public void rested() {
        sleepiness = 0;
        if (mood == Mood.SLEEPY) mood = Mood.CALM;
    }

    /**
     * Chooses a line key from a pool that matches the current mood.
     * Falls back to the calm pool so she never goes silent.
     */
    public String pick(String topic, EnumSet<Mood> allowed, String fallbackTopic) {
        String key = "frieren.line." + topic + "." + mood.name().toLowerCase();
        if (allowed != null && !allowed.contains(mood)) {
            key = "frieren.line." + fallbackTopic + "." + mood.name().toLowerCase();
        }
        return key;
    }

    public Random random() {
        return random;
    }
}
