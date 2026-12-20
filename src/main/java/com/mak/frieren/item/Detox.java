package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.DetoxFxPayload;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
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
 * Detoxification — the priestly healing light Sein uses on Stark after the
 * snake bite in episode 13.
 *
 * A soft mint-jade sphere of light gathers at the caster's hands and lifts
 * toxins: poison, wither, nausea and hunger, plus any harmful effect a datapack
 * or addon lists in the {@code frieren:detox} mob-effect tag. It is not a full
 * cleanse: magical debuffs (slowness, weakness, blindness, levitation, curses)
 * stay, which is what sets it apart from Iron's {@code cleanse}.
 *
 * Levels widen the reach instead of the effect list: I cures the caster, II
 * also cures the ally in the caster's sight (up to {@link #REACH} blocks), III
 * cures every ally within {@link #GROUP_RADIUS} blocks. When nobody in reach
 * carries a toxin the cast costs nothing and says so.
 */
public final class Detox {
    public static final String SPELL_ID = "frieren:detox";
    public static final int MAX_LEVEL = 3;
    public static final float BASE_MANA = 35F;
    public static final float MANA_PER_LEVEL = 10F;
    public static final int BASE_COOLDOWN_TICKS = 240;
    public static final int COOLDOWN_PER_LEVEL = 40;
    /** How far level II looks for an ally along the caster's gaze. */
    public static final double REACH = 10.0D;
    /** Radius of the group detox at level III. */
    public static final double GROUP_RADIUS = 6.0D;
    public static final double FX_RADIUS = 64.0D;
    /** Addons and datapacks can add more curable effects through this mob-effect tag. */
    public static final TagKey<MobEffect> CURABLE_TAG = TagKey.create(Registries.MOB_EFFECT,
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "detox"));

    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    private Detox() {}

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

    /** Standalone item cast: level I, the caster only. */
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
            caster.displayClientMessage(Component.translatable("frieren.detox.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }

        List<LivingEntity> cured = new ArrayList<>();
        for (LivingEntity target : candidates(caster, world, lv)) {
            if (!curable(target).isEmpty() && !cured.contains(target)) cured.add(target);
        }
        if (cured.isEmpty()) {
            caster.displayClientMessage(Component.translatable("frieren.detox.nothing"), true);
            return;
        }
        float cost = mana(lv);
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, cost)) {
            caster.displayClientMessage(Component.translatable("frieren.detox.no_mana", (int) cost), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + cooldownTicks(lv));
        if (hand != null) caster.swing(hand, true);

        for (LivingEntity target : cured) {
            for (Holder<MobEffect> effect : curable(target)) target.removeEffect(effect);
        }

        double cx = caster.getX();
        double cy = caster.getY() + 1.05D;
        double cz = caster.getZ();
        world.playSound(null, cx, cy, cz, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.7F, 1.35F);
        // Level III draws the ring out to the group radius; level II reaches the cured ally.
        float ringRadius = lv >= 3 ? (float) GROUP_RADIUS : 0F;
        for (LivingEntity target : cured) {
            Vec3 c = target.getBoundingBox().getCenter();
            world.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.5F);
            if (lv == 2 && target != caster) {
                double dx = target.getX() - cx;
                double dz = target.getZ() - cz;
                ringRadius = (float) Math.sqrt(dx * dx + dz * dz);
            }
        }

        float[] data = new float[DetoxFxPayload.HEADER + cured.size() * 3];
        data[0] = (float) cx;
        data[1] = (float) cy;
        data[2] = (float) cz;
        data[3] = ringRadius;
        data[4] = cured.size();
        for (int i = 0; i < cured.size(); i++) {
            Vec3 c = cured.get(i).getBoundingBox().getCenter();
            data[DetoxFxPayload.HEADER + i * 3] = (float) c.x;
            data[DetoxFxPayload.HEADER + i * 3 + 1] = (float) c.y;
            data[DetoxFxPayload.HEADER + i * 3 + 2] = (float) c.z;
        }
        PacketDistributor.sendToPlayersNear(world, null, cx, caster.getEyeY(), cz, FX_RADIUS, new DetoxFxPayload(data));
    }

    /**
     * Who the cast looks after: the caster at level I, the caster plus the ally
     * under their gaze at level II, every ally within {@link #GROUP_RADIUS}
     * blocks at level III.
     */
    public static List<LivingEntity> candidates(ServerPlayer caster, ServerLevel world, int level) {
        int lv = clampLevel(level);
        List<LivingEntity> list = new ArrayList<>();
        if (lv >= 3) {
            AABB box = caster.getBoundingBox().inflate(GROUP_RADIUS);
            for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, box, e -> isAlly(caster, e))) list.add(e);
            list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(caster)));
        } else {
            list.add(caster);
            if (lv == 2) {
                LivingEntity looked = lookedAtAlly(caster, world);
                if (looked != null && looked != caster) list.add(looked);
            }
        }
        return list;
    }

    /** Nearest ally whose hitbox the caster's gaze crosses within {@link #REACH} blocks, with clear sight. */
    public static LivingEntity lookedAtAlly(ServerPlayer caster, ServerLevel world) {
        Vec3 eye = caster.getEyePosition();
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) return null;
        dir = dir.normalize();
        Vec3 end = eye.add(dir.scale(REACH));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(REACH),
                e -> e != caster && isAlly(caster, e))) {
            var hit = e.getBoundingBox().inflate(0.3D).clip(eye, end);
            if (hit.isEmpty()) continue;
            Vec3 center = e.getBoundingBox().getCenter();
            if (world.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                    .getType() == HitResult.Type.BLOCK) continue;
            double d = eye.distanceToSqr(hit.get());
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    /** Helpful magic: the caster, any player, the caster's companion and their tamed pets. */
    public static boolean isAlly(ServerPlayer caster, LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator()) return false;
        if (target == caster) return true;
        if (target instanceof Player) return true;
        if (target instanceof FrierenEntity companion && caster.getUUID().equals(companion.ownerUuid())) return true;
        if (target instanceof OwnableEntity ownable && caster.getUUID().equals(ownable.getOwnerUUID())) return true;
        return false;
    }

    /** Harmful effects this spell lifts: poison, wither, nausea, hunger and anything in {@link #CURABLE_TAG}. */
    public static boolean isCurable(Holder<MobEffect> effect) {
        if (effect == null) return false;
        if (effect.is(CURABLE_TAG)) return true;
        return effect.is(MobEffects.POISON) || effect.is(MobEffects.WITHER)
                || effect.is(MobEffects.CONFUSION) || effect.is(MobEffects.HUNGER);
    }

    /** The curable effects currently on the target, in effect-list order. */
    public static List<Holder<MobEffect>> curable(LivingEntity target) {
        List<Holder<MobEffect>> list = new ArrayList<>();
        for (MobEffectInstance instance : target.getActiveEffects()) {
            Holder<MobEffect> effect = instance.getEffect();
            if (isCurable(effect)) list.add(effect);
        }
        return list;
    }
}
