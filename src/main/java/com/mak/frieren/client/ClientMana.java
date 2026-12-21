package com.mak.frieren.client;

/** Client-side copy of the player's own mana pool, fed by {@code frieren:mana_sync}. */
public final class ClientMana {
    /** Current mana; negative until the first sync arrives. */
    public static volatile float mana = -1.0F;
    /** Pool capacity; negative until the first sync arrives. */
    public static volatile float max = -1.0F;
    public static volatile int syncCount;

    private ClientMana() {}

    public static void set(float mana, float max) {
        ClientMana.mana = Math.max(0.0F, mana);
        ClientMana.max = Math.max(1.0F, max);
        syncCount++;
    }

    public static void reset() {
        mana = -1.0F;
        max = -1.0F;
    }

    public static boolean ready() {
        return max > 0.0F;
    }
}
