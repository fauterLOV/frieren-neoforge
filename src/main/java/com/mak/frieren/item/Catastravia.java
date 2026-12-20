package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.CatastraviaFxPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Catastravia — Denken's "light of judgement" from episode 21: a wide ring of
 * golden-white four-pointed stars lights up around the caster, then every star
 * drops on the target as an arrow of light and bursts in a four-pointed flash.
 *
 * The mod keeps that as one instant, single-target barrage with splash: the
 * creature under the caster's gaze (within {@link #reach(int)} blocks, clear
 * sight) is marked; {@link #arrows(int)} = 5/6/7 stars gather around the caster
 * over {@link #CONJURE_TICKS} ticks and land one after another at ticks
 * {@link #FIRST_HIT_TICKS}, {@link #FIRST_HIT_TICKS} + {@link #STAGGER_TICKS},
 * ... Each landing blasts every creature within {@link #radius(int)} blocks of
 * the target for {@link #damage(int)} magic damage (4/5/6 per arrow, 20/30/42
 * on the marked target in all), sparing companions and pets and needing PvP
 * for players. Levels I–III add arrows, reach, damage, blast radius, mana and
 * cooldown; the FX packet carries the resolved geometry so clients draw the
 * barrage the server fired.
 *
 * Everything is resolved on the server; clients only receive the geometry.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class Catastravia {
    public static final String SPELL_ID = "frieren:catastravia";
    public static final int MAX_LEVEL = 3;
    public static final float BASE_MANA = 45F;
    public static final float MANA_PER_LEVEL = 10F;
    public static final int BASE_COOLDOWN_TICKS = 220;
    public static final int COOLDOWN_PER_LEVEL = 20;
    public static final double BASE_REACH = 18.0D;
    public static final double REACH_PER_LEVEL = 2.0D;
    public static final int BASE_ARROWS = 5;
    public static final int ARROWS_PER_LEVEL = 1;
    public static final float BASE_DAMAGE = 4.0F;
    public static final float DAMAGE_PER_LEVEL = 1.0F;
    public static final double BASE_RADIUS = 2.2D;
    public static final double RADIUS_PER_LEVEL = 0.3D;
    /** Ticks the stars gather around the caster before the first one leaves. */
    public static final int CONJURE_TICKS = 5;
    /** Ticks from the cast to the first arrow landing. */
    public static final int FIRST_HIT_TICKS = 8;
    /** Ticks between consecutive arrows landing. */
    public static final int STAGGER_TICKS = 2;
    /** The barrage fizzles if the target gets farther than reach + this from the caster. */
    public static final double SLACK = 6.0D;
    public static final float BASE_SCALE = 1.0F;
    public static final float SCALE_PER_LEVEL = 0.15F;
    public static final int FX_TICKS = 28;
    public static final double FX_RADIUS = 64.0D;

    private static final Map<UUID, Long> READY_AT = new HashMap<>();
    private static final Map<UUID, Volley> VOLLEYS = new LinkedHashMap<>();

    private static final class Volley {
        final UUID caster;
        final int targetId;
        final UUID target;
        final ResourceKey<Level> dimension;
        final double reach;
        final float damage;
        final double radius;
        final int arrows;
        final int level;
        int age;
        int landed;

        Volley(ServerPlayer caster, LivingEntity target, double reach, float damage, double radius, int arrows, int level) {
            this.caster = caster.getUUID();
            this.targetId = target.getId();
            this.target = target.getUUID();
            this.dimension = caster.level().dimension();
            this.reach = reach;
            this.damage = damage;
            this.radius = radius;
            this.arrows = arrows;
            this.level = level;
        }

        int hitAge(int arrow) {
            return FIRST_HIT_TICKS + arrow * STAGGER_TICKS;
        }
    }

    private Catastravia() {}

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public static float mana(int level) {
        return BASE_MANA + MANA_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static int cooldownTicks(int level) {
        return BASE_COOLDOWN_TICKS + COOLDOWN_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static int cooldownSeconds(int level) {
        return cooldownTicks(level) / 20;
    }

    public static double reach(int level) {
        return BASE_REACH + REACH_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static int arrows(int level) {
        return BASE_ARROWS + ARROWS_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** Magic damage of one arrow of light; armour does not stop it. */
    public static float damage(int level) {
        return BASE_DAMAGE + DAMAGE_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static float totalDamage(int level) {
        return damage(level) * arrows(level);
    }

    /** Radius of the blast each arrow leaves where it lands. */
    public static double radius(int level) {
        return BASE_RADIUS + RADIUS_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** Visual scale relative to level I: star size, arrow length and bursts. */
    public static float scale(int level) {
        return BASE_SCALE + SCALE_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static int activeVolleys() {
        return VOLLEYS.size();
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
        if (SharpWire.isHung(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.hung"), true);
            return;
        }
        ServerLevel level = caster.serverLevel();
        long now = level.getGameTime();
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.catastravia.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        double range = reach(lv);
        LivingEntity target = findTarget(caster, level, range);
        if (target == null) {
            caster.displayClientMessage(Component.translatable("frieren.catastravia.no_target"), true);
            return;
        }
        float cost = mana(lv);
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.catastravia.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(lv));
        if (hand != null) caster.swing(hand, true);

        // The ring of stars lights up around the caster's body, not in her hand.
        Vec3 center = new Vec3(caster.getX(), caster.getY() + 0.95D, caster.getZ());
        Vec3 aim = target.getBoundingBox().getCenter().add(0, target.getBbHeight() * 0.1D, 0);

        level.playSound(null, center.x, center.y, center.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.7F, 1.25F);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.45F, 1.6F);

        PacketDistributor.sendToPlayersNear(level, null, center.x, center.y, center.z, FX_RADIUS,
                new CatastraviaFxPayload(center.x, center.y, center.z, aim.x, aim.y, aim.z,
                        target.getId(), arrows(lv), FX_TICKS, (float) radius(lv), scale(lv), lv));
        VOLLEYS.put(caster.getUUID(), new Volley(caster, target, range, damage(lv), radius(lv), arrows(lv), lv));
    }

    /**
     * The nearest living creature whose hitbox the caster's gaze crosses within
     * {@code range} blocks, with clear sight. The caster, their companion and
     * pets are skipped and players need PvP enabled ({@link Reelseiden#mayCut}).
     */
    public static LivingEntity findTarget(ServerPlayer caster, ServerLevel level, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) return null;
        dir = dir.normalize();
        Vec3 end = eye.add(dir.scale(range));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(range + 1.0D),
                e -> e != caster && Reelseiden.mayCut(caster, e, level))) {
            var hit = candidate.getBoundingBox().inflate(0.25D).clip(eye, end);
            if (hit.isEmpty()) continue;
            Vec3 center = candidate.getBoundingBox().getCenter();
            if (level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                    .getType() == HitResult.Type.BLOCK) continue;
            double d = eye.distanceToSqr(hit.get());
            if (d < bestDist) {
                bestDist = d;
                best = candidate;
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    /** Server tick for every barrage in flight; public so the smoke tests can drive it directly. */
    public static void tick(MinecraftServer server) {
        if (VOLLEYS.isEmpty()) return;
        for (Volley volley : new ArrayList<>(VOLLEYS.values())) {
            if (VOLLEYS.get(volley.caster) != volley) continue;
            ServerLevel level = server.getLevel(volley.dimension);
            if (level == null) {
                VOLLEYS.remove(volley.caster);
                continue;
            }
            Entity casterEntity = level.getEntity(volley.caster);
            ServerPlayer caster = casterEntity instanceof ServerPlayer sp ? sp : null;
            Entity targetEntity = level.getEntity(volley.targetId);
            LivingEntity target = targetEntity instanceof LivingEntity living ? living : null;
            if (caster == null || !caster.isAlive() || caster.isSpectator()
                    || target == null || !target.isAlive() || target.level() != level
                    || !target.getUUID().equals(volley.target)
                    || caster.position().distanceToSqr(target.position())
                            > (volley.reach + SLACK) * (volley.reach + SLACK)) {
                VOLLEYS.remove(volley.caster);
                continue;
            }
            volley.age++;
            while (volley.landed < volley.arrows && volley.age >= volley.hitAge(volley.landed)) {
                strike(level, caster, target, volley);
                volley.landed++;
            }
            if (volley.landed >= volley.arrows) VOLLEYS.remove(volley.caster);
        }
    }

    /**
     * One arrow lands: every valid creature within {@link Volley#radius} of the
     * target's hitbox centre takes the arrow's magic damage, unless a wall
     * stands between the blast and the creature.
     */
    private static void strike(ServerLevel level, ServerPlayer caster, LivingEntity target, Volley volley) {
        Vec3 at = target.getBoundingBox().getCenter();
        AABB blast = new AABB(at, at).inflate(volley.radius, volley.radius, volley.radius);
        boolean struck = false;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, blast,
                e -> Reelseiden.mayCut(caster, e, level))) {
            AABB box = victim.getBoundingBox();
            double dx = Math.max(Math.max(box.minX - at.x, 0D), at.x - box.maxX);
            double dy = Math.max(Math.max(box.minY - at.y, 0D), at.y - box.maxY);
            double dz = Math.max(Math.max(box.minZ - at.z, 0D), at.z - box.maxZ);
            if (dx * dx + dy * dy + dz * dz > volley.radius * volley.radius) continue;
            if (victim != target
                    && level.clip(new ClipContext(at, victim.getBoundingBox().getCenter(),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getType() == HitResult.Type.BLOCK) {
                continue;
            }
            victim.invulnerableTime = 0;
            if (victim.hurt(level.damageSources().indirectMagic(caster, caster), volley.damage)) struck = true;
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BELL_BLOCK, SoundSource.PLAYERS,
                0.35F, 1.55F + 0.06F * volley.landed);
        if (struck) {
            level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    0.3F, 1.85F);
        }
        if (volley.landed == volley.arrows - 1) {
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.45F, 1.35F);
        }
    }
}
