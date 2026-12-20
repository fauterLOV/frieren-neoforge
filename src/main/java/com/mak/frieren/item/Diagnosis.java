package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.DiagnosisFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Diagnosis — the illness-identification spell from episode 17, where Frieren
 * hovers a green orb over a sick Fern and names what ails her.
 *
 * The spell reads one living creature under the caster's gaze (up to
 * {@link #RANGE} blocks, clear line of sight) and, when nobody is in sight,
 * the caster. It changes nothing on the target: a floating label above them
 * names the illness (or calls them healthy) with their health, and the chat
 * lists every harmful effect with its amplifier and remaining time plus any
 * beneficial effects. A lime-green orb with spinning swirls hovers over the
 * patient for a moment on nearby clients.
 */
public final class Diagnosis {
    public static final String SPELL_ID = "frieren:diagnosis";
    public static final float MANA = 15F;
    public static final int COOLDOWN_TICKS = 60;
    public static final double RANGE = 12.0D;
    public static final int LABEL_TICKS = 100;
    public static final int FX_TICKS = 26;
    private static final double FX_RADIUS = 64.0D;

    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    /** What the reading found: harmful effects are the illness, the rest are listed as effects. */
    public record Report(LivingEntity target, List<MobEffectInstance> illnesses,
                         List<MobEffectInstance> effects, float health, float maxHealth) {
        public boolean healthy() {
            return illnesses.isEmpty();
        }
    }

    private Diagnosis() {}

    public static void cast(ServerPlayer caster, InteractionHand hand) {
        if (!caster.isAlive() || caster.isSpectator() || FrierenEvents.isDowned(caster.getUUID())) return;
        if (Sorganeil.isBound(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        ServerLevel level = caster.serverLevel();
        long now = level.getGameTime();
        Long ready = READY_AT.get(caster.getUUID());
        if (ready != null && now < ready) {
            caster.displayClientMessage(Component.translatable("frieren.diagnosis.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        LivingEntity target = lookedAt(caster, level);
        if (target == null) target = caster;
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, MANA)) {
            caster.displayClientMessage(Component.translatable("frieren.diagnosis.no_mana", (int) MANA), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + COOLDOWN_TICKS);
        if (hand != null) caster.swing(hand, true);

        Report report = diagnose(target);
        Mikheit.showLabel(level, target.position().add(0, target.getBbHeight() + 0.65D, 0), labelText(report));
        caster.displayClientMessage(chatText(report), false);

        Vec3 orb = target.getBoundingBox().getCenter().add(0, target.getBbHeight() * 0.5D + 0.35D, 0);
        level.playSound(null, orb.x, orb.y, orb.z, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6F, 1.85F);
        level.playSound(null, orb.x, orb.y, orb.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 1.25F);
        PacketDistributor.sendToPlayersNear(level, null, orb.x, orb.y, orb.z, FX_RADIUS,
                new DiagnosisFxPayload(orb.x, orb.y, orb.z, !report.healthy(), FX_TICKS));
    }

    /** The nearest living creature whose hitbox the caster's gaze crosses within {@link #RANGE} blocks, with clear sight. */
    public static LivingEntity lookedAt(ServerPlayer caster, ServerLevel level) {
        Vec3 eye = caster.getEyePosition();
        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) return null;
        dir = dir.normalize();
        Vec3 end = eye.add(dir.scale(RANGE));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(RANGE),
                e -> e != caster && e.isAlive() && !e.isSpectator())) {
            var hit = e.getBoundingBox().inflate(0.25D).clip(eye, end);
            if (hit.isEmpty()) continue;
            Vec3 center = e.getBoundingBox().getCenter();
            if (level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                    .getType() == HitResult.Type.BLOCK) continue;
            double d = eye.distanceToSqr(hit.get());
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    /** Reads the target's active effects without touching them. */
    public static Report diagnose(LivingEntity target) {
        List<MobEffectInstance> illnesses = new ArrayList<>();
        List<MobEffectInstance> effects = new ArrayList<>();
        for (MobEffectInstance instance : target.getActiveEffects()) {
            MobEffectCategory category = instance.getEffect().value().getCategory();
            if (category == MobEffectCategory.HARMFUL) illnesses.add(instance);
            else if (category == MobEffectCategory.BENEFICIAL) effects.add(instance);
        }
        illnesses.sort((a, b) -> Integer.compare(b.getAmplifier(), a.getAmplifier()));
        effects.sort((a, b) -> Integer.compare(b.getAmplifier(), a.getAmplifier()));
        return new Report(target, illnesses, effects, target.getHealth(), target.getMaxHealth());
    }

    /** Floating label: the verdict and health in two short lines. */
    public static MutableComponent labelText(Report report) {
        MutableComponent text;
        if (report.healthy()) {
            text = Component.translatable("frieren.diagnosis.label.healthy").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        } else {
            text = Component.translatable("frieren.diagnosis.label.ill", shortNames(report.illnesses))
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        }
        text.append(Component.literal("\n"));
        text.append(Component.translatable("frieren.diagnosis.label.health", whole(report.health()), whole(report.maxHealth()))
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        return text;
    }

    /** Chat verdict: health, then every illness and effect with its remaining time. */
    public static MutableComponent chatText(Report report) {
        MutableComponent out = Component.translatable("frieren.diagnosis.result",
                report.target().getDisplayName(), whole(report.health()), whole(report.maxHealth()))
                .withStyle(ChatFormatting.GOLD);
        out.append(Component.literal("\n"));
        if (report.healthy()) {
            out.append(Component.translatable("frieren.diagnosis.illnesses.none").withStyle(ChatFormatting.GREEN));
        } else {
            out.append(Component.translatable("frieren.diagnosis.illnesses", detailed(report.illnesses()))
                    .withStyle(ChatFormatting.RED));
        }
        if (!report.effects().isEmpty()) {
            out.append(Component.literal("\n"));
            out.append(Component.translatable("frieren.diagnosis.effects", detailed(report.effects()))
                    .withStyle(ChatFormatting.AQUA));
        }
        return out;
    }

    /** "Poison II, Weakness" — names only, for the floating label. */
    public static String shortNames(List<MobEffectInstance> list) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(Component.translatable(list.get(i).getEffect().value().getDescriptionId()).getString());
            int amp = list.get(i).getAmplifier();
            if (amp > 0) out.append(' ').append(roman(amp + 1));
        }
        return out.toString();
    }

    /** "Poison II — 0:45, Weakness — 1:20" for the chat message. */
    public static String detailed(List<MobEffectInstance> list) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) out.append(", ");
            MobEffectInstance instance = list.get(i);
            out.append(Component.translatable(instance.getEffect().value().getDescriptionId()).getString());
            int amp = instance.getAmplifier();
            if (amp > 0) out.append(' ').append(roman(amp + 1));
            out.append(" — ").append(clock(instance));
        }
        return out.toString();
    }

    private static String clock(MobEffectInstance instance) {
        if (instance.isInfiniteDuration()) return "∞";
        int seconds = Math.max(0, instance.getDuration() / 20);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static String roman(int value) {
        return switch (value) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(value);
        };
    }

    private static String whole(float value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }
}
