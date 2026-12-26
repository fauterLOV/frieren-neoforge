package com.mak.frieren.item;

import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.JudradjimFxPayload;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Judradjim — Frieren's destructive lightning from episode 25.
 *
 * Canon: a wide violet fan of jagged bolts bursts out of the caster and sweeps
 * across the arena, striking several targets at once. In the anime the arcs
 * are white-pink at the core with a violet glow and crackle instead of flying
 * straight.
 *
 * The mod keeps that as one instant cast: every living creature inside a cone
 * in front of the caster (up to {@link #MAX_BOLTS}) is struck by its own bolt,
 * and short arcs jump from each struck target to up to {@link #CHAIN_PER_TARGET}
 * others nearby. Nothing is hit through walls. Everything is resolved on the
 * server; clients only receive the arc list for the visual.
 */
public final class Judradjim {
    public static final String SPELL_ID = "frieren:judradjim";
    public static final float MANA = 65F;
    public static final int COOLDOWN_TICKS = 240;
    public static final double RANGE = 10.0D;
    public static final float CONE_HALF_ANGLE = 40F;
    public static final float CONE_HALF_PITCH = 30F;
    public static final float DAMAGE = 10.0F;
    public static final float CHAIN_DAMAGE = 5.0F;
    public static final int MAX_BOLTS = 5;
    public static final double CHAIN_RADIUS = 3.5D;
    public static final int CHAIN_PER_TARGET = 2;
    public static final int CHAIN_MAX = 6;
    public static final double FX_RADIUS = 64.0D;

    private static final Map<UUID, Long> READY_AT = com.mak.frieren.spell.SpellState.track(new HashMap<>());

    private Judradjim() {}

    public static void cast(ServerPlayer caster, InteractionHand hand) {
        if (com.mak.frieren.spell.SpellGuard.refuses(caster)) return;
        ServerLevel level = caster.serverLevel();
        long now = level.getGameTime();
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.judradjim.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        if (!caster.isCreative() && !com.mak.frieren.mana.FrierenMana.spend(caster, MANA)) {
            caster.displayClientMessage(Component.translatable("frieren.judradjim.no_mana", (int) MANA), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + COOLDOWN_TICKS);
        if (hand != null) caster.swing(hand, true);

        Vec3 eye = caster.getEyePosition();
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        List<LivingEntity> targets = targetsInCone(caster, level, eye, dir);
        List<LivingEntity> primaries = targets.size() > MAX_BOLTS ? targets.subList(0, MAX_BOLTS) : targets;

        List<Float> segments = new ArrayList<>();
        Set<Integer> struck = new HashSet<>();
        for (LivingEntity target : primaries) {
            struck.add(target.getId());
            addSegment(segments, eye, target.getBoundingBox().getCenter());
        }
        double baseYaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        double basePitch = Math.toDegrees(-Math.asin(dir.y));
        if (primaries.isEmpty()) {
            // No targets: the fan still lashes the air in front of the caster.
            for (int i = 0; i < MAX_BOLTS; i++) {
                double yaw = Math.toRadians(baseYaw + (i - (MAX_BOLTS - 1) / 2.0) * 16.0);
                double pitch = Math.toRadians(basePitch - 6.0);
                Vec3 d = new Vec3(-Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
                addSegment(segments, eye, eye.add(d.scale(7.0)));
            }
        } else {
            // Like the anime, the fan is wider than the targets alone: two spill
            // arcs lash the air at the edges of the cone (visual only).
            for (double offset : new double[]{-38.0, 38.0}) {
                double yaw = Math.toRadians(baseYaw + offset);
                double pitch = Math.toRadians(basePitch - 9.0);
                Vec3 d = new Vec3(-Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
                addSegment(segments, eye, eye.add(d.scale(6.5)));
            }
        }

        level.playSound(null, caster.getX(), caster.getY() + caster.getEyeHeight() * 0.5, caster.getZ(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.85F, 1.05F);
        level.playSound(null, caster.getX(), caster.getY() + caster.getEyeHeight() * 0.5, caster.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.45F, 1.55F);

        for (LivingEntity target : primaries) {
            if (target.hurt(level.damageSources().indirectMagic(caster, caster), DAMAGE)) {
                Vec3 c = target.getBoundingBox().getCenter();
                level.playSound(null, c.x, c.y, c.z, SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.6F, 1.25F);
            }
        }

        // Short arcs from each struck target to nearby creatures that were not hit yet.
        int chains = 0;
        if (!primaries.isEmpty()) {
            List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(eye, eye).inflate(RANGE + CHAIN_RADIUS + 2.0D),
                    e -> Reelseiden.mayCut(caster, e, level));
            for (LivingEntity primary : primaries) {
                if (chains >= CHAIN_MAX) break;
                Vec3 pc = primary.getBoundingBox().getCenter();
                int perTarget = 0;
                for (LivingEntity other : nearby) {
                    if (chains >= CHAIN_MAX || perTarget >= CHAIN_PER_TARGET) break;
                    if (struck.contains(other.getId())) continue;
                    if (other.distanceToSqr(primary) > CHAIN_RADIUS * CHAIN_RADIUS) continue;
                    Vec3 end = other.getBoundingBox().getCenter();
                    // Each hop needs its own clear path, even when the primary
                    // target was visible to the caster. Blocked hops do not
                    // consume the chain budget or produce a visual segment.
                    HitResult block = level.clip(new ClipContext(pc, end, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, caster));
                    if (block.getType() == HitResult.Type.BLOCK) continue;
                    struck.add(other.getId());
                    other.hurt(level.damageSources().indirectMagic(caster, caster), CHAIN_DAMAGE);
                    addSegment(segments, pc, end);
                    chains++;
                    perTarget++;
                }
            }
        }

        float[] packed = new float[segments.size()];
        for (int i = 0; i < packed.length; i++) packed[i] = segments.get(i);
        PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getEyeY(), caster.getZ(), FX_RADIUS,
                new JudradjimFxPayload(packed));
    }

    private static void addSegment(List<Float> segments, Vec3 start, Vec3 end) {
        segments.add((float) start.x);
        segments.add((float) start.y);
        segments.add((float) start.z);
        segments.add((float) end.x);
        segments.add((float) end.y);
        segments.add((float) end.z);
    }

    /**
     * Living creatures inside the cast cone with a clear line of sight, nearest
     * first. The caster, their companion and pets are skipped; players need PvP.
     */
    public static List<LivingEntity> targetsInCone(ServerPlayer caster, ServerLevel level, Vec3 eye, Vec3 dir) {
        List<LivingEntity> hits = new ArrayList<>();
        // A sphere-like box around the caster: the cone can be as wide as the range.
        AABB search = new AABB(eye, eye).inflate(RANGE + 2.0D);
        double tanH = Math.tan(Math.toRadians(CONE_HALF_ANGLE));
        double tanV = Math.tan(Math.toRadians(CONE_HALF_PITCH));
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(dir).normalize();
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, search,
                e -> Reelseiden.mayCut(caster, e, level))) {
            Vec3 center = candidate.getBoundingBox().getCenter();
            Vec3 delta = center.subtract(eye);
            double distance = delta.length();
            if (distance > RANGE || distance < 0.05) continue;
            double forward = delta.dot(dir);
            if (forward <= 0.05) continue;
            if (Math.abs(delta.dot(right)) > forward * tanH) continue;
            if (Math.abs(delta.dot(up)) > forward * tanV) continue;
            HitResult block = level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (block.getType() == HitResult.Type.BLOCK) continue;
            hits.add(candidate);
        }
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
        return hits;
    }
}
