package com.mak.frieren.ai;

import net.minecraft.network.chat.Component;

/**
 * What she is doing right now. Her "intent" layer sits between what she
 * perceives and what she says, so the two always agree.
 */
public enum Intent {
    FOLLOW("frieren.intent.follow"),
    PROTECT("frieren.intent.protect"),
    COMBAT("frieren.intent.combat"),
    RITE("frieren.intent.rite"),
    MIMIC("frieren.intent.mimic"),
    IDLE("frieren.intent.idle"),
    REST("frieren.intent.rest"),
    BED("frieren.intent.bed"),
    SLEEP("frieren.intent.sleep"),
    CHEST("frieren.intent.chest"),
    COOK("frieren.intent.cook");

    private final String key;
    public String key() { return key; }

    Intent(String key) {
        this.key = key;
    }

    public Component display() {
        return Component.translatable(key);
    }
}
