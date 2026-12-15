package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Data components owned by the mod. */
public final class FrierenComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, FrierenMod.MOD_ID);

    /** Spell level of the Flower Field item: 1, 2 or 3. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FLOWER_FIELD_LEVEL =
            COMPONENTS.registerComponentType("flower_field_level", builder -> builder
                    .persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    private FrierenComponents() {}
}
