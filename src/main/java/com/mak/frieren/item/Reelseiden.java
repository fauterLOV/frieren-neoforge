package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.ReelseidenFxPayload;
import com.mak.frieren.network.ReelseidenSlicePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
 * passes through and slicing the blocks it crosses. The cut goes through
 * armour and shields (magic damage) and through cover — a wall does not stop
 * it — but it is short, narrow and has a cooldown. Everything is resolved on
 * the server; clients only get the visuals.
 *
 * <h2>Cutting blocks and models</h2>
 * Up to {@link #MAX_BLOCKS} blocks crossed by the line are broken for real
 * (with their normal loot) unless they are unbreakable, have a block entity,
 * are in the {@code frieren:uncuttable} tag, or another mod cancels the
 * {@link BlockEvent.BreakEvent} (claims, protection). Creatures that die on
 * the cut are reported to nearby clients, which split their model along the
 * plane of the slash and let the two halves fall apart.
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
    /** Blocks sliced away by one cast; the rest of the line stops at this budget. */
    public static final int MAX_BLOCKS = 12;
    public static final double FX_RADIUS = 64.0D;

    /** Modpacks and protection mods can add blocks to this tag to make them immune to the cut. */
    public static final TagKey<Block> UNCUTTABLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "uncuttable"));

    private static final long[] NO_BLOCKS = new long[0];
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
        Vec3 normal = sliceNormal(dir);

        // Decide which blocks will be cut before touching the world, so the
        // client packet (sent first) still finds the blocks in place and the
        // break events can veto individual positions.
        List<BlockPos> blocks = acceptedBlocks(caster, level, from, dir);
        long[] packedBlocks = new long[blocks.size()];
        for (int i = 0; i < blocks.size(); i++) packedBlocks[i] = blocks.get(i).asLong();

        if (hand != null) caster.swing(hand, true);
        level.playSound(null, caster.getX(), caster.getY() + caster.getEyeHeight() * 0.5, caster.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.85F, 1.45F);
        level.playSound(null, caster.getX(), caster.getY() + caster.getEyeHeight() * 0.5, caster.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F, 1.8F);

        PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getEyeY(), caster.getZ(), FX_RADIUS,
                new ReelseidenFxPayload(from.x, from.y, from.z,
                        (float) dir.x, (float) dir.y, (float) dir.z, (float) RANGE, 0));
        if (!blocks.isEmpty()) {
            PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getEyeY(), caster.getZ(), FX_RADIUS,
                    new ReelseidenSlicePayload(-1, from.x, from.y, from.z,
                            (float) normal.x, (float) normal.y, (float) normal.z, packedBlocks));
        }
        for (BlockPos pos : blocks) {
            level.destroyBlock(pos, true, caster);
        }

        List<LivingEntity> targets = cutTargets(caster, level, from, dir);
        int cut = 0;
        for (LivingEntity target : targets) {
            // Magic damage: ignores armour and shields, credits the caster.
            if (target.hurt(level.damageSources().indirectMagic(caster, caster), DAMAGE)) {
                cut++;
                Vec3 c = target.getBoundingBox().getCenter();
                level.playSound(null, c.x, c.y, c.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.7F, 1.4F);
                // A creature that died on the cut is split into two halves on nearby clients.
                if (!target.isAlive() && !(target instanceof Player)) {
                    PacketDistributor.sendToPlayersNear(level, null, target.getX(), target.getEyeY(), target.getZ(),
                            FX_RADIUS, new ReelseidenSlicePayload(target.getId(), from.x, from.y, from.z,
                                    (float) normal.x, (float) normal.y, (float) normal.z, NO_BLOCKS));
                }
            }
        }
    }

    /**
     * Unit normal of the vertical plane that contains the slash ray. This is the
     * plane the models are cut along and the direction the halves slide apart.
     */
    public static Vec3 sliceNormal(Vec3 dir) {
        Vec3 n = dir.cross(new Vec3(0, 1, 0));
        if (n.lengthSqr() < 1.0E-4) n = dir.cross(new Vec3(1, 0, 0));
        if (n.lengthSqr() < 1.0E-6) n = new Vec3(1, 0, 0);
        return n.normalize();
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

    /**
     * Blocks along the ray that may be cut, in order, up to {@link #MAX_BLOCKS}.
     * Only blocks that pass both the built-in safety rules and other mods'
     * {@link BlockEvent.BreakEvent} are returned.
     */
    public static List<BlockPos> acceptedBlocks(ServerPlayer caster, ServerLevel level, Vec3 from, Vec3 dir) {
        List<BlockPos> result = new ArrayList<>();
        if (!caster.mayBuild()) return result;
        Set<BlockPos> seen = new HashSet<>();
        for (double t = 0.0; t <= RANGE && result.size() < MAX_BLOCKS; t += 0.2D) {
            Vec3 p = from.add(dir.scale(t));
            BlockPos pos = BlockPos.containing(p.x, p.y, p.z);
            if (!seen.add(pos)) continue;
            if (!mayCutBlock(level, pos)) continue;
            BlockState state = level.getBlockState(pos);
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, state, caster);
            NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled()) continue;
            result.add(pos);
        }
        return result;
    }

    /**
     * Built-in safety rules for a single block: no air or fluids, no block
     * entities (chests and machines keep their contents), nothing unbreakable,
     * nothing tagged {@code frieren:uncuttable}.
     */
    public static boolean mayCutBlock(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        if (!state.getFluidState().isEmpty()) return false;
        if (state.hasBlockEntity()) return false;
        if (state.is(UNCUTTABLE)) return false;
        return state.getDestroySpeed(level, pos) >= 0.0F;
    }
}
