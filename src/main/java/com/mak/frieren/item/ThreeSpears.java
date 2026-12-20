package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.ThreeSpearsFxPayload;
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
 * Three Spears of the Goddess — Sein's holy attack spell from episode 15, where
 * golden light gathers in his hands and three long spears of light strike the
 * Chaos Flower one after another.
 *
 * The mod keeps that as one instant, single-target volley. The creature under
 * the caster's gaze (within {@link #reach(int)} blocks, clear sight) is marked;
 * three light spears leave the raised hand at once and land at ticks
 * {@link #FIRST_HIT_TICKS}, {@link #FIRST_HIT_TICKS} + {@link #STAGGER_TICKS}
 * and {@link #FIRST_HIT_TICKS} + 2 * {@link #STAGGER_TICKS}, each for
 * {@link #damagePerSpear(int)} magic damage (4/6/8 per spear, 12/18/24 in all).
 * Levels I–III lengthen the reach and the damage and thicken the spears; the FX
 * packet carries the resolved geometry so clients draw the volley the server
 * fired.
 *
 * Everything is resolved on the server; clients only receive the geometry.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class ThreeSpears {
    public static final String SPELL_ID = "frieren:three_spears";
    public static final int MAX_LEVEL = 3;
    public static final float BASE_MANA = 30F;
    public static final float MANA_PER_LEVEL = 10F;
    public static final int BASE_COOLDOWN_TICKS = 160;
    public static final int COOLDOWN_PER_LEVEL = 20;
    public static final double BASE_REACH = 20.0D;
    public static final double REACH_PER_LEVEL = 4.0D;
    public static final float BASE_DAMAGE = 4.0F;
    public static final float DAMAGE_PER_LEVEL = 2.0F;
    public static final int SPEAR_COUNT = 3;
    /** Ticks from the cast to the first spear landing. */
    public static final int FIRST_HIT_TICKS = 4;
    /** Ticks between consecutive spears landing. */
    public static final int STAGGER_TICKS = 3;
    /** The volley fizzles if the target gets farther than reach + this from the caster. */
    public static final double SLACK = 6.0D;
    public static final float BASE_SCALE = 1.0F;
    public static final float SCALE_PER_LEVEL = 0.15F;
    public static final int FX_TICKS = 26;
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
        final int level;
        int age;
        int landed;

        Volley(ServerPlayer caster, LivingEntity target, double reach, float damage, int level) {
            this.caster = caster.getUUID();
            this.targetId = target.getId();
            this.target = target.getUUID();
            this.dimension = caster.level().dimension();
            this.reach = reach;
            this.damage = damage;
            this.level = level;
        }

        int hitAge(int spear) {
            return FIRST_HIT_TICKS + spear * STAGGER_TICKS;
        }
    }

    private ThreeSpears() {}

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

    /** Magic damage of one spear; armour does not stop it. */
    public static float damagePerSpear(int level) {
        return BASE_DAMAGE + DAMAGE_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static float totalDamage(int level) {
        return damagePerSpear(level) * SPEAR_COUNT;
    }

    /** Visual scale relative to level I: spear length, thickness and bursts. */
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
            caster.displayClientMessage(Component.translatable("frieren.three_spears.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        double range = reach(lv);
        LivingEntity target = findTarget(caster, level, range);
        if (target == null) {
            caster.displayClientMessage(Component.translatable("frieren.three_spears.no_target"), true);
            return;
        }
        float cost = mana(lv);
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.three_spears.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(lv));
        if (hand != null) caster.swing(hand, true);

        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        // The spears leave from the raised hand, the way Sein's light gathers in his palm.
        Vec3 handAnchor = caster.getEyePosition().add(dir.scale(0.45D)).add(right.scale(0.32D)).subtract(0, 0.32D, 0);
        Vec3 aim = target.getBoundingBox().getCenter().add(0, target.getBbHeight() * 0.1D, 0);

        level.playSound(null, handAnchor.x, handAnchor.y, handAnchor.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.65F, 1.3F);
        level.playSound(null, handAnchor.x, handAnchor.y, handAnchor.z, SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.55F, 1.35F);

        PacketDistributor.sendToPlayersNear(level, null, handAnchor.x, handAnchor.y, handAnchor.z, FX_RADIUS,
                new ThreeSpearsFxPayload(handAnchor.x, handAnchor.y, handAnchor.z, aim.x, aim.y, aim.z,
                        target.getId(), FX_TICKS, scale(lv), lv));
        VOLLEYS.put(caster.getUUID(), new Volley(caster, target, range, damagePerSpear(lv), lv));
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

    /** Server tick for every volley in flight; public so the smoke tests can drive it directly. */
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
            LivingEntity caster = casterEntity instanceof LivingEntity living ? living : null;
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
            while (volley.landed < SPEAR_COUNT && volley.age >= volley.hitAge(volley.landed)) {
                strike(level, caster, target, volley);
                volley.landed++;
            }
            if (volley.landed >= SPEAR_COUNT) VOLLEYS.remove(volley.caster);
        }
    }

    /** One spear lands: the flash of hurt immunity is cleared so no spear is swallowed. */
    private static void strike(ServerLevel level, LivingEntity caster, LivingEntity target, Volley volley) {
        target.invulnerableTime = 0;
        if (target.hurt(level.damageSources().indirectMagic(caster, caster), volley.damage)) {
            Vec3 at = target.getBoundingBox().getCenter();
            level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.55F, 1.4F);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.4F, 1.75F);
        }
    }
}
