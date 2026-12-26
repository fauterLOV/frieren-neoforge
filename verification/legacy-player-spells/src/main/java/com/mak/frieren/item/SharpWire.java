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
import net.minecraft.world.item.ItemStack;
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
 * Canon: Draht uses mana-thread magic to cut a target. In the anime scene the
 * wire is held in his hand and Frieren is suspended from a beam; the beam is
 * part of that setup, not a lifting property that this spell should apply to
 * every creature. This implementation keeps the hand-held cutting wire and
 * treats it as a grounded tether, like a lead or fishing line.
 *
 * A creature caught in the caster's sight can still move and use its AI. While
 * the line has slack it does not affect movement; once taut it applies a
 * bounded horizontal pull toward the caster, never an upward force or a
 * position lock. The wire cuts for {@link #PULSE_DAMAGE} magic damage at cast
 * and every {@link #PULSE_TICKS} ticks after that. The caster holds the thread:
 * it starts at the casting hand and follows it every tick, and if that hand
 * lets go of the staff/scroll the wire snaps.
 *
 * Everything is resolved on the server; clients only receive the wire geometry
 * and the caster id so the thread stays in the caster's hand.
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
    /** Small amount of line movement allowed before the tether starts pulling. */
    public static final double TETHER_SLACK = 0.45D;
    /** Maximum extra velocity a taut tether adds on a single server tick. */
    public static final double MAX_TETHER_PULL = 0.20D;
    /** Maximum horizontal speed while the line is attached, preventing a long taut line from launching targets. */
    public static final double MAX_TETHER_SPEED = 0.65D;
    /** Spring strength applied for each block that the tether is stretched. */
    public static final double TETHER_STIFFNESS = 0.09D;
    /** Magic damage of one tighten pulse; armour does not stop it. */
    public static final float PULSE_DAMAGE = 2.0F;
    public static final int PULSE_TICKS = 10;
    public static final float BASE_SCALE = 1.0F;
    public static final float SCALE_PER_LEVEL = 0.15F;
    /** After the wire lets go, the target cannot be caught again for this long. */
    public static final int IMMUNITY_TICKS = 30;
    /** The wire snaps if the caster gets farther than reach + this many blocks from the victim. */
    public static final double SLACK = 6.0D;
    /** The wire catches around the upper torso/neck, as in the scene. */
    public static final double TARGET_ANCHOR_HEIGHT = 0.80D;
    public static final double FX_RADIUS = 64.0D;

    private static final class Hang {
        final UUID caster;
        final UUID target;
        final int targetId;
        final int casterId;
        final ResourceKey<Level> dimension;
        final InteractionHand handUsed;
        /** The caster's hand that holds the thread; refreshed every tick. */
        Vec3 hand;
        /** Rest length is based on the cast distance; the extra slack prevents an instant yank. */
        final double restLength;
        boolean taut;
        final double reach;
        final int level;
        final int duration;
        final float scale;
        final long born;
        int age;
        int nextPulse;
        int pulses;

        Hang(ServerPlayer caster, LivingEntity target, Vec3 hand, InteractionHand handUsed,
             double reach, int level, int duration, float scale, long born) {
            this.caster = caster.getUUID();
            this.target = target.getUUID();
            this.targetId = target.getId();
            this.casterId = caster.getId();
            this.dimension = caster.level().dimension();
            this.handUsed = handUsed;
            this.hand = hand;
            this.restLength = hand.distanceTo(target.position().add(0, target.getBbHeight() * TARGET_ANCHOR_HEIGHT, 0))
                    + TETHER_SLACK;
            this.reach = reach;
            this.level = level;
            this.duration = duration;
            this.scale = scale;
            this.born = born;
        }
    }

    private static final Map<UUID, Hang> BY_TARGET = com.mak.frieren.spell.SpellState.track(new LinkedHashMap<>());
    private static final Map<UUID, Long> READY_AT = com.mak.frieren.spell.SpellState.track(new HashMap<>());
    private static final Map<UUID, Long> IMMUNE_UNTIL = com.mak.frieren.spell.SpellState.track(new HashMap<>());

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

    /** True while the entity is caught on someone's wire. */
    public static boolean isTethered(Entity entity) {
        return entity != null && BY_TARGET.containsKey(entity.getUUID());
    }

    /** Compatibility alias retained for existing spell guards and add-ons. */
    @Deprecated
    public static boolean isHung(Entity entity) {
        return isTethered(entity);
    }

    public static int activeHangs() {
        return BY_TARGET.size();
    }

    /** The caster's casting hand: slightly forward and to the right of the eyes, as the wire leaves the grip. */
    public static Vec3 handAnchor(LivingEntity caster) {
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        return caster.getEyePosition().add(dir.scale(0.45D)).add(right.scale(0.32D)).subtract(0, 0.32D, 0);
    }

    /** The thread must stay in the hand that cast it: the staff or the wire scroll itself. */
    private static boolean holdsThread(LivingEntity caster, InteractionHand hand) {
        ItemStack held = caster.getItemInHand(hand);
        return held.is(FrierenItems.STAFF.get()) || held.is(FrierenItems.SHARP_WIRE.get());
    }

    /** Standalone item cast: level I. */
    public static void cast(ServerPlayer caster, InteractionHand hand) {
        cast(caster, hand, 1);
    }

    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel) {
        int lv = clampLevel(spellLevel);
        if (com.mak.frieren.spell.SpellGuard.refuses(caster)) return;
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
        if (!caster.isCreative() && !com.mak.frieren.mana.FrierenMana.spend(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(lv));
        if (hand != null) caster.swing(hand, true);

        // The thread leaves the caster's hand and catches the target without lifting it.
        Vec3 handAnchor = handAnchor(caster);
        InteractionHand used = hand == null ? InteractionHand.MAIN_HAND : hand;
        Hang hang = new Hang(caster, target, handAnchor, used, range, lv, durationTicks(lv), scale(lv), now);
        BY_TARGET.put(target.getUUID(), hang);
        sendStart(level, hang, target);
        updateTether(target, hang, caster);
        caster.displayClientMessage(Component.translatable("frieren.sharp_wire.bound_target",
                target.getDisplayName()), true);
        if (target instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("frieren.sharp_wire.caught"), true);
        }
        level.playSound(null, handAnchor.x, handAnchor.y, handAnchor.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 1.7F);
        level.playSound(null, handAnchor.x, handAnchor.y, handAnchor.z,
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 1.9F);
    }

    /**
     * The nearest living creature whose hitbox the caster's gaze crosses within
     * {@code range} blocks, with clear sight. The caster, their companion and
     * pets are skipped, players need PvP, and targets already caught or recently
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
                e -> e != caster && e.isAlive() && !e.isSpectator() && !isTethered(e)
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

    /**
     * A tethered target that leaves the level (chunk unload, server stop,
     * dimension change) can no longer be found by {@link #release}; drop its
     * server-side tether state here.
     */
    @SubscribeEvent
    public static void onLeaveLevel(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Hang hang = BY_TARGET.get(event.getEntity().getUUID());
        if (hang == null) return;
        BY_TARGET.remove(hang.target, hang);
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        BY_TARGET.clear();
        IMMUNE_UNTIL.clear();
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
            if (caster != null) hang.hand = handAnchor(caster);
            Entity targetEntity = level.getEntity(hang.target);
            LivingEntity target = targetEntity instanceof LivingEntity living ? living : null;
            boolean valid = caster != null && caster.isAlive() && !caster.isSpectator() && !Sorganeil.isBound(caster)
                    && holdsThread(caster, hang.handUsed)
                    && target != null && target.isAlive() && target.level() == level
                    && caster instanceof ServerPlayer serverCaster && Reelseiden.mayCut(serverCaster, target, level)
                    && ++hang.age <= hang.duration
                    && caster.position().distanceToSqr(target.position())
                            <= (hang.reach + SLACK) * (hang.reach + SLACK)
                    && lineIsClear(level, hang.hand, target);
            if (!valid) {
                boolean aliveTarget = target != null && target.isAlive();
                release(level, hang, aliveTarget && caster != null && caster.isAlive()
                        ? "frieren.sharp_wire.broken" : aliveTarget ? "frieren.sharp_wire.released" : null);
                continue;
            }
            updateTether(target, hang, caster);
            if (hang.age < hang.duration && hang.age >= hang.nextPulse) {
                hang.nextPulse += PULSE_TICKS;
                // Every tighten cuts: the pulse clears hurt immunity so a busy fight cannot swallow a cut.
                target.invulnerableTime = 0;
                // Damage normally adds knockback away from the caster. Preserve the
                // existing motion so the cut cannot fight the tether's pull.
                Vec3 motionBeforeCut = target.getDeltaMovement();
                target.setDeltaMovement(Vec3.ZERO);
                boolean cut = target.hurt(level.damageSources().indirectMagic(caster, caster), PULSE_DAMAGE);
                target.setDeltaMovement(motionBeforeCut);
                if (cut) {
                    hang.pulses++;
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

    /** Keeps the caster-side anchor live and pulls only when the line is taut. */
    private static void updateTether(LivingEntity target, Hang hang, LivingEntity caster) {
        hang.hand = handAnchor(caster);
        Vec3 anchor = target.position().add(0, target.getBbHeight() * TARGET_ANCHOR_HEIGHT, 0);
        Vec3 towardCaster = hang.hand.subtract(anchor);
        double stretch = towardCaster.length() - hang.restLength;
        Vec3 horizontal = new Vec3(towardCaster.x, 0.0D, towardCaster.z);
        boolean taut = stretch > 0.0D && horizontal.lengthSqr() > 1.0E-6D;
        if (taut) {
                double levelBonus = 0.025D * (clampLevel(hang.level) - 1);
                double pull = Math.min(MAX_TETHER_PULL + levelBonus, 0.035D + stretch * TETHER_STIFFNESS + levelBonus);
                Vec3 next = target.getDeltaMovement().add(horizontal.normalize().scale(pull));
                double horizontalSpeedSqr = next.x * next.x + next.z * next.z;
                if (horizontalSpeedSqr > MAX_TETHER_SPEED * MAX_TETHER_SPEED) {
                    double scale = MAX_TETHER_SPEED / Math.sqrt(horizontalSpeedSqr);
                    next = new Vec3(next.x * scale, next.y, next.z * scale);
                }
                target.setDeltaMovement(next);
                if (target instanceof ServerPlayer player) player.hurtMarked = true;
                if (!hang.taut && target instanceof ServerPlayer player) {
                    player.displayClientMessage(Component.translatable("frieren.sharp_wire.tugged"), true);
                }
        }
        hang.taut = taut;
        Compat.interruptCast(target);
        MobEffectInstance current = target.getEffect(FrierenEffects.SHARP_WIRE);
        if (current == null || current.getDuration() <= 2) {
            target.addEffect(new MobEffectInstance(FrierenEffects.SHARP_WIRE, 3, 0, false, false, true));
        }
    }

    /** A solid block between the hand and target cuts the physical line. */
    private static boolean lineIsClear(ServerLevel level, Vec3 hand, LivingEntity target) {
        Vec3 anchor = target.position().add(0, target.getBbHeight() * TARGET_ANCHOR_HEIGHT, 0);
        return level.clip(new ClipContext(hand, anchor, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target))
                .getType() != HitResult.Type.BLOCK;
    }

    private static void sendStart(ServerLevel level, Hang hang, LivingEntity target) {
        Vec3 anchor = target.position().add(0, target.getBbHeight() * TARGET_ANCHOR_HEIGHT, 0);
        float length = (float) hang.hand.distanceTo(anchor);
        PacketDistributor.sendToPlayersNear(level, null, target.getX(), target.getEyeY(), target.getZ(), FX_RADIUS,
                new SharpWireFxPayload(hang.targetId, hang.casterId, false,
                        hang.hand.x, hang.hand.y, hang.hand.z,
                        anchor.x, anchor.y, anchor.z,
                        hang.scale, length, hang.duration, hang.level));
    }

    private static void release(ServerLevel level, Hang hang, String key) {
        BY_TARGET.remove(hang.target, hang);
        IMMUNE_UNTIL.put(hang.target, level.getGameTime() + IMMUNITY_TICKS);
        Entity entity = level.getEntity(hang.target);
        if (entity instanceof LivingEntity living) {
            if (living.getEffect(FrierenEffects.SHARP_WIRE) != null) living.removeEffect(FrierenEffects.SHARP_WIRE);
            level.playSound(null, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
                    SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.55F, 1.5F);
            if (living instanceof ServerPlayer player && living.isAlive()) {
                player.displayClientMessage(Component.translatable("frieren.sharp_wire.freed"), true);
            }
        }
        PacketDistributor.sendToPlayersNear(level, null, entity == null ? hang.hand.x : entity.getX(),
                entity == null ? hang.hand.y : entity.getEyeY(), entity == null ? hang.hand.z : entity.getZ(),
                FX_RADIUS, SharpWireFxPayload.release(hang.targetId));
        if (key != null) {
            Entity casterEntity = level.getEntity(hang.caster);
            if (casterEntity instanceof ServerPlayer caster) {
                caster.displayClientMessage(Component.translatable(key), true);
            }
        }
    }
}
