package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.StaffTeleportPayload;
import com.mak.frieren.util.StaffAimState;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;

/** A single server-owned pocket. Until dismissal finishes the item stays in the real hand. */
public final class StaffTeleportSpell {
    public static final String KEY = "key.frieren.staff_teleport";
    public static final int TICKS = 9;
    private static final String STORED = "frieren:teleported_staff";
    private record Motion(int end, int slot, ItemStack dismissing) {}
    private static final Map<ServerPlayer, Motion> ACTIVE = com.mak.frieren.spell.SpellState.track(new WeakHashMap<>());

    private StaffTeleportSpell() {}

    private static boolean available(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isSleeping()
                && player.containerMenu == player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty()
                && !FrierenEvents.isDowned(player.getUUID());
    }

    public static void remind(ServerPlayer player) {
        if (player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(STORED)) {
            hint(player, "stored");
        }
    }

    public static void toggle(ServerPlayer player) {
        if (Sorganeil.isBound(player)) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        if (ACTIVE.containsKey(player) || !available(player)) return;
        if (player.isUsingItem()) {
            hint(player, "busy");
            return;
        }
        var saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        var hand = player.getMainHandItem();
        boolean recall = saved.contains(STORED);
        if (recall) {
            if (!hand.isEmpty()) {
                hint(player, "occupied");
                return;
            }
            // Allow recovery even if staff spells were disabled after dismissal.
            ItemStack restored = decode(player, saved.get(STORED));
            if (!restored.is(FrierenItems.STAFF.get()) || restored.getCount() != 1) {
                hint(player, "failed");
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, restored);
            saved.remove(STORED);
            player.inventoryMenu.broadcastChanges();
            hint(player, "returned");
        } else {
            if (!hand.is(FrierenItems.STAFF.get()) || hand.getCount() != 1) {
                hint(player, "missing");
                return;
            }
            if (!StaffSpellConfig.enabled()) {
                hint(player, "disabled");
                return;
            }
            if (StaffFlightSpell.active(player)) {
                hint(player, "flight");
                return;
            }
        }
        ACTIVE.put(player, new Motion(player.tickCount + TICKS, player.getInventory().selected, hand));
        if (!player.isFakePlayer()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new StaffTeleportPayload.Effect(player.getId(), recall));
            player.level().playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL,
                    player.getSoundSource(), .5F, recall ? 1.8F : 1.35F);
        }
    }

    public static void cancel(ServerPlayer player) {
        ACTIVE.remove(player);
    }

    public static void tick(ServerPlayer player) {
        Motion motion = ACTIVE.get(player);
        if (motion == null) return;
        if (motion.dismissing().isEmpty()) {
            if (player.tickCount >= motion.end()) cancel(player);
            return;
        }
        // Never serialize a copy after a swap, drop, death, or interrupted cast.
        if (!available(player) || player.isUsingItem() || StaffFlightSpell.active(player)
                || !StaffSpellConfig.enabled() || player.getInventory().selected != motion.slot()
                || player.getMainHandItem() != motion.dismissing() || motion.dismissing().getCount() != 1) {
            cancel(player);
            return;
        }
        if (player.tickCount < motion.end()) return;
        cancel(player);
        var saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (saved.contains(STORED)) return;
        Tag data;
        try {
            data = motion.dismissing().save(player.registryAccess());
            if (!ItemStack.matches(motion.dismissing(), decode(player, data))) {
                hint(player, "failed");
                return;
            }
        } catch (RuntimeException error) {
            FrierenMod.LOG.warn("Could not save staff; keeping it in hand", error);
            hint(player, "failed");
            return;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        saved.put(STORED, data);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);
        StaffAimState.clear(player);
        player.inventoryMenu.broadcastChanges();
        hint(player, "stored");
    }

    private static ItemStack decode(ServerPlayer player, Tag data) {
        // Reject partial codec results (for example, a missing mod component).
        try {
            return ItemStack.CODEC.parse(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), data)
                    .result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException error) {
            FrierenMod.LOG.warn("Could not read stored staff", error);
            return ItemStack.EMPTY;
        }
    }

    private static void hint(ServerPlayer player, String name) {
        player.displayClientMessage(Component.translatable("frieren.teleport." + name, Component.keybind(KEY)), true);
    }
}
