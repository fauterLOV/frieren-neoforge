package com.mak.frieren.entity;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FrierenEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, FrierenMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<FrierenEntity>> FRIEREN =
            ENTITY_TYPES.register("frieren",
                    () -> EntityType.Builder.of(FrierenEntity::new, MobCategory.CREATURE)
                            .sized(0.6F, 1.45F)
                            .clientTrackingRange(10)
                            .build("frieren"));

    public static final DeferredHolder<EntityType<?>, EntityType<CofferMimic>> MIMIC =
            ENTITY_TYPES.register("coffer_mimic", () -> EntityType.Builder.of(CofferMimic::new, MobCategory.MONSTER)
                    .sized(.875F, .875F).clientTrackingRange(8).build("coffer_mimic"));

    private FrierenEntities() {}
}
