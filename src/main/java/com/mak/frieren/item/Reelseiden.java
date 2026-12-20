package com.mak.frieren.item;

import com.mak.frieren.compat.Compat;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.ReelseidenFxPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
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
 * Reelseiden — Übel's cutting spell from episode 20.
 *
 * Canon: a razor-thin slash that cuts through almost anything the caster can
 * picture being cut — cloth, shields, armour, trees. In the anime the cut
 * reads as one thin bright line with warm embers along it; what is cut simply
 * comes apart.
 *
 * The mod keeps that as one instant, straight cut along the caster's line of
 * sight: up to {@link #RANGE} blocks long, striking every creature the line
 * passes through. The cut goes through armour and shields (magic damage) and
 * through cover — a wall does not stop it — but it is short, narrow and has a
 * cooldown. Everything is resolved on the server; clients only get the visual.
 */
public final class Reelseiden {
    public static final String SPELL_ID = "frieren:reelseiden";
    public static final float MANA = 40F;
    public static final int COOLDOWN_TICKS = 160;
    public static final double RANGE = 6.0D;
    public static final float DAMAGE = 12.0F;
    /** A creature is cut when the razor line passes this close to its hitbox. */
    public static final double CUT_RADIUS = 0.35D;
    public static final int MAX_TARGETS = 8;
    public static final double FX_RADIUS = 64.0D;

    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    private Reelseiden() {}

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
            caster.displayClientMessage(Component.translatable("frieren.reelseiden.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        if (!caster.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(caster, MANA)) {
            caster.displayClientMessage(Component.translatable("frieren.reelseiden.no_mana", (int) MANA), true);
            return;
        }
        READY_AT.put(caster.getUUID(), now + COOLDOWN_TICKS);

        Vec3 dir = caster.getViewVector(1F);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        // Start just ahead of the eyes so the caster's own hitbox is never on the line.
        Vec3 from = caster.getEyePosition().add(dir.scale(0.35D));

        List<LivingEntity> targets = cutTargets(caster, level, from, dir);
        if (hand != null) caster.swing(hand, true);
        level.playSound(null, caster.getX(), caster.getY() + caster.getEyeHeight() * 0.5, caster.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.85F, 1.45F);
        level.playSound(null, caster.getX(), caster.getY() + caster.getEyeHeight() * 0.5, caster.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F, 1.8F);

        int cut = 0;
        for (LivingEntity target : targets) {
            // Magic damage: ignores armour and shields, credits the caster.
            if (target.hurt(level.damageSources().indirectMagic(caster, caster), DAMAGE)) {
                cut++;
                Vec3 c = target.getBoundingBox().getCenter();
                level.playSound(null, c.x, c.y, c.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.7F, 1.4F);
            }
        }
        PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getEyeY(), caster.getZ(), FX_RADIUS,
                new ReelseidenFxPayload(from.x, from.y, from.z,
                        (float) dir.x, (float) dir.y, (float) dir.z, (float) RANGE, cut));
    }

    /**
     * Every creature whose hitbox the razor line passes through, nearest first.
     * Solid blocks are deliberately ignored: the cut goes through cover, as in
     * the scene where trees behind the target come apart.
     */
    public static List<LivingEntity> cutTargets(ServerPlayer caster, ServerLevel level, Vec3 from, Vec3 dir) {
        Vec3 end = from.add(dir.scale(RANGE));
        AABB sweep = new AABB(from, end).inflate(CUT_RADIUS + 1.0D);
        List<LivingEntity> hits = new ArrayList<>();
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, sweep,
                e -> mayCut(caster, e, level))) {
            if (candidate.getBoundingBox().inflate(CUT_RADIUS).clip(from, end).isPresent()) hits.add(candidate);
        }
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        if (hits.size() > MAX_TARGETS) hits = new ArrayList<>(hits.subList(0, MAX_TARGETS));
        return hits;
    }

    /** The caster, their companion and their pets are spared; players need PvP enabled. */
    public static boolean mayCut(ServerPlayer caster, LivingEntity target, ServerLevel level) {
        if (target == caster || !target.isAlive() || target.isSpectator()) return false;
        if (target instanceof Player player) {
            if (player.isCreative() || player.isSpectator()) return false;
            if (!level.getServer().isPvpAllowed()) return false;
        }
        if (target instanceof FrierenEntity companion && caster.getUUID().equals(companion.ownerUuid())) return false;
        if (target instanceof OwnableEntity ownable && caster.getUUID().equals(ownable.getOwnerUUID())) return false;
        return true;
    }
}
