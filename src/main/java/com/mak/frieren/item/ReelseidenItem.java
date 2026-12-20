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

/**
 * Reelseiden as a standalone spell item: right-click cuts along the line of
 * sight, through everything standing on it.
 */
public final class ReelseidenItem extends Item {
    public ReelseidenItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:reelseiden")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            Reelseiden.cast(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.reelseiden.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.reelseiden.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.reelseiden.tooltip.cut",
                String.format(java.util.Locale.ROOT, "%.0f", Reelseiden.RANGE),
                String.format(java.util.Locale.ROOT, "%.0f", Reelseiden.DAMAGE)));
        tooltip.add(Component.translatable("item.frieren.reelseiden.tooltip.mana", (int) Reelseiden.MANA));
        tooltip.add(Component.translatable("item.frieren.reelseiden.tooltip.cooldown", Reelseiden.COOLDOWN_TICKS / 20));
    }
}
