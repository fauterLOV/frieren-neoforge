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
 * Nephtyr as a standalone spell item: right-click looses the swarm of ice
 * blades at the creature in sight (level I).
 */
public final class NephtyrItem extends Item {
    public NephtyrItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:nephtyr")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            Nephtyr.cast(server, hand, 1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.nephtyr.tooltip.use", (int) Nephtyr.reach(1)));
        tooltip.add(Component.translatable("item.frieren.nephtyr.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.nephtyr.tooltip.damage",
                String.format(java.util.Locale.ROOT, "%.0f", Nephtyr.damagePerBlade(1)),
                String.format(java.util.Locale.ROOT, "%.0f", Nephtyr.totalDamage(1)),
                Nephtyr.chillSeconds(1)));
        tooltip.add(Component.translatable("item.frieren.nephtyr.tooltip.scaling",
                String.format(java.util.Locale.ROOT, "%.0f", Nephtyr.reach(1)),
                String.format(java.util.Locale.ROOT, "%.0f", Nephtyr.reach(3)),
                String.format(java.util.Locale.ROOT, "%.0f", Nephtyr.totalDamage(1)),
                String.format(java.util.Locale.ROOT, "%.0f", Nephtyr.totalDamage(3))));
        tooltip.add(Component.translatable("item.frieren.nephtyr.tooltip.mana", (int) Nephtyr.mana(1), (int) Nephtyr.mana(3)));
        tooltip.add(Component.translatable("item.frieren.nephtyr.tooltip.cooldown", Nephtyr.cooldownSeconds(1)));
    }
}
