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
 * Catastravia as a standalone spell item: right-click calls down the barrage of
 * light arrows on the creature in sight (level I).
 */
public final class CatastraviaItem extends Item {
    public CatastraviaItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:catastravia")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            Catastravia.cast(server, hand, 1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.catastravia.tooltip.use", (int) Catastravia.reach(1)));
        tooltip.add(Component.translatable("item.frieren.catastravia.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.catastravia.tooltip.damage",
                Catastravia.arrows(1),
                String.format(Locale.ROOT, "%.0f", Catastravia.damage(1)),
                String.format(Locale.ROOT, "%.0f", Catastravia.totalDamage(1)),
                String.format(Locale.ROOT, "%.1f", Catastravia.radius(1))));
        tooltip.add(Component.translatable("item.frieren.catastravia.tooltip.scaling",
                Catastravia.arrows(1), Catastravia.arrows(3),
                String.format(Locale.ROOT, "%.0f", Catastravia.reach(1)),
                String.format(Locale.ROOT, "%.0f", Catastravia.reach(3)),
                String.format(Locale.ROOT, "%.1f", Catastravia.radius(1)),
                String.format(Locale.ROOT, "%.1f", Catastravia.radius(3))));
        tooltip.add(Component.translatable("item.frieren.catastravia.tooltip.mana", (int) Catastravia.mana(1), (int) Catastravia.mana(3)));
        tooltip.add(Component.translatable("item.frieren.catastravia.tooltip.cooldown", Catastravia.cooldownSeconds(1)));
    }
}
