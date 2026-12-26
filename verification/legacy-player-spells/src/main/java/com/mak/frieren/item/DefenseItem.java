package com.mak.frieren.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.List;

/**
 * Defensive magic as a standalone spell scroll: right-click raises the
 * hexagonal barrier (level I). Levels I–III live on the staff slot.
 */
public final class DefenseItem extends SpellScrollItem {
    public DefenseItem() {
        super(Defense.SPELL_ID, Rarity.RARE);
    }

    @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        tooltip.add(Component.translatable("item.frieren.defense.tooltip.use",
                String.format(java.util.Locale.ROOT, "%.0f", Defense.capacity(1)),
                Defense.durationSeconds(1)));
        tooltip.add(Component.translatable("item.frieren.defense.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.defense.tooltip.scaling",
                String.format(java.util.Locale.ROOT, "%.0f", Defense.capacity(1)),
                String.format(java.util.Locale.ROOT, "%.0f", Defense.capacity(Defense.MAX_LEVEL)),
                Defense.durationSeconds(1), Defense.durationSeconds(Defense.MAX_LEVEL)));
        tooltip.add(Component.translatable("item.frieren.defense.tooltip.mana",
                (int) Defense.mana(1), (int) Defense.mana(Defense.MAX_LEVEL)));
        tooltip.add(Component.translatable("item.frieren.defense.tooltip.cooldown", Defense.cooldownSeconds(1)));
    }
}
