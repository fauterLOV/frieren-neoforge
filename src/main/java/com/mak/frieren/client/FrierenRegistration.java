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
        event.put(FrierenEntities.MIMIC.get(), net.minecraft.world.entity.Mob.createMobAttributes()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,
                        com.mak.frieren.entity.CofferMimic.MAX_HEALTH).build());
        event.put(FrierenEntities.FRIEREN.get(),
                com.mak.frieren.entity.FrierenEntity.createAttributes().build());
    }

    @SubscribeEvent
    public static void onSpawn(net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent event) {
        event.register(FrierenEntities.MIMIC.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                com.mak.frieren.entity.CofferMimic::spawnAllowed,
                net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
