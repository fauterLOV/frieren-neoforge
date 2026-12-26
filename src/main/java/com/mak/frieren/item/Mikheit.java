package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.CofferMimic;
import com.mak.frieren.network.MikheitFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Mikheit — the chest analysis spell from episode 23.
 *
 * A chest's loot is never materialised by the reading: the loot table is
 * rolled with the chest's own seed (a fresh one is stored when the chest had
 * none), so the label matches what the player finds on opening. A disguised
 * CofferMimic is an entity, not a container — the spell brands it instead.
 *
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class Mikheit {
    public static final int LABEL_TICKS = 100;
    /** Lifetime of the analysis seal drawn on nearby clients. */
    public static final int FX_TICKS = 30;
    private static final double FX_RADIUS = 64.0;
    /** Entity tag on every floating reading, so tests and addons can find it. */
    public static final String LABEL_TAG = "frieren_mikheit_label";

    /** Labels waiting to be removed; touched only on the server thread. */
    private static final List<Label> LABELS = com.mak.frieren.spell.SpellState.track(new ArrayList<>());

    private record Label(ServerLevel level, Display.TextDisplay text, long expire) {}
    private Mikheit() {}

    /** Labels a disguised mimic as a mimic: red name above, sparks, alert sound. */
    public static void revealMimic(ServerLevel level, CofferMimic mimic) {
        showLabel(level, mimicLabelPos(mimic), Component.translatable("frieren.mikheit.label.mimic")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        effects(level, mimic.getBoundingBox().getCenter(), true);
    }

    /** Labels a chest with its name and item count; returns the previewed contents. */
    public static List<ItemStack> revealChest(ServerLevel level, ChestBlockEntity chest, Player viewer) {
        List<ChestBlockEntity> halves = halves(level, chest);
        List<ItemStack> items = preview(level, halves, viewer);
        int count = items.stream().mapToInt(ItemStack::getCount).sum();
        showLabel(level, chestLabelPos(halves), chestLabel(count));
        Vec3 center = Vec3.ZERO;
        for (ChestBlockEntity half : halves) center = center.add(Vec3.atCenterOf(half.getBlockPos()));
        effects(level, center.scale(1.0 / halves.size()), false);
        return items;
    }

    /**
     * Rolls every half's loot table without touching the container. When a
     * chest has no seed yet, a fresh one is stored, so the real opening rolls
     * exactly the same items the label promised.
     */
    private static List<ItemStack> preview(ServerLevel level, List<ChestBlockEntity> halves, Player viewer) {
        List<ItemStack> raw = new ArrayList<>();
        for (ChestBlockEntity half : halves) {
            ResourceKey<LootTable> key = half.getLootTable();
            if (key != null) {
                long seed = half.getLootTableSeed();
                if (seed == 0L) {
                    seed = level.random.nextLong();
                    if (seed == 0L) seed = 1L;
                    half.setLootTableSeed(seed);
                    half.setChanged();
                }
                LootTable table = level.getServer().reloadableRegistries().getLootTable(key);
                LootParams.Builder builder = new LootParams.Builder(level)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(half.getBlockPos()));
                if (viewer != null) {
                    builder.withLuck(viewer.getLuck()).withParameter(LootContextParams.THIS_ENTITY, viewer);
                }
                raw.addAll(table.getRandomItems(builder.create(LootContextParamSets.CHEST), seed));
            } else {
                // A chest without a loot table (already opened or filled by hand).
                for (int i = 0; i < half.getContainerSize(); i++) {
                    ItemStack stack = half.getItem(i);
                    if (!stack.isEmpty()) raw.add(stack.copy());
                }
            }
        }
        return merge(raw);
    }

    private static List<ChestBlockEntity> halves(ServerLevel level, ChestBlockEntity chest) {
        List<ChestBlockEntity> list = new ArrayList<>(2);
        list.add(chest);
        BlockState state = chest.getBlockState();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos otherPos = chest.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
            if (level.getBlockEntity(otherPos) instanceof ChestBlockEntity other && other != chest
                    && level.getBlockState(otherPos).getBlock() instanceof ChestBlock) {
                list.add(other);
            }
        }
        return list;
    }

    private static List<ItemStack> merge(List<ItemStack> raw) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack stack : raw) {
            if (stack.isEmpty()) continue;
            boolean added = false;
            for (ItemStack existing : merged) {
                if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    existing.grow(stack.getCount());
                    added = true;
                    break;
                }
            }
            if (!added) merged.add(stack.copy());
        }
        return merged;
    }

    private static MutableComponent chestLabel(int count) {
        MutableComponent text = Component.translatable("frieren.mikheit.label.chest")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        if (count > 0) {
            text.append(Component.literal("\n"));
            text.append(Component.translatable("frieren.mikheit.label.items", count)
                    .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        }
        return text;
    }

    private static Vec3 mimicLabelPos(CofferMimic mimic) {
        return mimic.position().add(0, mimic.getBbHeight() + 0.55, 0);
    }

    private static Vec3 chestLabelPos(List<ChestBlockEntity> halves) {
        double x = 0, z = 0, top = 0;
        for (ChestBlockEntity half : halves) {
            BlockPos pos = half.getBlockPos();
            x += pos.getX() + 0.5;
            z += pos.getZ() + 0.5;
            top = Math.max(top, pos.getY());
        }
        return new Vec3(x / halves.size(), top + 1.0, z / halves.size());
    }

    private static void effects(ServerLevel level, Vec3 point, boolean mimic) {
        // Nearby clients draw the rotating analysis seal (gold for a chest, crimson/violet for a mimic).
        PacketDistributor.sendToPlayersNear(level, null, point.x, point.y, point.z, FX_RADIUS,
                new MikheitFxPayload(point.x, point.y, point.z, mimic, FX_TICKS));
        level.playSound(null, point.x, point.y, point.z, SoundEvents.ENCHANTMENT_TABLE_USE,
                SoundSource.PLAYERS, 0.7F, 1.6F);
        if (mimic) {
            level.playSound(null, point.x, point.y, point.z, SoundEvents.ILLUSIONER_CAST_SPELL,
                    SoundSource.PLAYERS, 0.7F, 0.9F);
        }
    }

    /** A floating name tag built from a vanilla text_display, removed after {@link #LABEL_TICKS}. */
    public static Display.TextDisplay showLabel(ServerLevel level, Vec3 pos, Component text) {
        Display.TextDisplay display = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
        CompoundTag tag = new CompoundTag();
        tag.putString("text", Component.Serializer.toJson(text, level.registryAccess()));
        tag.putInt("background", 0);
        tag.putBoolean("default_background", false);
        tag.putBoolean("shadow", true);
        tag.putBoolean("see_through", false);
        tag.putString("alignment", "center");
        tag.putString("billboard", "center");
        tag.putInt("line_width", 200);
        tag.putByte("text_opacity", (byte) -1);
        tag.putBoolean("Invulnerable", true);
        display.load(tag);
        display.addTag(LABEL_TAG);
        display.setPos(pos.x, pos.y, pos.z);
        display.setNoGravity(true);
        level.addFreshEntity(display);
        LABELS.add(new Label(level, display, level.getGameTime() + LABEL_TICKS));
        return display;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (LABELS.isEmpty()) return;
        Iterator<Label> it = LABELS.iterator();
        while (it.hasNext()) {
            Label label = it.next();
            if (label.text.isRemoved() || label.level.getGameTime() >= label.expire) {
                if (!label.text.isRemoved()) label.text.discard();
                it.remove();
            }
        }
    }
}
