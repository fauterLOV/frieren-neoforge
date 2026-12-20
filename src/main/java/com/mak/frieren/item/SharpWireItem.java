package com.mak.frieren.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/**
 * Sharp Wire as a standalone spell item: right-click binds the creature in
 * sight with a razor wire held in the caster's hand; looking up pulls the
 * thread and hoists the victim. The scroll casts at level I; the staff slot
 * carries levels I–III (/frieren staff sharp_wire 1–3).
 */
public final class SharpWireItem extends Item {
    public SharpWireItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:sharp_wire")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            SharpWire.cast(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.sharp_wire.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.sharp_wire.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.sharp_wire.tooltip.hold",
                num(SharpWire.reach(1)), num(SharpWire.durationSeconds(1)), num(SharpWire.totalDamage(1))));
        tooltip.add(Component.translatable("item.frieren.sharp_wire.tooltip.scaling",
                num(SharpWire.reach(1)), num(SharpWire.reach(SharpWire.MAX_LEVEL)),
                num(SharpWire.durationSeconds(1)), num(SharpWire.durationSeconds(SharpWire.MAX_LEVEL)),
                num(SharpWire.totalDamage(1)), num(SharpWire.totalDamage(SharpWire.MAX_LEVEL)),
                num(SharpWire.lift(1)), num(SharpWire.lift(SharpWire.MAX_LEVEL))));
        tooltip.add(Component.translatable("item.frieren.sharp_wire.tooltip.mana",
                num(SharpWire.mana(1)), num(SharpWire.mana(SharpWire.MAX_LEVEL))));
        tooltip.add(Component.translatable("item.frieren.sharp_wire.tooltip.cooldown", SharpWire.cooldownSeconds(1)));
    }

    private static String num(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05
                ? String.format(Locale.ROOT, "%.0f", value)
                : String.format(Locale.ROOT, "%.1f", value);
    }
}
