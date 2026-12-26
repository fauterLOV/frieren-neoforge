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
 * Sorganeil as a standalone spell item: right-click binds the creature whose
 * whole body is inside your view. Pressing again lets it go.
 */
public final class SorganeilItem extends SpellScrollItem {
    public SorganeilItem() {
        super(Sorganeil.SPELL_ID, Rarity.RARE);
    }

        @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        tooltip.add(Component.translatable("item.frieren.sorganeil.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.sorganeil.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.sorganeil.tooltip.view", Sorganeil.RANGE, Sorganeil.MAX_TICKS / 20));
        tooltip.add(Component.translatable("item.frieren.sorganeil.tooltip.mana", (int) Sorganeil.MANA));
        tooltip.add(Component.translatable("item.frieren.sorganeil.tooltip.cooldown", Sorganeil.COOLDOWN_TICKS / 20));
    }
}
