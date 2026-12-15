package com.mak.frieren.luggage;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import java.util.List;

public final class SuitcaseItem extends BlockItem {
    public SuitcaseItem() {
        super(Suitcase.BLOCK.get(),new Properties().stacksTo(1).component(DataComponents.CONTAINER,ItemContainerContents.EMPTY));
    }
    @Override public boolean canFitInsideContainerItems(ItemStack stack) { return false; }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bag = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server && !player.isSpectator()) {
            int index = hand==InteractionHand.MAIN_HAND ? player.getInventory().selected : 40;
            server.openMenu(new SimpleMenuProvider((id,inv,p) -> SuitcaseMenu.held(id,inv,index),bag.getHoverName()),
                    buf -> buf.writeByte(index));
            // Открытие кейса в руках звучит как мешок из Minecraft.
            level.playSound(null,player.blockPosition(),net.minecraft.sounds.SoundEvents.BUNDLE_DROP_CONTENTS,net.minecraft.sounds.SoundSource.PLAYERS,.8F,.8F+level.random.nextFloat()*.4F);
        }
        return InteractionResultHolder.sidedSuccess(bag,level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack,ctx,lines,flag);
        long used = stack.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).nonEmptyStream().count();
        lines.add(Component.translatable("frieren.suitcase.capacity",used,Suitcase.SIZE).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("frieren.suitcase.hint").withStyle(ChatFormatting.GRAY));
    }
}
