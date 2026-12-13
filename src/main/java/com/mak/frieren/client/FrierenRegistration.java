package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntities;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

/** Common-side (both sides) registration that has to happen before the game starts. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class FrierenRegistration {

    private FrierenRegistration() {}

    @SubscribeEvent
    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(FrierenEntities.FRIEREN.get(),
                com.mak.frieren.entity.FrierenEntity.createAttributes().build());
    }
}
