package com.mak.frieren.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.List;

/**
 * Zoltraak as a spell scroll: the white Zoltraak of the mages or Qual's black
 * one. A plain use casts level I (a fan of circles, one beam each).
 */
public final class ZoltraakItem extends SpellScrollItem {
    public ZoltraakItem(String spellId, Rarity rarity) {
        super(spellId, rarity);
    }

    @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        String path = spellId().substring(spellId().indexOf(':') + 1);
        String key = "item.frieren." + path + ".tooltip.";
        tooltip.add(Component.translatable(key + "use", Zoltraak.beams(1), (int) Zoltraak.reach(1)));
        tooltip.add(Component.translatable(key + "staff"));
        tooltip.add(Component.translatable(key + "scaling", Zoltraak.beams(1), Zoltraak.beams(3),
                String.format(java.util.Locale.ROOT, "%.0f", Zoltraak.totalDamage(1)),
                String.format(java.util.Locale.ROOT, "%.0f", Zoltraak.totalDamage(3))));
        tooltip.add(Component.translatable(key + "mana", (int) Zoltraak.mana(1), (int) Zoltraak.mana(3)));
        tooltip.add(Component.translatable(key + "cooldown", Zoltraak.cooldownSeconds(1)));
    }
}
