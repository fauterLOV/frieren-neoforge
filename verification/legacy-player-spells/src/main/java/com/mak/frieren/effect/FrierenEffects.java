package com.mak.frieren.effect;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Mob effects owned by the mod. */
public final class FrierenEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, FrierenMod.MOD_ID);

    /** Sorganeil's grip: the target cannot walk, jump or cast while it lasts. */
    public static final DeferredHolder<MobEffect, MobEffect> SORGANEIL =
            EFFECTS.register("sorganeil", SorganeilEffect::new);

    /** Sharp Wire's hang: the victim dangles on the wire, speed and jump zeroed. */
    public static final DeferredHolder<MobEffect, MobEffect> SHARP_WIRE =
            EFFECTS.register("sharp_wire", SharpWireEffect::new);

    private FrierenEffects() {}
}
