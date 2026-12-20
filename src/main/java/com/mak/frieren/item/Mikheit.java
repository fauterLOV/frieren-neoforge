package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.entity.CofferMimic;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.MikheitFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Mikheit — the chest analysis spell from episode 23.
 *
 * A chest's loot is never materialised by the reading: the loot table is
 * rolled with the chest's own seed (a fresh one is stored when the chest had
 * none), so the label matches what the player finds on opening. A disguised
 * CofferMimic is an entity, not a container — the spell brands it instead.
 *
 * The reading is 99% accurate in both directions, as in the anime: one roll
 * in a hundred swaps chest and mimic.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class Mikheit {
    public static final String SPELL_ID = "frieren:mikheit";
    public static final float MANA = 15F;
    public static final int COOLDOWN_TICKS = 60;
    public static final int RANGE = 5;
    public static final float ACCURACY = 0.99F;
    public static final int LABEL_TICKS = 100;
    /** Lifetime of the analysis seal drawn on nearby clients. */
    public static final int FX_TICKS = 30;
    private static final double FX_RADIUS = 64.0;
    /** Entity tag on every floating reading, so tests and addons can find it. */
    public static final String LABEL_TAG = "frieren_mikheit_label";

    /** Server tick when the player may cast again. */
    private static final Map<ServerPlayer, Long> READY_AT = new WeakHashMap<>();
    /** Labels waiting to be removed; touched only on the server thread. */
    private static final List<Label> LABELS = new ArrayList<>();

    private record Label(ServerLevel level, Display.TextDisplay text, long expire) {}
    private record Target(ChestBlockEntity chest, CofferMimic mimic) {}

    private Mikheit() {}

    public static void cast(ServerPlayer player, InteractionHand hand) {
        if (!player.isAlive() || player.isSpectator() || FrierenEvents.isDowned(player.getUUID())) return;
        if (Sorganeil.isBound(player)) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Long ready = READY_AT.get(player);
        if (ready != null && now < ready) {
            player.displayClientMessage(Component.translatable("frieren.mikheit.cooldown",
                    String.format(Locale.ROOT, "%.1f", (ready - now) / 20F)), true);
            return;
        }
        Target target = findTarget(player, level);
        if (target == null) {
            player.displayClientMessage(Component.translatable("frieren.mikheit.nothing"), true);
            return;
        }
        if (!player.isCreative() && Compat.ironSpellsLoaded() && !Compat.spendFlowerMana(player, MANA)) {
            player.displayClientMessage(Component.translatable("frieren.mikheit.no_mana", (int) MANA), true);
            return;
        }
        READY_AT.put(player, now + COOLDOWN_TICKS);
        if (hand != null) player.swing(hand, true);

        boolean truthful = player.getRandom().nextFloat() < ACCURACY;
        if (target.mimic != null) {
            if (truthful) {
                revealMimic(level, target.mimic);
                player.displayClientMessage(Component.translatable("frieren.mikheit.result.mimic")
                        .withStyle(ChatFormatting.RED), false);
            } else {
                // The 1%: a mimic reads as a chest with unreadable contents.
                showLabel(level, mimicLabelPos(target.mimic), chestLabel(0));
                effects(level, target.mimic.getBoundingBox().getCenter(), false);
                player.displayClientMessage(Component.translatable("frieren.mikheit.result.misread"), false);
            }
            return;
        }
        if (!truthful) {
            // The 1%: a real chest is branded a mimic.
            showLabel(level, chestLabelPos(level, target.chest), Component.translatable("frieren.mikheit.label.mimic")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            effects(level, Vec3.atCenterOf(target.chest.getBlockPos()), true);
            player.displayClientMessage(Component.translatable("frieren.mikheit.result.mimic")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }
        List<ItemStack> items = revealChest(level, target.chest, player);
        int count = items.stream().mapToInt(ItemStack::getCount).sum();
        if (items.isEmpty()) {
            player.displayClientMessage(Component.translatable("frieren.mikheit.result.chest.empty"), false);
        } else {
            player.displayClientMessage(Component.translatable("frieren.mikheit.result.chest", count, summary(items)), false);
        }
    }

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

    private static Target findTarget(ServerPlayer player, ServerLevel level) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1F);
        Vec3 end = eye.add(look.scale(RANGE + 1.5));
        double best = Double.MAX_VALUE;
        Target result = null;

        AABB search = player.getBoundingBox().inflate(RANGE + 1.5);
        for (CofferMimic mimic : level.getEntitiesOfClass(CofferMimic.class, search, m -> m.isAlive() && m.disguised())) {
            Vec3 hit = mimic.getBoundingBox().inflate(0.15).clip(eye, end).orElse(null);
            if (hit == null) continue;
            double d = eye.distanceToSqr(hit);
            if (d < best) {
                best = d;
                result = new Target(null, mimic);
            }
        }

        BlockHitResult block = level.clip(new ClipContext(eye, eye.add(look.scale(RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (block.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = block.getBlockPos();
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest
                    && level.getBlockState(pos).getBlock() instanceof ChestBlock
                    && level.mayInteract(player, pos) && chest.canOpen(player)) {
                double d = eye.distanceToSqr(block.getLocation());
                if (d < best) result = new Target(chest, null);
            }
        }
        return result;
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

    private static Component summary(List<ItemStack> items) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) out.append(Component.literal(", "));
            ItemStack stack = items.get(i);
            out.append(stack.getHoverName().copy());
            if (stack.getCount() > 1) out.append(Component.literal(" ×" + stack.getCount()));
        }
        return out;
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

    private static Vec3 chestLabelPos(ServerLevel level, ChestBlockEntity chest) {
        return chestLabelPos(halves(level, chest));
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
