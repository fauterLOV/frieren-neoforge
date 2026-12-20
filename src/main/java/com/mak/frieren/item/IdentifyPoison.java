package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.IdentifyPoisonFxPayload;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Identify Poison — the venom-reading spell from episode 13, where Frieren
 * holds a hand over Stark's snake bite and works out what venom is in his
 * blood.
 *
 * The spell reads one living creature under the caster's gaze (up to
 * {@link #RANGE} blocks, clear line of sight) and, when nobody is in sight,
 * the caster. It only names the toxins — the very effects Detoxification lifts
 * ({@link Detox#isCurable}) — with their strength and remaining time, plus any
 * other harmful effect listed apart so a curse is not mistaken for venom. The
 * target is not changed. A pale cyan glow with two ripple rings and drifting
 * droplets plays over the patient on nearby clients.
 */
public final class IdentifyPoison {
    public static final String SPELL_ID = "frieren:identify_poison";
    public static final float MANA = 12F;
    public static final int COOLDOWN_TICKS = 40;
    public static final double RANGE = 12.0D;
    public static final int LABEL_TICKS = 100;
    public static final int FX_TICKS = 26;
    private static final double FX_RADIUS = 64.0D;

    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    /** What the reading found: toxins are the venom, other harmful effects are listed apart. */
    public record Report(LivingEntity target, List<MobEffectInstance> toxins,
                         List<MobEffectInstance> other, float health, float maxHealth) {
        public boolean poisoned() {
            return !toxins.isEmpty();
        }
    }

    private IdentifyPoison() {}

    public static void cast(ServerPlayer caster, InteractionHand hand) {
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
            caster.displayClientMessage(Component.translatable("frieren.identify_poison.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        LivingEntity target = Diagnosis.lookedAt(caster, level);
        if (target == null) target = caster;
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, MANA)) {
            caster.displayClientMessage(Component.translatable("frieren.identify_poison.no_mana", (int) MANA), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + COOLDOWN_TICKS);
        if (hand != null) caster.swing(hand, true);

        Report report = identify(target);
        Mikheit.showLabel(level, target.position().add(0, target.getBbHeight() + 0.65D, 0), labelText(report));
        caster.displayClientMessage(chatText(report), false);

        // The glow hovers on the near side of the patient's upper body, between them and the caster,
        // the way Frieren's hand light wraps Stark's bitten arm from the front.
        Vec3 centre = target.getBoundingBox().getCenter();
        Vec3 toward = caster.getEyePosition().subtract(centre);
        toward = new Vec3(toward.x, 0, toward.z);
        if (toward.lengthSqr() > 1.0E-4) toward = toward.normalize();
        Vec3 glow = centre.add(toward.scale(target.getBbWidth() * 0.5D + 0.2D)).add(0, target.getBbHeight() * 0.22D, 0);
        level.playSound(null, glow.x, glow.y, glow.z, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.5F, 1.6F);
        level.playSound(null, glow.x, glow.y, glow.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55F, 1.7F);
        PacketDistributor.sendToPlayersNear(level, null, glow.x, glow.y, glow.z, FX_RADIUS,
                new IdentifyPoisonFxPayload(glow.x, glow.y, glow.z, report.poisoned(), FX_TICKS));
    }

    /** Reads the target's toxins and other harmful effects without touching them. */
    public static Report identify(LivingEntity target) {
        List<MobEffectInstance> toxins = new ArrayList<>();
        List<MobEffectInstance> other = new ArrayList<>();
        for (MobEffectInstance instance : target.getActiveEffects()) {
            if (Detox.isCurable(instance.getEffect())) {
                toxins.add(instance);
            } else if (instance.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                other.add(instance);
            }
        }
        toxins.sort((a, b) -> Integer.compare(b.getAmplifier(), a.getAmplifier()));
        other.sort((a, b) -> Integer.compare(b.getAmplifier(), a.getAmplifier()));
        return new Report(target, toxins, other, target.getHealth(), target.getMaxHealth());
    }

    /** Floating label: the venom verdict and health in two short lines. */
    public static MutableComponent labelText(Report report) {
        MutableComponent text;
        if (report.poisoned()) {
            text = Component.translatable("frieren.identify_poison.label.poisoned", Diagnosis.shortNames(report.toxins()))
                    .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD);
        } else {
            text = Component.translatable("frieren.identify_poison.label.clean").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        }
        text.append(Component.literal("\n"));
        text.append(Component.translatable("frieren.identify_poison.label.health", whole(report.health()), whole(report.maxHealth()))
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        return text;
    }

    /** Chat verdict: health, every toxin with its time, any non-toxic harmful effect, and the antidote hint. */
    public static MutableComponent chatText(Report report) {
        MutableComponent out = Component.translatable("frieren.identify_poison.result",
                report.target().getDisplayName(), whole(report.health()), whole(report.maxHealth()))
                .withStyle(ChatFormatting.GOLD);
        out.append(Component.literal("\n"));
        if (report.poisoned()) {
            out.append(Component.translatable("frieren.identify_poison.toxins", Diagnosis.detailed(report.toxins()))
                    .withStyle(ChatFormatting.AQUA));
            out.append(Component.literal("\n"));
            out.append(Component.translatable("frieren.identify_poison.hint").withStyle(ChatFormatting.DARK_AQUA));
        } else {
            out.append(Component.translatable("frieren.identify_poison.toxins.none").withStyle(ChatFormatting.GREEN));
        }
        if (!report.other().isEmpty()) {
            out.append(Component.literal("\n"));
            out.append(Component.translatable("frieren.identify_poison.other", Diagnosis.detailed(report.other()))
                    .withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    private static String whole(float value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }
}
