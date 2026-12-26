package com.mak.frieren.spell;

import com.mak.frieren.FrierenMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Per-server spell state (cooldown maps keyed by game time). Game time is per
 * world, so a cooldown stamped in one singleplayer world must not carry over to
 * the next world opened in the same JVM: every tracked map is cleared when the
 * server stops.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class SpellState {
    private static final List<Runnable> CLEARERS = new ArrayList<>();

    private SpellState() {}

    public static synchronized <M extends Map<?, ?>> M track(M map) {
        CLEARERS.add(map::clear);
        return map;
    }

    public static synchronized <C extends Collection<?>> C track(C collection) {
        CLEARERS.add(collection::clear);
        return collection;
    }

    @SubscribeEvent
    public static synchronized void onServerStopped(ServerStoppedEvent event) {
        for (Runnable clear : CLEARERS) clear.run();
    }
}
