package com.mak.frieren.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;


/** Geometry and balance for the companion's shield. */
public final class Defense {
    public enum Form { SPHERE, HEXES }
    /** Plates of the hex form. */
    public static final int PLATES = 6;
    public static final int MAX_LEVEL = 3;
    public static final int[] DURATION_TICKS = {80, 100, 120};
    public static final float[] CAPACITY = {40F, 70F, 110F};
    public static final float[] SCALE = {1.0F, 1.1F, 1.2F};
    /** Sphere radius at level I; scaled by {@link #scale(int)}. */
    public static final double BASE_RADIUS = 1.35D;
    /** How far in front of the eyes the sphere centre floats. */
    public static final double FRONT = 0.7D;
    public static final double FX_RADIUS = 64.0D;

    private Defense() {}

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public static int durationTicks(int level) {
        return DURATION_TICKS[clampLevel(level) - 1];
    }

    public static float capacity(int level) {
        return CAPACITY[clampLevel(level) - 1];
    }

    public static float scale(int level) {
        return SCALE[clampLevel(level) - 1];
    }

    public static double radius(int level) {
        return BASE_RADIUS * scale(level);
    }

    public static Vec3 center(LivingEntity caster) {
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        return caster.getEyePosition().add(dir.normalize().scale(FRONT));
    }
}
