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
public final class MikheitItem extends SpellScrollItem {
    public MikheitItem() {
        super(Mikheit.SPELL_ID, Rarity.UNCOMMON);
    }

        @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.accuracy",
                Math.round(Mikheit.ACCURACY * 100)));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.mana", (int) Mikheit.MANA));
        tooltip.add(Component.translatable("item.frieren.mikheit.tooltip.cooldown", Mikheit.COOLDOWN_TICKS / 20));
    }
}
