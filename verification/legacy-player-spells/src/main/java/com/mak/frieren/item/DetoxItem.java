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
 * Detoxification as a standalone spell item: right-click lifts poison, wither,
 * nausea and hunger from the caster. The scroll casts at level I; the staff
 * slot carries levels I–III (/frieren staff detox 1–3).
 */
public final class DetoxItem extends SpellScrollItem {
    public DetoxItem() {
        super(Detox.SPELL_ID, Rarity.RARE);
    }

        @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        tooltip.add(Component.translatable("item.frieren.detox.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.detox.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.detox.tooltip.cures"));
        tooltip.add(Component.translatable("item.frieren.detox.tooltip.scaling",
                num(Detox.mana(1)), num(Detox.mana(Detox.MAX_LEVEL)),
                Detox.cooldownSeconds(1), Detox.cooldownSeconds(Detox.MAX_LEVEL),
                num(Detox.REACH), num(Detox.GROUP_RADIUS)));
        tooltip.add(Component.translatable("item.frieren.detox.tooltip.mana",
                num(Detox.mana(1)), num(Detox.mana(Detox.MAX_LEVEL))));
        tooltip.add(Component.translatable("item.frieren.detox.tooltip.cooldown", Detox.cooldownSeconds(1)));
    }

    private static String num(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }
}
