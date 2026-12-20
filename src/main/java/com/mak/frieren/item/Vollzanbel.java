package com.mak.frieren.item;

import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.VollzanbelFxPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Vollzanbel — Frieren's hellfire from episodes 25–26.
 *
 * Canon: a torrent of crimson-red flame shot through with dark indigo, almost
 * black hearts and pale pink-lavender rims. In the anime the clone's spell
 * starts as a bright white-pink orb at the caster and immediately becomes a
 * wide forward torrent that engulfs the hall, then breaks into red wisps.
 *
 * The mod keeps that as one instant cast: every living creature inside a cone
 * in front of the caster (up to {@link #MAX_TARGETS}) is scorched and set on
 * fire. Nothing is hit through walls. The spell has five levels that scale its
 * whole footprint: reach, cone half-angles (the radius at the end of the
 * torrent), damage, burn time and mana. The FX packet carries the actual reach,
 * cone slopes and scale factor, so clients draw exactly the cone the server
 * resolved instead of a fixed-size effect.
 */
public final class Vollzanbel {
    public static final String SPELL_ID = "frieren:vollzanbel";
    public static final int MAX_LEVEL = 5;
    public static final float BASE_MANA = 80F;
    public static final float MANA_PER_LEVEL = 10F;
    public static final int COOLDOWN_TICKS = 440;
    public static final double BASE_REACH = 9.0D;
    public static final double REACH_PER_LEVEL = 1.2D;
    public static final float BASE_HALF_ANGLE = 30F;
    public static final float HALF_ANGLE_PER_LEVEL = 2.5F;
    public static final float BASE_HALF_PITCH = 22F;
    public static final float HALF_PITCH_PER_LEVEL = 2F;
    public static final float BASE_DAMAGE = 12.0F;
    public static final float DAMAGE_PER_LEVEL = 2.0F;
    /** Burn time is 4 + level seconds, so 5 s at level I up to 9 s at level V. */
    public static final int BASE_BURN_SECONDS = 4;
    public static final int MAX_TARGETS = 10;
    public static final double FX_RADIUS = 64.0D;

    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    private Vollzanbel() {}

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public static float mana(int level) {
        return BASE_MANA + MANA_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static double reach(int level) {
        return BASE_REACH + REACH_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** Horizontal half-angle of the cone in degrees. */
    public static float halfAngle(int level) {
        return BASE_HALF_ANGLE + HALF_ANGLE_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** Vertical half-angle of the cone in degrees. */
    public static float halfPitch(int level) {
        return BASE_HALF_PITCH + HALF_PITCH_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** Radius of the torrent (half-width) at the far end of the cone, in blocks. */
    public static double spreadH(int level) {
        return reach(level) * Math.tan(Math.toRadians(halfAngle(level)));
    }

    /** Half-height of the torrent at the far end of the cone, in blocks. */
    public static double spreadV(int level) {
        return reach(level) * Math.tan(Math.toRadians(halfPitch(level)));
    }

    public static float damage(int level) {
        return BASE_DAMAGE + DAMAGE_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static int burnSeconds(int level) {
        return BASE_BURN_SECONDS + clampLevel(level);
    }

    /** Visual scale relative to level I: used for every size the client draws. */
    public static float scale(int level) {
        return (float) (reach(level) / BASE_REACH);
    }

    public static int cooldownTicks(int level) {
        return COOLDOWN_TICKS;
    }

    public static int cooldownSeconds(int level) {
        return COOLDOWN_TICKS / 20;
    }

    /** Standalone item cast: level I. */
    public static void cast(ServerPlayer caster, InteractionHand hand) {
        cast(caster, hand, 1);
    }

    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel) {
        int lv = clampLevel(spellLevel);
        if (!caster.isAlive() || caster.isSpectator() || FrierenEvents.isDowned(caster.getUUID())) return;
        if (Sorganeil.isBound(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        ServerLevel world = caster.serverLevel();
        long now = world.getGameTime();
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.vollzanbel.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        float cost = mana(lv);
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.vollzanbel.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + COOLDOWN_TICKS);
        if (hand != null) caster.swing(hand, true);

        Vec3 eye = caster.getEyePosition();
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        double maxReach = reach(lv);
        float halfAngleDeg = halfAngle(lv);
        float halfPitchDeg = halfPitch(lv);
        List<LivingEntity> targets = targetsInCone(caster, world, eye, dir, maxReach, halfAngleDeg, halfPitchDeg);

        // The payload carries the resolved cone itself — origin, direction, reach,
        // both cone slopes and the scale factor — so the client's torrent matches
        // the area the server actually covered.
        float[] data = new float[VollzanbelFxPayload.HEADER + targets.size() * 3];
        data[0] = (float) eye.x;
        data[1] = (float) eye.y;
        data[2] = (float) eye.z;
        data[3] = (float) dir.x;
        data[4] = (float) dir.y;
        data[5] = (float) dir.z;
        data[6] = (float) maxReach;
        data[7] = (float) Math.tan(Math.toRadians(halfAngleDeg));
        data[8] = (float) Math.tan(Math.toRadians(halfPitchDeg));
        data[9] = scale(lv);
        data[10] = targets.size();
        for (int i = 0; i < targets.size(); i++) {
            Vec3 center = targets.get(i).getBoundingBox().getCenter();
            data[11 + i * 3] = (float) center.x;
            data[12 + i * 3] = (float) center.y;
            data[13 + i * 3] = (float) center.z;
        }

        double sx = caster.getX();
        double sy = caster.getY() + caster.getEyeHeight() * 0.5;
        double sz = caster.getZ();
        world.playSound(null, sx, sy, sz, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.9F, 0.65F);
        world.playSound(null, sx, sy, sz, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0F, 0.7F);

        float hurt = damage(lv);
        int burn = burnSeconds(lv);
        for (LivingEntity target : targets) {
            if (target.hurt(world.damageSources().indirectMagic(caster, caster), hurt)) {
                if (target.isAlive()) target.igniteForSeconds(burn);
                Vec3 c = target.getBoundingBox().getCenter();
                world.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 0.8F);
            }
        }

        PacketDistributor.sendToPlayersNear(world, null, caster.getX(), caster.getEyeY(), caster.getZ(), FX_RADIUS,
                new VollzanbelFxPayload(data));
    }

    /**
     * Living creatures inside the cast cone with a clear line of sight, nearest
     * first. The caster, their companion and pets are skipped; players need PvP.
     */
    public static List<LivingEntity> targetsInCone(ServerPlayer caster, ServerLevel world, Vec3 eye, Vec3 dir,
                                                   double reach, float halfAngleDeg, float halfPitchDeg) {
        List<LivingEntity> hits = new ArrayList<>();
        AABB search = new AABB(eye, eye).inflate(reach + 2.0D);
        double tanH = Math.tan(Math.toRadians(halfAngleDeg));
        double tanV = Math.tan(Math.toRadians(halfPitchDeg));
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(dir).normalize();
        for (LivingEntity candidate : world.getEntitiesOfClass(LivingEntity.class, search,
                e -> Reelseiden.mayCut(caster, e, world))) {
            Vec3 center = candidate.getBoundingBox().getCenter();
            Vec3 delta = center.subtract(eye);
            double distance = delta.length();
            if (distance > reach || distance < 0.05) continue;
            double forward = delta.dot(dir);
            if (forward <= 0.05) continue;
            if (Math.abs(delta.dot(right)) > forward * tanH) continue;
            if (Math.abs(delta.dot(up)) > forward * tanV) continue;
            HitResult block = world.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (block.getType() == HitResult.Type.BLOCK) continue;
            hits.add(candidate);
        }
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
        if (hits.size() > MAX_TARGETS) hits = new ArrayList<>(hits.subList(0, MAX_TARGETS));
        return hits;
    }
}
