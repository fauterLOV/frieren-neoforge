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
 * Flower Field as a standalone spell item. One item, three levels stored in a
 * data component: I — 6 blocks, II — 18 blocks, III — 32 blocks.
 */
public final class FlowerFieldItem extends SpellScrollItem {
    public static final int MAX_LEVEL = 3;

    public FlowerFieldItem() {
        super(FlowerField.SPELL_ID, Rarity.RARE,
                p -> p.component(FrierenComponents.FLOWER_FIELD_LEVEL.get(), 1));
    }

    @Override
    protected int scrollLevel(ItemStack stack) {
        return level(stack);
    }

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public static int level(ItemStack stack) {
        return clampLevel(stack.getOrDefault(FrierenComponents.FLOWER_FIELD_LEVEL.get(), 1));
    }

    public static ItemStack of(int level) {
        ItemStack stack = new ItemStack(FrierenItems.FLOWER_FIELD.get());
        stack.set(FrierenComponents.FLOWER_FIELD_LEVEL.get(), clampLevel(level));
        return stack;
    }

        @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.frieren.flower_field." + level(stack));
    }

    @Override
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
        int lv = level(stack);
        tooltip.add(Component.translatable("item.frieren.flower_field.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.flower_field.tooltip.radius",
                FlowerField.radius(lv)));
        tooltip.add(Component.translatable("item.frieren.flower_field.tooltip.wave",
                FlowerField.seconds(lv), FlowerField.cooldownSeconds(lv)));
        tooltip.add(Component.translatable("item.frieren.flower_field.tooltip.mana",
                (int) FlowerField.mana(lv)));
    }
}
