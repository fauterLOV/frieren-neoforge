package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.effect.FrierenEffects;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.SorganeilSyncPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sorganeil — the binding spell from episode 20 (Wirbel, Übel).
 *
 * Canon: the target is completely unable to move or reach its mana while its
 * whole body (hair included) stays inside the caster's vision. The moment the
 * target leaves the frame, the line of sight breaks, or the caster looks away,
 * the spell ends. There is no ranged projectile and no saving throw: the whole
 * body has to fit inside the caster's view cone, and the caster has to keep it
 * there.
 *
 * The bind is held for up to {@link #MAX_TICKS} while the server re-checks the
 * view every tick. The target gets the {@code frieren:sorganeil} effect (speed
 * and jump zeroed, so client prediction agrees) and is anchored in place;
 * Iron's casts in progress are interrupted and new ones are cancelled.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class Sorganeil {
    public static final String SPELL_ID = "frieren:sorganeil";
    public static final float MANA = 45F;
    public static final int COOLDOWN_TICKS = 240;
    public static final int RANGE = 12;
    public static final int MAX_TICKS = 120;
    public static final int IMMUNITY_TICKS = 160;
    public static final float VIEW_HALF_ANGLE = 50F;
    public static final float VIEW_HALF_PITCH = 42F;

    private static final class Bind {
        final UUID caster;
        final UUID target;
        final ResourceKey<Level> dimension;
        final Vec3 anchor;
        int age;

        Bind(ServerPlayer caster, LivingEntity target) {
            this.caster = caster.getUUID();
            this.target = target.getUUID();
            this.dimension = caster.level().dimension();
            this.anchor = target.position();
        }
    }

    private static final Map<UUID, Bind> BY_CASTER = com.mak.frieren.spell.SpellState.track(new HashMap<>());
    private static final Map<UUID, Bind> BY_TARGET = com.mak.frieren.spell.SpellState.track(new HashMap<>());
    private static final Map<UUID, Long> READY_AT = com.mak.frieren.spell.SpellState.track(new HashMap<>());
    private static final Map<UUID, Long> IMMUNE_UNTIL = com.mak.frieren.spell.SpellState.track(new HashMap<>());

    private Sorganeil() {}

    /** True while the entity is held by someone's Sorganeil. */
    public static boolean isBound(Entity entity) {
        return entity != null && BY_TARGET.containsKey(entity.getUUID());
    }

    /** True while this caster is maintaining a bind. */
    public static boolean isCasting(Entity caster) {
        return caster != null && BY_CASTER.containsKey(caster.getUUID());
    }

    public static void cast(ServerPlayer caster, InteractionHand hand) {
        if (!caster.isAlive() || caster.isSpectator() || FrierenEvents.isDowned(caster.getUUID())) return;
        if (isBound(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        ServerLevel level = caster.serverLevel();
        long now = level.getGameTime();

        // A second press lets the target go instead of starting a new bind.
        Bind active = BY_CASTER.get(caster.getUUID());
        if (active != null) {
            release(level, active, "frieren.sorganeil.released");
            return;
        }
        if (SharpWire.isTethered(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.tethered"), true);
            return;
        }
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.cooldown",
                    String.format(java.util.Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        LivingEntity target = findTarget(caster, level);
        if (target == null) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.no_target"), true);
            return;
        }
        if (target instanceof Player player && (player.isSpectator() || player.isCreative())) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.resists"), true);
            return;
        }
        Long immune = IMMUNE_UNTIL.get(target.getUUID());
        if (immune != null && now < immune) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.resists"), true);
            return;
        }
        if (!caster.isCreative() && !com.mak.frieren.mana.FrierenMana.spend(caster, MANA)) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.no_mana", (int) MANA), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + COOLDOWN_TICKS);
        if (hand != null) caster.swing(hand, true);

        Bind bind = new Bind(caster, target);
        BY_CASTER.put(bind.caster, bind);
        BY_TARGET.put(bind.target, bind);
        hold(level, target, bind);
        // Mob effects are not synced to clients in 1.21, so the loops are driven by this marker.
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(target,
                new SorganeilSyncPayload(target.getId(), true));
        startEffects(level, target);
        caster.displayClientMessage(Component.translatable("frieren.sorganeil.bound_target",
                target.getDisplayName()), true);
        if (target instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
        }
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    /** Server tick for every active bind; public so the smoke tests can drive it directly. */
    public static void tick(MinecraftServer server) {
        if (BY_CASTER.isEmpty()) return;
        for (Bind bind : new java.util.ArrayList<>(BY_CASTER.values())) {
            // release() edits the maps, so a released bind is simply skipped later in this pass.
            if (BY_CASTER.get(bind.caster) != bind) continue;
            ServerLevel level = server.getLevel(bind.dimension);
            if (level == null) {
                BY_CASTER.remove(bind.caster);
                BY_TARGET.remove(bind.target);
                continue;
            }
            ServerPlayer caster = server.getPlayerList().getPlayer(bind.caster);
            if (caster == null && level.getEntity(bind.caster) instanceof ServerPlayer online) caster = online;
            Entity entity = level.getEntity(bind.target);
            LivingEntity target = entity instanceof LivingEntity living ? living : null;
            boolean valid = caster != null && caster.isAlive() && !caster.isSpectator() && !isBound(caster)
                    && target != null && target.isAlive() && target.level() == level
                    && ++bind.age <= MAX_TICKS
                    && fullView(caster, target, level);
            if (!valid) {
                release(level, bind, "frieren.sorganeil.broken");
                continue;
            }
            hold(level, target, bind);
            if (bind.age % 14 == 0) {
                level.playSound(null, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F, 1.5F);
            }
        }
    }

    private static LivingEntity findTarget(ServerPlayer caster, ServerLevel level) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1F);
        Vec3 end = eye.add(look.scale(RANGE));
        HitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double reach = block.getType() == HitResult.Type.BLOCK ? eye.distanceToSqr(block.getLocation()) : RANGE * RANGE;
        AABB search = caster.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(1.0);
        LivingEntity best = null;
        double bestDistance = reach;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != caster && e.isAlive() && !e.isSpectator() && !isBound(e))) {
            Vec3 hit = candidate.getBoundingBox().inflate(0.1).clip(eye, end).orElse(null);
            if (hit == null) continue;
            double distance = eye.distanceToSqr(hit);
            if (distance > bestDistance) continue;
            if (!fullView(caster, candidate, level)) continue;
            bestDistance = distance;
            best = candidate;
        }
        return best;
    }

    /**
     * The target's whole bounding box must sit inside the caster's view cone,
     * within range, with nothing solid in the way, and the caster must not be
     * blinded. Every corner is tested, so a target half out of frame breaks it.
     */
    public static boolean fullView(ServerPlayer caster, LivingEntity target, ServerLevel level) {
        if (caster.hasEffect(MobEffects.BLINDNESS) || caster.hasEffect(MobEffects.DARKNESS)) return false;
        Vec3 eye = caster.getEyePosition();
        Vec3 center = target.getBoundingBox().getCenter();
        if (eye.distanceToSqr(center) > (double) (RANGE + 0.5F) * (RANGE + 0.5F)) return false;
        AABB box = target.getBoundingBox();
        Vec3[] samples = {
                center,
                new Vec3(center.x, box.maxY - 0.05, center.z),
                new Vec3(center.x, box.minY + 0.05, center.z)
        };
        for (Vec3 sample : samples) {
            Vec3 delta = sample.subtract(eye);
            double length = delta.length();
            if (length < 0.05) continue;
            // Stop just short of the target: a ray ending on the floor it stands on
            // would count as a blocked sight line.
            Vec3 end = eye.add(delta.scale((length - 0.05) / length));
            HitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (hit.getType() == HitResult.Type.BLOCK) return false;
        }
        Vec3 look = caster.getViewVector(1F);
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();
        double tanH = Math.tan(Math.toRadians(VIEW_HALF_ANGLE));
        double tanV = Math.tan(Math.toRadians(VIEW_HALF_PITCH));
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX;
            double y = (i & 2) == 0 ? box.minY : box.maxY;
            double z = (i & 4) == 0 ? box.minZ : box.maxZ;
            Vec3 d = new Vec3(x, y, z).subtract(eye);
            double forward = d.dot(look);
            if (forward <= 0.05) return false;
            if (Math.abs(d.dot(right)) > forward * tanH) return false;
            if (Math.abs(d.dot(up)) > forward * tanV) return false;
        }
        return true;
    }

    /** Keeps the target on the spot, unable to move or cast. */
    private static void hold(ServerLevel level, LivingEntity target, Bind bind) {
        if (target instanceof ServerPlayer player) {
            if (player.position().distanceToSqr(bind.anchor) > 0.0004
                    || player.getDeltaMovement().lengthSqr() > 0.0004) {
                player.connection.teleport(bind.anchor.x, bind.anchor.y, bind.anchor.z, player.getYRot(), player.getXRot());
                // Some connection handlers (fake players) ignore teleport(); the server stays authoritative.
                if (player.position().distanceToSqr(bind.anchor) > 0.0004) {
                    player.absMoveTo(bind.anchor.x, bind.anchor.y, bind.anchor.z, player.getYRot(), player.getXRot());
                }
            }
        } else if (target.position().distanceToSqr(bind.anchor) > 0.0004) {
            target.setPos(bind.anchor.x, bind.anchor.y, bind.anchor.z);
        }
        target.setDeltaMovement(Vec3.ZERO);
        if (target instanceof Mob mob) mob.getNavigation().stop();
        if (target instanceof Player player) player.setSprinting(false);
        Compat.interruptCast(target);
        MobEffectInstance current = target.getEffect(FrierenEffects.SORGANEIL);
        if (current == null || current.getDuration() <= 2) {
            target.addEffect(new MobEffectInstance(FrierenEffects.SORGANEIL, 3, 0, false, false, true));
        }
    }

    private static void startEffects(ServerLevel level, LivingEntity target) {
        Vec3 c = target.getBoundingBox().getCenter();
        level.playSound(null, c.x, c.y, c.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.75F, 1.25F);
    }

    // The three glowing loops are drawn on the client by SorganeilVisuals while
    // the target carries the effect: a ribbon mesh on Iron's ribbon_glow texture,
    // not vanilla particles.

    private static void release(ServerLevel level, Bind bind, String key) {
        BY_CASTER.remove(bind.caster);
        BY_TARGET.remove(bind.target);
        IMMUNE_UNTIL.put(bind.target, level.getGameTime() + IMMUNITY_TICKS);
        Entity entity = level.getEntity(bind.target);
        if (entity instanceof LivingEntity living) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(living,
                    new SorganeilSyncPayload(living.getId(), false));
            if (living.getEffect(FrierenEffects.SORGANEIL) != null) living.removeEffect(FrierenEffects.SORGANEIL);
            level.playSound(null, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
                    SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.55F, 1.35F);
            if (living instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("frieren.sorganeil.freed"), true);
            }
        }
        ServerPlayer caster = level.getServer().getPlayerList().getPlayer(bind.caster);
        if (caster == null && level.getEntity(bind.caster) instanceof ServerPlayer online) caster = online;
        if (caster != null) caster.displayClientMessage(Component.translatable(key), true);
    }
}
