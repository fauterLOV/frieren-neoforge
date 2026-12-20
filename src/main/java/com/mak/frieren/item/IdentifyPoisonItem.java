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
 * Identify Poison as a standalone spell item: right-click reads the toxins of
 * the creature in sight (or the caster when nobody is in sight).
 */
public final class IdentifyPoisonItem extends Item {
    public IdentifyPoisonItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:identify_poison")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            IdentifyPoison.cast(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.identify_poison.tooltip.use", (int) IdentifyPoison.RANGE));
        tooltip.add(Component.translatable("item.frieren.identify_poison.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.identify_poison.tooltip.mana", (int) IdentifyPoison.MANA));
        tooltip.add(Component.translatable("item.frieren.identify_poison.tooltip.cooldown", IdentifyPoison.COOLDOWN_TICKS / 20));
    }
}
