package com.mak.frieren.compat;

import com.mak.frieren.FrierenMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/** Optional bridge to the addon's public barrier API. Never loads addon classes in standalone games. */
public final class DefenseMagic {
    private DefenseMagic() {}

    private record Api(Method find, Method active, Method absorb) {}
    private static final class Bridge {
        static final Api API = bind();
        private static Api bind() {
            try {
                Class<?> type = Class.forName("com.frierenvoid.DefenseEntity");
                return new Api(type.getMethod("find", LivingEntity.class), type.getMethod("active"),
                        type.getMethod("absorb", float.class, Vec3.class));
            } catch (ReflectiveOperationException | LinkageError error) {
                FrierenMod.LOG.warn("Frieren Spells barrier API unavailable", error);
                return null;
            }
        }
    }

    public static boolean available() {
        return Compat.zoltraakAddonLoaded() && Compat.ironSpellsLoaded() && Bridge.API != null;
    }

    public static Entity find(LivingEntity caster) {
        if (!available()) return null;
        try {
            return (Entity) Bridge.API.find.invoke(null, caster);
        } catch (ReflectiveOperationException e) {
            FrierenMod.LOG.warn("Could not find the caster's barrier", e);
            return null;
        }
    }

    public static boolean active(Entity barrier) {
        if (barrier == null || barrier.isRemoved() || !available()) return false;
        try {
            return (boolean) Bridge.API.active.invoke(barrier);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** Point-blank contacts can already be inside the projected plane. Use the
     * actual capacity, impact, shatter effects and sounds of the active barrier. */
    public static boolean intercept(Entity barrier, float amount) {
        if (!active(barrier)) return false;
        try {
            return (float) Bridge.API.absorb.invoke(barrier, amount, barrier.position()) > 0;
        } catch (ReflectiveOperationException e) {
            FrierenMod.LOG.warn("Could not apply a close-range barrier contact", e);
            return false;
        }
    }
}
