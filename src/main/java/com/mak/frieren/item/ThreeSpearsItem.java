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
public final class ThreeSpearsItem extends SpellScrollItem {
    public ThreeSpearsItem() {
        super(ThreeSpears.SPELL_ID, Rarity.UNCOMMON);
    }

        @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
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
