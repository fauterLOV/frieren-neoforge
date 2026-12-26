package com.mak.frieren.compat;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/** Registry-name and tag helpers for entities supplied by other content mods. */
public final class Compat {
    /** Mods may put their mimics in this tag; the id check below is the fallback. */
    public static final TagKey<EntityType<?>> MIMICS = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "mimics"));

    private Compat() {}

    /** A mimic is anything a pack says is one, plus anything whose registry name says so. */
    public static boolean isMimic(Entity entity) {
        if (!(entity instanceof Mob)) return false;
        if (entity.getType().is(MIMICS)) return true;
        String path = EntityType.getKey(entity.getType()).getPath();
        return path.contains("mimic") || path.contains("mimicry") || path.contains("mimick");
    }

    /** Detect demon-like creatures across registries without hard-coding one mod. */
    public static boolean isDemon(Entity entity) {
        String path = EntityType.getKey(entity.getType()).getPath();
        return path.contains("demon") || path.contains("devil") || path.contains("fiend")
                || path.contains("imp_") || path.endsWith("_imp") || path.contains("hellspawn");
    }

    /**
     * Kept as a compatibility seam for the wire and restraint spells. This mod's
     * spell API has no external cast object to interrupt; its own cast guards
     * prevent a held caster from starting another spell.
     */
    public static void interruptCast(net.minecraft.world.entity.LivingEntity entity) {}

}
