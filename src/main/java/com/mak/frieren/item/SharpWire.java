package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.effect.FrierenEffects;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.SharpWireFxPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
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
 * Sharp Wire — Draht's razor wire from episode 8.
 *
 * Canon: a thin, taut magical thread snaps out from the caster's raised hand,
 * wraps the victim and hoists them off the ground, hanging them from a hook
 * above (in the frame, Frieren dangling from a ceiling beam by a violet wire
 * around her neck). The thread is razor sharp: every time it tightens, it cuts.
 *
 * The mod keeps that as one instant, single-target control spell. The creature
 * under the caster's gaze (within {@link #reach(int)} blocks, clear sight) is
 * yanked up by {@link #lift(int)} blocks and held there for
 * {@link #durationTicks(int)} ticks, unable to move, jump or cast, while the
 * wire cuts it for {@link #PULSE_DAMAGE} magic damage at the cast and every
 * {@link #PULSE_TICKS} ticks after that. Levels I–III widen the reach, lengthen
 * the hold, raise the lift, add pulses and thicken the wire; the FX packet
 * carries the resolved geometry so clients draw the wire the server hung.
 *
 * Everything is resolved on the server; clients only receive the wire geometry.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class SharpWire {
    public static final String SPELL_ID = "frieren:sharp_wire";
    public static final int MAX_LEVEL = 3;
    public static final float BASE_MANA = 35F;
    public static final float MANA_PER_LEVEL = 10F;
    public static final int BASE_COOLDOWN_TICKS = 240;
    public static final int COOLDOWN_PER_LEVEL = 40;
    public static final double BASE_REACH = 10.0D;
    public static final double REACH_PER_LEVEL = 2.0D;
    public static final int BASE_DURATION_TICKS = 60;
    public static final int DURATION_PER_LEVEL = 20;
    public static final double BASE_LIFT = 1.0D;
    public static final double LIFT_PER_LEVEL = 0.2D;
    /** Magic damage of one tighten pulse; armour does not stop it. */
    public static final float PULSE_DAMAGE = 2.0F;
    public static final int PULSE_TICKS = 10;
    public static final float BASE_SCALE = 1.0F;
    public static final float SCALE_PER_LEVEL = 0.15F;
    /** After the wire lets go, the target cannot be hung again for this long. */
    public static final int IMMUNITY_TICKS = 30;
    /** The wire snaps if the caster gets farther than reach + this many blocks from the victim. */
    public static final double SLACK = 6.0D;
    /** How far above the victim's head the wire is anchored (the "beam hook"). */
    public static final double ANCHOR_ABOVE = 0.9D;
    public static final double FX_RADIUS = 64.0D;

    private static final class Hang {
        final UUID caster;
        final UUID target;
        final int targetId;
        final ResourceKey<Level> dimension;
        final Vec3 hand;
        final Vec3 hangPos;
        final Vec3 top;
        final double lift;
        final double reach;
        final int level;
        final int duration;
        final float scale;
        final long born;
        boolean changedAi;
        boolean wasNoAi;
        int age;
        int nextPulse;
        int pulses;

        Hang(ServerPlayer caster, LivingEntity target, Vec3 hand, Vec3 hangPos, Vec3 top,
             double lift, double reach, int level, int duration, float scale, long born) {
            this.caster = caster.getUUID();
            this.target = target.getUUID();
            this.targetId = target.getId();
            this.dimension = caster.level().dimension();
            this.hand = hand;
            this.hangPos = hangPos;
            this.top = top;
            this.lift = lift;
            this.reach = reach;
            this.level = level;
            this.duration = duration;
            this.scale = scale;
            this.born = born;
        }
    }

    private static final Map<UUID, Hang> BY_TARGET = new LinkedHashMap<>();
    private static final Map<UUID, Long> READY_AT = new HashMap<>();
    private static final Map<UUID, Long> IMMUNE_UNTIL = new HashMap<>();

    private SharpWire() {}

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

    public static int durationTicks(int level) {
        return BASE_DURATION_TICKS + DURATION_PER_LEVEL * (clampLevel(level) - 1);
    }

    public static int durationSeconds(int level) {
        return durationTicks(level) / 20;
    }

    public static double lift(int level) {
        return BASE_LIFT + LIFT_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** Pulses per cast: the first cut plus one every {@link #PULSE_TICKS} ticks while the hold lasts. */
    public static int pulses(int level) {
        int duration = durationTicks(level);
        return 1 + (duration - 1) / PULSE_TICKS;
    }

    public static float totalDamage(int level) {
        return PULSE_DAMAGE * pulses(level);
    }

    /** Visual scale relative to level I: wire thickness, coil radius and glints. */
    public static float scale(int level) {
        return BASE_SCALE + SCALE_PER_LEVEL * (clampLevel(level) - 1);
    }

    /** True while the entity is hung on someone's wire. */
    public static boolean isHung(Entity entity) {
        return entity != null && BY_TARGET.containsKey(entity.getUUID());
    }

    public static int activeHangs() {
        return BY_TARGET.size();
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
        if (isHung(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.hung"), true);
            return;
        }
        ServerLevel level = caster.serverLevel();
        long now = level.getGameTime();
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        double range = reach(lv);
        LivingEntity target = findTarget(caster, level, range);
        if (target == null) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.no_target"), true);
            return;
        }
        Long immune = IMMUNE_UNTIL.get(target.getUUID());
        if (immune != null && now < immune) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.resists"), true);
            return;
        }
        float cost = mana(lv);
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(lv));
        if (hand != null) caster.swing(hand, true);

        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        // The wire leaves the raised right hand, as in the frame.
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 handAnchor = caster.getEyePosition().add(dir.scale(0.45D)).add(right.scale(0.32D)).subtract(0, 0.32D, 0);

        // Lift the victim off the ground; lower the lift if a ceiling is in the way.
        double wanted = lift(lv);
        double used = 0.0D;
        for (double candidate : new double[]{wanted, wanted * 0.5D, 0.0D}) {
            if (level.noCollision(target, target.getBoundingBox().move(0, candidate, 0))) {
                used = candidate;
                break;
            }
        }
        Vec3 hangPos = target.position().add(0, used, 0);
        Vec3 top = hangPos.add(0, target.getBbHeight() + ANCHOR_ABOVE, 0);

        Hang hang = new Hang(caster, target, handAnchor, hangPos, top, used, range, lv, durationTicks(lv), scale(lv), now);
        if (target instanceof Mob mob) {
            hang.wasNoAi = mob.isNoAi();
            mob.setNoAi(true);
            hang.changedAi = true;
            mob.getNavigation().stop();
        }
        BY_TARGET.put(target.getUUID(), hang);
        sendStart(level, hang, target);
        hold(level, target, hang);
        caster.displayClientMessage(Component.translatable("frieren.sharp_wire.bound_target",
                target.getDisplayName()), true);
        if (target instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("frieren.sharp_wire.hung"), true);
        }
        level.playSound(null, handAnchor.x, handAnchor.y, handAnchor.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 1.7F);
        level.playSound(null, handAnchor.x, handAnchor.y, handAnchor.z,
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 1.9F);
    }

    /**
     * The nearest living creature whose hitbox the caster's gaze crosses within
     * {@code range} blocks, with clear sight. The caster, their companion and
     * pets are skipped, players need PvP, and targets already hung or recently
     * freed are ignored.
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
                e -> e != caster && e.isAlive() && !e.isSpectator() && !isHung(e)
                        && Reelseiden.mayCut(caster, e, level))) {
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

    /** Server tick for every active wire; public so the smoke tests can drive it directly. */
    public static void tick(MinecraftServer server) {
        if (BY_TARGET.isEmpty()) return;
        for (Hang hang : new ArrayList<>(BY_TARGET.values())) {
            // release() edits the map, so a released wire is simply skipped later in this pass.
            if (BY_TARGET.get(hang.target) != hang) continue;
            ServerLevel level = server.getLevel(hang.dimension);
            if (level == null) {
                BY_TARGET.remove(hang.target);
                continue;
            }
            Entity casterEntity = level.getEntity(hang.caster);
            LivingEntity caster = casterEntity instanceof LivingEntity living ? living : null;
            Entity targetEntity = level.getEntity(hang.target);
            LivingEntity target = targetEntity instanceof LivingEntity living ? living : null;
            boolean valid = caster != null && caster.isAlive() && !caster.isSpectator() && !Sorganeil.isBound(caster)
                    && target != null && target.isAlive() && target.level() == level
                    && ++hang.age <= hang.duration
                    && caster.position().distanceToSqr(target.position())
                            <= (hang.reach + SLACK) * (hang.reach + SLACK);
            if (!valid) {
                boolean aliveTarget = target != null && target.isAlive();
                release(level, hang, aliveTarget && caster != null && caster.isAlive()
                        ? "frieren.sharp_wire.broken" : aliveTarget ? "frieren.sharp_wire.released" : null);
                continue;
            }
            hold(level, target, hang);
            if (hang.age < hang.duration && hang.age >= hang.nextPulse) {
                hang.nextPulse += PULSE_TICKS;
                // Every tighten cuts: the pulse clears hurt immunity so a busy fight cannot swallow a cut.
                target.invulnerableTime = 0;
                if (target.hurt(level.damageSources().indirectMagic(caster, caster), PULSE_DAMAGE)) {
                    hang.pulses++;
                    // The wire holds the victim in place: no knockback from the cut.
                    target.setDeltaMovement(Vec3.ZERO);
                    if (target instanceof ServerPlayer hurtPlayer) hurtPlayer.hurtMarked = true;
                    Vec3 neck = target.position().add(0, target.getBbHeight() * 0.8D, 0);
                    level.playSound(null, neck.x, neck.y, neck.z,
                            SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.55F, 1.55F);
                    if (!target.isAlive()) {
                        release(level, hang, null);
                    }
                }
            }
        }
    }

    /** Keeps the victim at the hang point, unable to move, jump or cast. */
    private static void hold(ServerLevel level, LivingEntity target, Hang hang) {
        if (target instanceof ServerPlayer player) {
            if (player.position().distanceToSqr(hang.hangPos) > 0.0004
                    || player.getDeltaMovement().lengthSqr() > 0.0004) {
                player.connection.teleport(hang.hangPos.x, hang.hangPos.y, hang.hangPos.z,
                        player.getYRot(), player.getXRot());
                // Some connection handlers (fake players) ignore teleport(); the server stays authoritative.
                if (player.position().distanceToSqr(hang.hangPos) > 0.0004) {
                    player.absMoveTo(hang.hangPos.x, hang.hangPos.y, hang.hangPos.z,
                            player.getYRot(), player.getXRot());
                }
            }
        } else if (target.position().distanceToSqr(hang.hangPos) > 0.0004) {
            target.setPos(hang.hangPos.x, hang.hangPos.y, hang.hangPos.z);
        }
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0F;
        if (target instanceof Mob mob) mob.getNavigation().stop();
        if (target instanceof Player player) player.setSprinting(false);
        Compat.interruptCast(target);
        MobEffectInstance current = target.getEffect(FrierenEffects.SHARP_WIRE);
        if (current == null || current.getDuration() <= 2) {
            target.addEffect(new MobEffectInstance(FrierenEffects.SHARP_WIRE, 3, 0, false, false, true));
        }
    }

    private static void sendStart(ServerLevel level, Hang hang, LivingEntity target) {
        float length = (float) hang.hand.distanceTo(hang.top);
        PacketDistributor.sendToPlayersNear(level, null, target.getX(), target.getEyeY(), target.getZ(), FX_RADIUS,
                new SharpWireFxPayload(hang.targetId, false,
                        hang.hand.x, hang.hand.y, hang.hand.z,
                        hang.top.x, hang.top.y, hang.top.z,
                        (float) hang.lift, hang.scale, length, hang.duration, hang.level));
    }

    private static void release(ServerLevel level, Hang hang, String key) {
        BY_TARGET.remove(hang.target, hang);
        IMMUNE_UNTIL.put(hang.target, level.getGameTime() + IMMUNITY_TICKS);
        Entity entity = level.getEntity(hang.target);
        if (entity instanceof LivingEntity living) {
            if (living.getEffect(FrierenEffects.SHARP_WIRE) != null) living.removeEffect(FrierenEffects.SHARP_WIRE);
            if (hang.changedAi && living instanceof Mob mob) mob.setNoAi(hang.wasNoAi);
            living.setDeltaMovement(Vec3.ZERO);
            living.fallDistance = 0.0F;
            level.playSound(null, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
                    SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.55F, 1.5F);
            if (living instanceof ServerPlayer player && living.isAlive()) {
                player.displayClientMessage(Component.translatable("frieren.sharp_wire.freed"), true);
            }
        }
        PacketDistributor.sendToPlayersNear(level, null, hang.hangPos.x, hang.hangPos.y, hang.hangPos.z,
                FX_RADIUS, SharpWireFxPayload.release(hang.targetId));
        if (key != null) {
            Entity casterEntity = level.getEntity(hang.caster);
            if (casterEntity instanceof ServerPlayer caster) {
                caster.displayClientMessage(Component.translatable(key), true);
            }
        }
    }
}
