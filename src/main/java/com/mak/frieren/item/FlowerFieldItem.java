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
public final class FlowerFieldItem extends Item {
    public static final int MAX_LEVEL = 3;

    public FlowerFieldItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)
                .component(FrierenComponents.FLOWER_FIELD_LEVEL.get(), 1));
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
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:flower_field")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            FlowerField.cast(server, level(stack));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.frieren.flower_field." + level(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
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
