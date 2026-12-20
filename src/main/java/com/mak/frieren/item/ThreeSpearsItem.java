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
 * Three Spears of the Goddess as a standalone spell item: right-click fires the
 * three light spears at the creature in sight (level I).
 */
public final class ThreeSpearsItem extends Item {
    public ThreeSpearsItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:three_spears")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            ThreeSpears.cast(server, hand, 1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.three_spears.tooltip.use", (int) ThreeSpears.reach(1)));
        tooltip.add(Component.translatable("item.frieren.three_spears.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.three_spears.tooltip.damage",
                String.format(java.util.Locale.ROOT, "%.0f", ThreeSpears.damagePerSpear(1)),
                String.format(java.util.Locale.ROOT, "%.0f", ThreeSpears.totalDamage(1))));
        tooltip.add(Component.translatable("item.frieren.three_spears.tooltip.scaling",
                String.format(java.util.Locale.ROOT, "%.0f", ThreeSpears.reach(1)),
                String.format(java.util.Locale.ROOT, "%.0f", ThreeSpears.reach(3)),
                String.format(java.util.Locale.ROOT, "%.0f", ThreeSpears.totalDamage(1)),
                String.format(java.util.Locale.ROOT, "%.0f", ThreeSpears.totalDamage(3))));
        tooltip.add(Component.translatable("item.frieren.three_spears.tooltip.mana", (int) ThreeSpears.mana(1), (int) ThreeSpears.mana(3)));
        tooltip.add(Component.translatable("item.frieren.three_spears.tooltip.cooldown", ThreeSpears.cooldownSeconds(1)));
    }
}
