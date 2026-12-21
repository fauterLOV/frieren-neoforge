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
 * Diagnosis as a standalone spell item: right-click reads the illness of the
 * creature in sight (or the caster when nobody is in sight).
 */
public final class DiagnosisItem extends SpellScrollItem {
    public DiagnosisItem() {
        super(Diagnosis.SPELL_ID, Rarity.UNCOMMON);
    }

        @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        tooltip.add(Component.translatable("item.frieren.diagnosis.tooltip.use", (int) Diagnosis.RANGE));
        tooltip.add(Component.translatable("item.frieren.diagnosis.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.diagnosis.tooltip.mana", (int) Diagnosis.MANA));
        tooltip.add(Component.translatable("item.frieren.diagnosis.tooltip.cooldown", Diagnosis.COOLDOWN_TICKS / 20));
    }
}
