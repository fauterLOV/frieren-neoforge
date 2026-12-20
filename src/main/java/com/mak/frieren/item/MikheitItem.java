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
 * Mikheit as a standalone spell item: right-click looks at a chest or a
 * disguised mimic within five blocks and labels what it is.
 */
public final class MikheitItem extends Item {
    public MikheitItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:mikheit")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            Mikheit.cast(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.accuracy",
                Math.round(Mikheit.ACCURACY * 100)));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.mana", (int) Mikheit.MANA));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.cooldown", Mikheit.COOLDOWN_TICKS / 20));
    }
}
