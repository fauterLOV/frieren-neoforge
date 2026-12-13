package com.mak.frieren.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import com.mak.frieren.compat.Compat;

import java.util.List;

/** A one-use teaching scroll; the learned spell remains on the player. */
public final class FlightScrollItem extends Item {
    public FlightScrollItem() {
        super(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            if (!(player instanceof ServerPlayer server) || !Compat.ironSpellsLoaded()) {
                player.displayClientMessage(Component.translatable("frieren.flight.requires_iron"), true);
                return InteractionResultHolder.fail(stack);
            }
            if (!StaffFlightSpell.learn(server)) {
                player.displayClientMessage(Component.translatable("frieren.flight.already_learned"), true);
                return InteractionResultHolder.sidedSuccess(stack, false);
            }
            if (!server.getAbilities().instabuild) stack.shrink(1);
            player.displayClientMessage(Component.translatable("frieren.flight.learned"), false);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.flight_scroll.tooltip"));
    }

}
