package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.effect.FrierenEffects;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.mana.FrierenMana;
import com.mak.frieren.network.DefenseFxPayload;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Defensive magic — the basic hexagonal barrier of the mages (ep. 3, 21).
 *
 * Canon: a translucent sphere of blue honeycomb cells forms in front of the
 * caster and holds while its mana lasts; every hit flashes the cells near the
 * impact, the cells crack as the barrier weakens, and an overpowering blow
 * shatters it and passes the excess through. In the anime Fern holds Qual's
 * Zoltraak with it, and Catastravia cracks Frieren's sphere before it breaks.
 *
 * The mod's own implementation: an instant staff-channel ward centred a short
 * way in front of the caster's eyes that follows the gaze. While it holds, any
 * damage with an attacker (melee, projectiles, spells) is absorbed up to its
 * capacity; environmental damage (fall, fire, drowning) goes through. Excess
 * damage beyond the remaining capacity breaks the ward and lands in full.
 * Levels I–III raise capacity, duration, mana and cooldown; the FX packet
 * carries the resolved geometry so clients draw the sphere the server keeps.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class Defense {
    public static final String SPELL_ID = "frieren:defense";
    /** Second id of the same spell: the barrier is cast as separate floating hexagon plates instead of a sphere. */
    public static final String HEX_SPELL_ID = "frieren:defense_hex";
    /** The two anime shapes of defensive magic: a full honeycomb sphere (ep. 21) or separate hex shields (ep. 3). */
    public enum Form { SPHERE, HEXES }
    /** Plates of the hex form. */
    public static final int PLATES = 6;
    /** Capacity of one plate of the hex form, level I–III. */
    public static final float[] PLATE_CAPACITY = {8F, 12F, 16F};
    /** Distance of the plates from the caster. */
    public static final double PLATE_RING = 1.45D;
    public static final int MAX_LEVEL = 3;
    public static final float[] MANA = {35F, 45F, 55F};
    public static final int[] COOLDOWN_TICKS = {200, 240, 280};
    public static final int[] DURATION_TICKS = {80, 100, 120};
    public static final float[] CAPACITY = {40F, 70F, 110F};
    public static final float[] SCALE = {1.0F, 1.1F, 1.2F};
    /** Sphere radius at level I; scaled by {@link #scale(int)}. */
    public static final double BASE_RADIUS = 1.35D;
    /** How far in front of the eyes the sphere centre floats. */
    public static final double FRONT = 0.7D;
    public static final double FX_RADIUS = 64.0D;

    private static final class Ward {
        final UUID caster;
        final int casterId;
        final ResourceKey<Level> dimension;
        final int level;
        final float scale;
        final int duration;
        final float maxCapacity;
        final long born;
        final Form form;
        final float[] plateCapacity = new float[PLATES];
        int plateMask = (1 << PLATES) - 1;
        float capacity;
        int age;

        Ward(ServerPlayer caster, int level, float scale, int duration, float capacity, long born, Form form) {
            this.caster = caster.getUUID();
            this.casterId = caster.getId();
            this.dimension = caster.level().dimension();
            this.level = level;
            this.scale = scale;
            this.duration = duration;
            this.maxCapacity = capacity;
            this.capacity = capacity;
            this.born = born;
            this.form = form;
        }
    }

    private static final Map<UUID, Ward> ACTIVE = new LinkedHashMap<>();
    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    private Defense() {}

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public static float mana(int level) {
        return MANA[clampLevel(level) - 1];
    }

    public static int cooldownTicks(int level) {
        return COOLDOWN_TICKS[clampLevel(level) - 1];
    }

    public static int cooldownSeconds(int level) {
        return cooldownTicks(level) / 20;
    }

    public static int durationTicks(int level) {
        return DURATION_TICKS[clampLevel(level) - 1];
    }

    public static int durationSeconds(int level) {
        return durationTicks(level) / 20;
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

    /** Capacity of one plate of the hex form. */
    public static float plateCapacity(int level) {
        return PLATE_CAPACITY[clampLevel(level) - 1];
    }

    /** Direction of plate {@code i} from the caster: a ring around the gaze, plate 0 straight ahead. */
    public static Vec3 plateDir(LivingEntity caster, int i) {
        double yaw = Math.toRadians(caster.getYRot()) + Math.PI * 2.0 * i / PLATES;
        // Minecraft yaw 0 looks toward +Z; the ring turns with the caster's gaze.
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
    }

    /** World position of plate {@code i} of a caster's hex barrier. */
    public static Vec3 platePos(LivingEntity caster, int i) {
        Vec3 dir = plateDir(caster, i);
        return caster.getEyePosition().add(0, -0.25, 0).add(dir.scale(PLATE_RING));
    }

    /** True while the entity holds a ward of its own. */
    public static boolean isActive(Entity entity) {
        return entity != null && ACTIVE.containsKey(entity.getUUID());
    }

    /** Remaining capacity of the entity's ward, or 0 when it holds none. */
    public static float remaining(Entity entity) {
        Ward ward = entity == null ? null : ACTIVE.get(entity.getUUID());
        return ward == null ? 0.0F : ward.capacity;
    }

    /** World-space centre of a caster's ward: a little in front of the eyes along the gaze. */
    public static Vec3 center(LivingEntity caster) {
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        return caster.getEyePosition().add(dir.normalize().scale(FRONT));
    }

    /** Standalone item cast: level I, sphere form. */
    public static void cast(ServerPlayer caster, InteractionHand hand) {
        cast(caster, hand, 1, Form.SPHERE);
    }

    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel) {
        cast(caster, hand, spellLevel, Form.SPHERE);
    }

    /** Casts the hex-shield form (second id {@link #HEX_SPELL_ID}). */
    public static void castHexes(ServerPlayer caster, InteractionHand hand, int spellLevel) {
        cast(caster, hand, spellLevel, Form.HEXES);
    }

    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel, Form form) {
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
        if (isActive(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.defense.active"), true);
            return;
        }
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.defense.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        float cost = mana(lv);
        if (!caster.isCreative() && !FrierenMana.spend(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.defense.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(lv));
        if (hand != null) caster.swing(hand, true);
        // Lore: a barrier is only as strong as the mana behind it — capacity follows the caster's own pool.
        Form shape = form == null ? Form.SPHERE : form;
        float manaFactor = (float) Math.max(0.5D, FrierenMana.max(caster) / FrierenMana.BASE_MAX);
        float total = (shape == Form.HEXES ? plateCapacity(lv) * PLATES : capacity(lv)) * manaFactor;
        Ward ward = new Ward(caster, lv, scale(lv), durationTicks(lv), total, now, shape);
        if (shape == Form.HEXES) {
            float each = plateCapacity(lv) * manaFactor;
            for (int i = 0; i < PLATES; i++) ward.plateCapacity[i] = each;
        }
        ACTIVE.put(caster.getUUID(), ward);
        Vec3 c = center(caster);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.45F, 1.6F);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 1.25F);
        send(level, ward, DefenseFxPayload.FLAG_START, null);
        caster.displayClientMessage(Component.translatable("frieren.defense.raised",
                String.format(Locale.ROOT, "%.0f", ward.maxCapacity)), true);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    /** Server tick: ages the wards, lets expired ones fade. Public so tests can drive it directly. */
    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        for (Ward ward : new ArrayList<>(ACTIVE.values())) {
            if (ACTIVE.get(ward.caster) != ward) continue;
            ServerLevel level = server.getLevel(ward.dimension);
            if (level == null) {
                ACTIVE.remove(ward.caster);
                continue;
            }
            Entity entity = level.getEntity(ward.caster);
            LivingEntity caster = entity instanceof LivingEntity living ? living : null;
            boolean valid = caster != null && caster.isAlive() && !caster.isSpectator() && ++ward.age <= ward.duration;
            if (!valid) {
                finish(level, ward, DefenseFxPayload.FLAG_EXPIRED, caster);
            }
        }
    }

    /**
     * The barrier soaks up any damage that has an attacker behind it (melee,
     * arrows, spells); the remaining capacity drops and the excess, if any,
     * breaks the ward and goes through.
     */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getSource().getEntity() == null) return; // fall, fire, drowning and the like pass through
        if (!(event.getEntity() instanceof ServerPlayer target)) return;
        Ward ward = ACTIVE.get(target.getUUID());
        if (ward == null) return;
        float amount = event.getAmount();
        if (amount <= 0.0F) return;
        ServerLevel level = target.serverLevel();
        if (ward.form == Form.HEXES) {
            absorbHexes(level, target, ward, event, amount);
            return;
        }
        float absorbed = Math.min(amount, ward.capacity);
        ward.capacity -= absorbed;
        float overflow = amount - absorbed;
        Vec3 hit = hitPoint(target, ward, event.getSource());
        if (overflow > 0.0F) {
            event.setAmount(overflow);
        } else {
            event.setAmount(0.0F);
            event.setCanceled(true);
        }
        if (ward.capacity <= 0.001F) {
            finish(level, ward, DefenseFxPayload.FLAG_SHATTERED, target);
        } else {
            send(level, ward, DefenseFxPayload.FLAG_HIT, hit);
            level.playSound(null, hit.x, hit.y, hit.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.7F, 1.35F);
        }
    }

    /**
     * Hex form: the hit goes to the plate facing the attacker. That plate loses
     * capacity and shatters when spent; the other plates keep holding. Once the
     * last plate breaks the barrier is gone and the excess lands.
     */
    private static void absorbHexes(ServerLevel level, ServerPlayer target, Ward ward,
                                    LivingIncomingDamageEvent event, float amount) {
        Vec3 from = event.getSource().getSourcePosition();
        if (from == null && event.getSource().getEntity() != null) from = event.getSource().getEntity().getEyePosition();
        if (from == null) from = target.getEyePosition().add(target.getViewVector(1F).scale(4.0D));
        Vec3 eye = target.getEyePosition().add(0, -0.25, 0);
        Vec3 toSource = from.subtract(eye);
        Vec3 flat = new Vec3(toSource.x, 0, toSource.z);
        if (flat.lengthSqr() < 1.0E-6) flat = target.getViewVector(1F);
        flat = flat.normalize();
        int best = -1;
        double bestDot = -Double.MAX_VALUE;
        for (int i = 0; i < PLATES; i++) {
            if ((ward.plateMask & (1 << i)) == 0) continue;
            double d = plateDir(target, i).dot(flat);
            if (d > bestDot) {
                bestDot = d;
                best = i;
            }
        }
        if (best < 0) {
            finish(level, ward, DefenseFxPayload.FLAG_SHATTERED, target);
            return;
        }
        float plateBefore = ward.plateCapacity[best];
        float absorbed = Math.min(amount, plateBefore);
        ward.plateCapacity[best] = plateBefore - absorbed;
        ward.capacity = Math.max(0.0F, ward.capacity - absorbed);
        float overflow = amount - absorbed;
        Vec3 plate = platePos(target, best);
        boolean plateBroken = ward.plateCapacity[best] <= 0.001F;
        if (plateBroken) {
            ward.plateMask &= ~(1 << best);
        }
        if (overflow > 0.0F) {
            event.setAmount(overflow);
        } else {
            event.setAmount(0.0F);
            event.setCanceled(true);
        }
        if (ward.plateMask == 0) {
            // last plate is gone: the hex barrier ends, any excess already passed through
            finish(level, ward, DefenseFxPayload.FLAG_SHATTERED, target);
        } else {
            float plateMax = Math.max(0.001F, ward.maxCapacity / PLATES);
            send(level, ward, DefenseFxPayload.FLAG_HIT, plate, best,
                    Math.max(0.0F, ward.plateCapacity[best] / plateMax));
            level.playSound(null, plate.x, plate.y, plate.z,
                    plateBroken ? SoundEvents.AMETHYST_CLUSTER_BREAK : SoundEvents.AMETHYST_BLOCK_HIT,
                    SoundSource.PLAYERS, 0.7F, plateBroken ? 1.2F : 1.35F);
        }
    }

    private static Vec3 hitPoint(LivingEntity target, Ward ward, net.minecraft.world.damagesource.DamageSource source) {
        Vec3 c = center(target);
        Vec3 from = source.getSourcePosition();
        if (from == null && source.getEntity() != null) from = source.getEntity().getEyePosition();
        if (from == null) from = target.getEyePosition().add(target.getViewVector(1F).scale(4.0D));
        Vec3 dir = from.subtract(c);
        if (dir.lengthSqr() < 1.0E-6) dir = target.getViewVector(1F);
        return c.add(dir.normalize().scale(radius(ward.level)));
    }

    private static void finish(ServerLevel level, Ward ward, int flag, LivingEntity caster) {
        if (!ACTIVE.remove(ward.caster, ward)) return;
        Vec3 c = caster != null ? center(caster) : new Vec3(ward.casterId, 0, 0);
        send(level, ward, flag, caster != null ? c : null);
        if (flag == DefenseFxPayload.FLAG_SHATTERED) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.9F, 1.1F);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.55F, 1.5F);
            if (caster instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("frieren.defense.broken"), true);
            }
        } else {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F, 0.8F);
            if (caster instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("frieren.defense.faded"), true);
            }
        }
    }

    private static void send(ServerLevel level, Ward ward, int flag, Vec3 hit) {
        send(level, ward, flag, hit, -1, -1F);
    }

    private static void send(ServerLevel level, Ward ward, int flag, Vec3 hit, int hitPlate, float plateRatio) {
        Entity entity = level.getEntity(ward.caster);
        Vec3 at = entity instanceof LivingEntity living ? center(living)
                : new Vec3(entity != null ? entity.getX() : 0, entity != null ? entity.getEyeY() : 0, entity != null ? entity.getZ() : 0);
        float ratio = ward.maxCapacity <= 0.0F ? 0.0F : Math.max(0.0F, ward.capacity / ward.maxCapacity);
        if (ward.form == Form.HEXES) {
            ratio = Math.max(0.0F, ward.capacity / Math.max(0.001F, ward.maxCapacity));
        }
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, FX_RADIUS,
                new DefenseFxPayload(ward.casterId, flag, at.x, at.y, at.z, (float) radius(ward.level), ratio,
                        ward.duration, ward.level,
                        hit == null ? Double.NaN : hit.x, hit == null ? Double.NaN : hit.y, hit == null ? Double.NaN : hit.z,
                        ward.form.ordinal(), ward.plateMask, hitPlate, plateRatio));
    }

    /** Lets the smoke tests (and admins) drop a caster's cooldown so both forms can be shown in one run. */
    public static void clearCooldown(ServerPlayer caster) {
        READY_AT.remove(caster.getUUID());
    }
}
