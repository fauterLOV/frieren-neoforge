package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.event.FrierenEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Fixed cast origin; the wave visits each column at most once. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class FlowerField {
    private static final int RADIUS = 6, TICKS = 40, COOLDOWN = 160;
    // Warm bands of white, gold and pink, with occasional orange accents.
    private static final Block[] FLOWERS = {Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY,
            Blocks.DANDELION, Blocks.DANDELION, Blocks.ORANGE_TULIP,
            Blocks.PINK_TULIP, Blocks.PINK_TULIP, Blocks.PINK_TULIP};
    private record Cell(int x, int z, double radius) {}
    private static final List<Cell> DISK = disk();
    private static final Map<ServerPlayer, FlowerField> ACTIVE = new WeakHashMap<>();
    private final BlockPos center;
    private final double phase;
    private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    private int age, cursor;

    private FlowerField(ServerPlayer player) {
        center = player.blockPosition();
        phase = player.getRandom().nextDouble() * Math.PI * 2;
        dimension = player.level().dimension();
    }

    private static List<Cell> disk() {
        List<Cell> cells = new ArrayList<>();
        for (int z=-RADIUS; z<=RADIUS; z++) for (int x=-RADIUS; x<=RADIUS; x++) {
            double r = Math.hypot(x,z);
            if (r <= RADIUS) cells.add(new Cell(x,z,r));
        }
        cells.sort(Comparator.comparingDouble(Cell::radius));
        return List.copyOf(cells);
    }

    static void cast(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || FrierenEvents.isDowned(player.getUUID())) return;
        if (ACTIVE.containsKey(player)) {
            player.displayClientMessage(Component.literal("Цветочное поле ещё восстанавливается"),true);
            return;
        }
        FlowerField wave = new FlowerField(player);
        if (DISK.stream().noneMatch(c -> wave.soil(player,c) != null)) {
            player.displayClientMessage(Component.literal("Рядом нужна свободная земля для цветов"),true);
            return;
        }
        if (!player.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(player,25)) {
            player.displayClientMessage(Component.literal("Для цветочного поля нужно 25 маны"),true);
            return;
        }
        ACTIVE.put(player,wave);
        player.serverLevel().playSound(null,wave.center,SoundEvents.BONE_MEAL_USE,SoundSource.PLAYERS,.85F,1.2F);
        wave.bloom(player);
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) advance(player);
    }

    public static void advance(ServerPlayer player) {
        FlowerField wave = ACTIVE.get(player);
        if (wave == null) return;
        if (++wave.age >= COOLDOWN) { ACTIVE.remove(player); return; }
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || player.level().dimension()!=wave.dimension
                || !player.blockPosition().closerThan(wave.center,24)) wave.cursor = DISK.size();
        if (wave.age <= TICKS && wave.cursor < DISK.size()) wave.bloom(player);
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
        double radius = RADIUS * age / (double)TICKS;
        while (cursor < DISK.size() && DISK.get(cursor).radius <= radius) {
            Cell c = DISK.get(cursor++);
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
            level.sendParticles(ParticleTypes.CHERRY_LEAVES,p.getX()+.5,p.getY()+.85,p.getZ()+.5,1,.15,.2,.15,.02);
            var petals = new ItemParticleOption(ParticleTypes.ITEM, flower.getBlock().asItem().getDefaultInstance());
            level.sendParticles(petals,p.getX()+.5,p.getY()+.65,p.getZ()+.5,2,.15,.1,.15,.04);
        }
        if (age%8==0 && age>0) level.playSound(null,center,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.7F,.7F+age*.025F);
    }
}
