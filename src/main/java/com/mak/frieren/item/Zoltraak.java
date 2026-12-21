package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.mana.FrierenMana;
import com.mak.frieren.network.ZoltraakFxPayload;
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
 * Zoltraak — the "killing magic" (ep. 3 and beyond), in both its forms.
 *
 * Canon: Qual's original dark Zoltraak was a fast beam that pierced any
 * defence; humanity studied it and turned it into the white Zoltraak every
 * mage now knows — plain, fast and deadly. Frieren and Fern cast it through
 * the staff with several rune circles at once, each circle loosing its own
 * beam. The mod's own version follows that: every cast lights a fan of circles
 * in front of the caster and each circle fires a beam, slightly staggered.
 * Beams are curved ribbons whose width and scale follow the circle size (the
 * anime look), while damage stays a fair hitscan: each beam hits the target
 * in sight for magic damage that ignores armour. Levels I–III add circles,
 * reach, damage and circle scale; the black version is Qual's palette.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class Zoltraak {
    public static final String SPELL_ID = "frieren:zoltraak";
    public static final String BLACK_SPELL_ID = "frieren:black_zoltraak";
    public static final int MAX_LEVEL = 3;
    /**
     * How the spell is cast, following the anime: a single circle and beam
     * ({@link #SINGLE}), Frieren's rapid-fire fan of several circles at once
     * ({@link #RAPID}, the default) or the heavy great Zoltraak with one big
     * circle and a wide beam ({@link #GREAT}).
     */
    public enum Mode { SINGLE, RAPID, GREAT }
    /** Per-player cast method chosen with {@code /frieren zoltraak single|rapid|great}. */
    private static final Map<UUID, Mode> MODES = new HashMap<>();
    public static Mode mode(ServerPlayer player) {
        return player == null ? Mode.RAPID : MODES.getOrDefault(player.getUUID(), Mode.RAPID);
    }
    public static Mode setMode(ServerPlayer player, Mode mode) {
        if (player != null && mode != null) MODES.put(player.getUUID(), mode);
        return mode(player);
    }
    /** Mana per level for each cast method. */
    public static final float[][] MODE_MANA = {{15F, 20F, 25F}, {25F, 35F, 45F}, {45F, 55F, 65F}};
    public static final int[][] MODE_COOLDOWN = {{60, 70, 80}, {120, 140, 160}, {240, 260, 280}};
    public static final double[][] MODE_REACH = {{20, 22, 24}, {20, 22, 24}, {24, 26, 28}};
    public static final int[][] MODE_BEAMS = {{1, 1, 1}, {3, 4, 5}, {1, 1, 1}};
    public static final float[][] MODE_DAMAGE = {{8F, 10F, 12F}, {4F, 5F, 6F}, {16F, 22F, 28F}};
    public static final float[][] MODE_SCALE = {{1.0F, 1.1F, 1.2F}, {1.0F, 1.15F, 1.3F}, {1.8F, 2.0F, 2.2F}};
    public static final float BASE_MANA = 25F;
    public static final float MANA_PER_LEVEL = 10F;
    public static final int BASE_COOLDOWN_TICKS = 120;
    public static final int COOLDOWN_PER_LEVEL = 20;
    public static final double BASE_REACH = 20.0D;
    public static final double REACH_PER_LEVEL = 2.0D;
    public static final int BASE_BEAMS = 3;
    public static final int BEAMS_PER_LEVEL = 1;
    public static final float BASE_DAMAGE = 4.0F;
    public static final float DAMAGE_PER_LEVEL = 1.0F;
    public static final float BASE_SCALE = 1.0F;
    public static final float SCALE_PER_LEVEL = 0.15F;
    /** The first circle fires after this many ticks; each next one is staggered by {@link #STAGGER_TICKS}. */
    public static final int FIRST_BEAM_TICK = 4;
    public static final int STAGGER_TICKS = 2;
    public static final int BEAM_FX_TICKS = 8;
    public static final int FX_TICKS = 26;
    /** How far in front of the eyes the circle fan floats. */
    public static final double FAN_FRONT = 1.5D;
    /** Lateral spacing between neighbouring circles. */
    public static final double FAN_SPACING = 0.62D;
    public static final double SLACK = 6.0D;
    public static final double FX_RADIUS = 64.0D;

    private static final class Volley {
        final UUID caster;
        final UUID target;
        final int targetId;
        final ResourceKey<Level> dimension;
        final double reach;
        final float damage;
        final int beams;
        final int level;
        final boolean dark;
        final Mode mode;
        final long born;
        int age;
        int fired;

        Volley(ServerPlayer caster, LivingEntity target, double reach, float damage, int beams, int level, boolean dark, Mode mode, long born) {
            this.caster = caster.getUUID();
            this.target = target.getUUID();
            this.targetId = target.getId();
            this.dimension = caster.level().dimension();
            this.reach = reach;
            this.damage = damage;
            this.beams = beams;
            this.level = level;
            this.dark = dark;
            this.mode = mode;
            this.born = born;
        }

        int fireAge(int index) {
            return FIRST_BEAM_TICK + index * stagger(mode);
        }
    }

    private static final Map<UUID, Volley> VOLLEYS = new LinkedHashMap<>();
    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    private Zoltraak() {}

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    /** Stagger between circles: rapid fire fires every 2 ticks, single and great fire at once. */
    public static int stagger(Mode mode) {
        return mode == Mode.RAPID ? STAGGER_TICKS : 0;
    }

    public static float mana(Mode mode, int level) {
        return MODE_MANA[(mode == null ? Mode.RAPID : mode).ordinal()][clampLevel(level) - 1];
    }

    public static int cooldownTicks(Mode mode, int level) {
        return MODE_COOLDOWN[(mode == null ? Mode.RAPID : mode).ordinal()][clampLevel(level) - 1];
    }

    public static int cooldownSeconds(Mode mode, int level) {
        return cooldownTicks(mode, level) / 20;
    }

    public static double reach(Mode mode, int level) {
        return MODE_REACH[(mode == null ? Mode.RAPID : mode).ordinal()][clampLevel(level) - 1];
    }

    public static int beams(Mode mode, int level) {
        return MODE_BEAMS[(mode == null ? Mode.RAPID : mode).ordinal()][clampLevel(level) - 1];
    }

    public static float damage(Mode mode, int level) {
        return MODE_DAMAGE[(mode == null ? Mode.RAPID : mode).ordinal()][clampLevel(level) - 1];
    }

    public static float totalDamage(Mode mode, int level) {
        return beams(mode, level) * damage(mode, level);
    }

    public static float scale(Mode mode, int level) {
        return MODE_SCALE[(mode == null ? Mode.RAPID : mode).ordinal()][clampLevel(level) - 1];
    }

    public static int fxTicks(Mode mode) {
        return mode == Mode.GREAT ? 34 : FX_TICKS;
    }

    // RAPID defaults kept for existing call sites and scrolls.
    public static float mana(int level) { return mana(Mode.RAPID, level); }
    public static int cooldownTicks(int level) { return cooldownTicks(Mode.RAPID, level); }
    public static int cooldownSeconds(int level) { return cooldownSeconds(Mode.RAPID, level); }
    public static double reach(int level) { return reach(Mode.RAPID, level); }
    public static int beams(int level) { return beams(Mode.RAPID, level); }
    public static float damage(int level) { return damage(Mode.RAPID, level); }
    public static float totalDamage(int level) { return totalDamage(Mode.RAPID, level); }
    public static float scale(int level) { return scale(Mode.RAPID, level); }

    public static int activeVolleys() {
        return VOLLEYS.size();
    }

    /** Center of the circle fan in front of the caster's gaze. */
    public static Vec3 fanBase(LivingEntity caster) {
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        return caster.getEyePosition().add(dir.scale(FAN_FRONT)).subtract(0, 0.12D, 0);
    }

    /** Standalone white scroll cast: level I, rapid fan. */
    public static void cast(ServerPlayer caster, InteractionHand hand) {
        cast(caster, hand, 1, false, Mode.RAPID);
    }

    /** Staff slot cast of the white Zoltraak in the player's chosen cast method. */
    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel) {
        cast(caster, hand, spellLevel, false, mode(caster));
    }

    /** Staff slot cast of Qual's black Zoltraak in the player's chosen cast method. */
    public static void castBlack(ServerPlayer caster, InteractionHand hand, int spellLevel) {
        cast(caster, hand, spellLevel, true, mode(caster));
    }

    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel, boolean dark) {
        cast(caster, hand, spellLevel, dark, Mode.RAPID);
    }

    public static void cast(ServerPlayer caster, InteractionHand hand, int spellLevel, boolean dark, Mode castMode) {
        int lv = clampLevel(spellLevel);
        Mode md = castMode == null ? Mode.RAPID : castMode;
        String prefix = dark ? "frieren.black_zoltraak" : "frieren.zoltraak";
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
            caster.displayClientMessage(Component.translatable(prefix + ".cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        double range = reach(md, lv);
        LivingEntity target = findTarget(caster, level, range);
        if (target == null) {
            caster.displayClientMessage(Component.translatable(prefix + ".no_target"), true);
            return;
        }
        float cost = mana(md, lv);
        if (!caster.isCreative() && !FrierenMana.spend(caster, cost)) {
            caster.displayClientMessage(Component.translatable(prefix + ".no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(md, lv));
        if (hand != null) caster.swing(hand, true);

        Vec3 base = fanBase(caster);
        level.playSound(null, base.x, base.y, base.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.7F, dark ? 0.85F : 1.35F);
        level.playSound(null, base.x, base.y, base.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.4F, dark ? 0.9F : 1.7F);
        PacketDistributor.sendToPlayersNear(level, null, base.x, base.y, base.z, FX_RADIUS,
                new ZoltraakFxPayload(caster.getId(), target.getId(), lv, dark ? 1 : 0, beams(md, lv), fxTicks(md),
                        scale(md, lv), base.x, base.y, base.z, md.ordinal()));
        VOLLEYS.put(caster.getUUID(), new Volley(caster, target, range, damage(md, lv), beams(md, lv), lv, dark, md, now));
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

    /** Server tick for every Zoltraak volley; public so the smoke tests can drive it directly. */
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
            while (volley.fired < volley.beams && volley.age >= volley.fireAge(volley.fired)) {
                fireBeam(level, caster, target, volley, volley.fired);
                volley.fired++;
            }
            if (volley.fired >= volley.beams && volley.age > fxTicks(volley.mode)) VOLLEYS.remove(volley.caster);
        }
    }

    /** One circle looses its beam: a hitscan on the target for armour-ignoring magic damage. */
    private static void fireBeam(ServerLevel level, ServerPlayer caster, LivingEntity target, Volley volley, int index) {
        Vec3 base = fanBase(caster);
        level.playSound(null, base.x, base.y, base.z, SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.45F,
                (volley.dark ? 0.8F : 1.5F) + index * 0.04F);
        if (target.isAlive() && caster.position().distanceToSqr(target.position()) <= (volley.reach + SLACK) * (volley.reach + SLACK)) {
            Vec3 center = target.getBoundingBox().getCenter();
            if (level.clip(new ClipContext(caster.getEyePosition(), center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                    .getType() != HitResult.Type.BLOCK) {
                target.invulnerableTime = 0;
                target.hurt(level.damageSources().indirectMagic(caster, caster), volley.damage);
                level.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS,
                        0.55F, volley.dark ? 0.9F : 1.4F);
            }
        }
    }

    /** Lets the smoke tests (and admins) drop a caster's cooldown so both versions can be shown in one run. */
    public static void clearCooldown(ServerPlayer caster) {
        READY_AT.remove(caster.getUUID());
    }
}
