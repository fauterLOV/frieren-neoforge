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
 * Judradjim as a standalone spell item: right-click looses a fan of lightning
 * at everything in the cone ahead.
 */
public final class JudradjimItem extends Item {
    public JudradjimItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:judradjim")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            Judradjim.cast(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.judradjim.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.judradjim.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.judradjim.tooltip.fan",
                String.format(java.util.Locale.ROOT, "%.0f", Judradjim.RANGE), Judradjim.MAX_BOLTS,
                String.format(java.util.Locale.ROOT, "%.0f", Judradjim.DAMAGE)));
        tooltip.add(Component.translatable("item.frieren.judradjim.tooltip.mana", (int) Judradjim.MANA));
        tooltip.add(Component.translatable("item.frieren.judradjim.tooltip.cooldown", Judradjim.COOLDOWN_TICKS / 20));
    }
}
