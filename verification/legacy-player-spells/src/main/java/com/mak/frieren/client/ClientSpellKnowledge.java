package com.mak.frieren.client;


import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Client mirror of the spell-learning list; cleared when the player disconnects. */
public final class ClientSpellKnowledge {
    private static final Set<String> LEARNED = ClientFxState.track(new HashSet<>());

    private ClientSpellKnowledge() {}

    public static void set(List<String> ids) {
        LEARNED.clear();
        LEARNED.addAll(ids);
    }

    public static boolean contains(String id) {
        return id != null && LEARNED.contains(id);
    }
}
