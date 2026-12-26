package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Client-side spell FX state. Every visual stamps its entries with the
 * client level's game time and refers to entities by network id; both are
 * meaningless in the next world or server. Tracked collections are emptied on
 * disconnect so a half-played cast can never reappear (or attach to a random
 * entity with the same id) after joining another world.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ClientFxState {
    private static final List<Runnable> CLEARERS = new ArrayList<>();

    private ClientFxState() {}

    public static synchronized <C extends Collection<?>> C track(C collection) {
        CLEARERS.add(collection::clear);
        return collection;
    }

    public static synchronized <M extends Map<?, ?>> M track(M map) {
        CLEARERS.add(map::clear);
        return map;
    }

    @SubscribeEvent
    public static synchronized void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        for (Runnable clear : CLEARERS) clear.run();
    }
}
