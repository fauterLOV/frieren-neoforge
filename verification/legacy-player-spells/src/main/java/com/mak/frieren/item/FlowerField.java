package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.FlowerFieldFxPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Fixed cast origin; the wave visits each column at most once.
 * Levels: I — 6 blocks, II — 18 blocks, III — 32 blocks. Larger fields grow
 * longer, cost more mana and take longer to recover.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class FlowerField {
    public static final String SPELL_ID = "frieren:flower_field";
    public static final int MAX_LEVEL = 3;
    private static final int[] RADII = {6, 18, 32};
    private static final int[] TICKS = {40, 100, 140};
    private static final int[] COOLDOWNS = {160, 240, 320};
    private static final float[] MANA = {25F, 50F, 90F};
    // Warm bands of white, gold and pink, with occasional orange accents.
    private static final Block[] FLOWERS = {Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY,
            Blocks.DANDELION, Blocks.DANDELION, Blocks.ORANGE_TULIP,
            Blocks.PINK_TULIP, Blocks.PINK_TULIP, Blocks.PINK_TULIP};
    private record Cell(int x, int z, double radius) {}
    @SuppressWarnings("unchecked")
    private static final List<Cell>[] DISKS = new List[MAX_LEVEL];
    private static final Map<ServerPlayer, FlowerField> ACTIVE = com.mak.frieren.spell.SpellState.track(new WeakHashMap<>());
    private final BlockPos center;
    private final double phase;
    private final int tier;
    private final int radius;
    private final int ticks;
    private final int cooldown;
    private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    private int age, cursor;

    private FlowerField(ServerPlayer player, int level) {
        this.tier = FlowerFieldItem.clampLevel(level);
        this.radius = RADII[this.tier - 1];
        this.ticks = TICKS[this.tier - 1];
        this.cooldown = COOLDOWNS[this.tier - 1];
        center = player.blockPosition();
        phase = player.getRandom().nextDouble() * Math.PI * 2;
        dimension = player.level().dimension();
    }

    public static int radius(int level) { return RADII[FlowerFieldItem.clampLevel(level) - 1]; }
    public static int ticks(int level) { return TICKS[FlowerFieldItem.clampLevel(level) - 1]; }
    public static int cooldownTicks(int level) { return COOLDOWNS[FlowerFieldItem.clampLevel(level) - 1]; }
    public static int cooldownSeconds(int level) { return COOLDOWNS[FlowerFieldItem.clampLevel(level) - 1] / 20; }
    public static int seconds(int level) { return Math.round(TICKS[FlowerFieldItem.clampLevel(level) - 1] / 20F); }
    public static float mana(int level) { return MANA[FlowerFieldItem.clampLevel(level) - 1]; }

    private static List<Cell> disk(int level) {
        int index = FlowerFieldItem.clampLevel(level) - 1;
        List<Cell> cells = DISKS[index];
        if (cells != null) return cells;
        int r = RADII[index];
        cells = new ArrayList<>();
        for (int z=-r; z<=r; z++) for (int x=-r; x<=r; x++) {
            double d = Math.hypot(x,z);
            if (d <= r) cells.add(new Cell(x,z,d));
        }
        cells.sort(Comparator.comparingDouble(Cell::radius));
        return DISKS[index] = List.copyOf(cells);
    }

    /** The staff's default level. */
    public static void cast(ServerPlayer player) {
        cast(player, 1);
    }

    public static void cast(ServerPlayer player, int level) {
        int lv = FlowerFieldItem.clampLevel(level);
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || FrierenEvents.isDowned(player.getUUID())) return;
        if (Sorganeil.isBound(player)) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        if (SharpWire.isTethered(player)) {
            player.displayClientMessage(Component.translatable("frieren.sharp_wire.tethered"), true);
            return;
        }
        if (ACTIVE.containsKey(player)) {
            player.displayClientMessage(Component.translatable("frieren.flower_field.recovering"),true);
            return;
        }
        FlowerField wave = new FlowerField(player, lv);
        if (disk(lv).stream().noneMatch(c -> wave.soil(player,c) != null)) {
            player.displayClientMessage(Component.translatable("frieren.flower_field.no_soil"),true);
            return;
        }
        float cost = MANA[lv - 1];
        if (!player.isCreative() && !com.mak.frieren.mana.FrierenMana.spend(player, cost)) {
            player.displayClientMessage(Component.translatable("frieren.flower_field.no_mana", (int) cost),true);
            return;
        }
        ACTIVE.put(player,wave);
        double fxX = wave.center.getX() + 0.5, fxY = wave.center.getY() + 0.05, fxZ = wave.center.getZ() + 0.5;
        // Nearby clients draw the rolling bloom wave and its petals on reworked Iron's light art.
        PacketDistributor.sendToPlayersNear(player.serverLevel(), null, fxX, fxY, fxZ, wave.radius + 48.0,
                new FlowerFieldFxPayload(fxX, fxY, fxZ, wave.radius, (float) wave.phase, wave.ticks));
        player.serverLevel().playSound(null,wave.center,SoundEvents.BONE_MEAL_USE,SoundSource.PLAYERS,.85F,1.2F);
        wave.bloom(player);
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) advance(player);
    }

    public static void advance(ServerPlayer player) {
        FlowerField wave = ACTIVE.get(player);
        if (wave == null) return;
        if (++wave.age >= wave.cooldown) { ACTIVE.remove(player); return; }
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || player.level().dimension()!=wave.dimension
                || !player.blockPosition().closerThan(wave.center,wave.radius + 8)) wave.cursor = disk(wave.tier).size();
        if (wave.age <= wave.ticks && wave.cursor < disk(wave.tier).size()) wave.bloom(player);
    }

    /** True while this player's field is still growing or recovering. */
    public static boolean active(ServerPlayer player) {
        return ACTIVE.containsKey(player);
    }

    private BlockPos soil(ServerPlayer player, Cell c) {
        ServerLevel level = player.serverLevel();
        BlockPos col = center.offset(c.x,0,c.z);
        if (!level.hasChunkAt(col) || !level.getWorldBorder().isWithinBounds(col)) return null;
        for (int dy=2; dy>=-2; dy--) {
            BlockPos p = col.above(dy);
            if (!level.isOutsideBuildHeight(p) && level.isEmptyBlock(p) && level.getBlockState(p.below()).is(BlockTags.DIRT)
                    && level.mayInteract(player,p) && level.mayInteract(player,p.below())) return p;
        }
        return null;
    }

    private void bloom(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<Cell> cells = disk(tier);
        double reach = radius * age / (double)ticks;
        while (cursor < cells.size() && cells.get(cursor).radius <= reach) {
            Cell c = cells.get(cursor++);
            BlockPos p = soil(player,c);
            if (p == null) continue;
            // Bend the rows and soften their edges, independently of wave timing.
            double band = c.z * 1.45 + 2 * Math.sin(c.x * .78 + phase) + phase;
            int tint = (int)Math.floor(band + level.random.nextDouble() * 2);
            var flower = FLOWERS[Math.floorMod(tint, FLOWERS.length)].defaultBlockState();
            if (!flower.canSurvive(level,p)) continue;
            var snapshot = BlockSnapshot.create(level.dimension(),level,p);
            if (!level.setBlock(p,flower,Block.UPDATE_CLIENTS)) continue;
            if (EventHooks.onBlockPlace(player,snapshot,Direction.UP)) {
                snapshot.restore();
                continue;
            }
            level.updateNeighborsAt(p,flower.getBlock());
        }
        if (age%8==0 && age>0) level.playSound(null,center,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.7F,.7F+age*.025F);
    }
}
