package com.mak.frieren.luggage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class SuitcaseEntity extends BaseContainerBlockEntity {
    private final java.util.Set<java.util.UUID> viewers = new java.util.HashSet<>();
    @Override public void startOpen(Player player) {
        if (level!=null && !level.isClientSide && viewers.add(player.getUUID())) syncLid();
    }
    @Override public void stopOpen(Player player) {
        if (viewers.remove(player.getUUID())) syncLid();
    }
    void recheck() {
        viewers.removeIf(id -> {
            Player p = level.getPlayerByUUID(id);
            return p==null || !(p.containerMenu instanceof SuitcaseMenu menu) || !menu.views(this);
        });
        syncLid();
    }
    /** Закрывает меню всех, кто успел открыть кейс, прежде чем блок заберут в инвентарь. */
    void ejectViewers() {
        if (level==null || level.isClientSide) return;
        for (java.util.UUID id : new java.util.HashSet<>(viewers)) {
            Player p = level.getPlayerByUUID(id);
            if (p!=null) p.closeContainer();
        }
        viewers.clear();
    }
    private void syncLid() {
        if (isRemoved() || level==null || level.getBlockEntity(worldPosition)!=this) return;
        boolean open = !viewers.isEmpty();
        BlockState state = getBlockState();
        if (state.getValue(BlockStateProperties.OPEN)!=open) {
            level.setBlock(worldPosition,state.setValue(BlockStateProperties.OPEN,open),3);
            // Звук мешка из Minecraft: при открытии крышки — шорох содержимого, при закрытии — укладка обратно.
            level.playSound(null,worldPosition,open ? SoundEvents.BUNDLE_DROP_CONTENTS : SoundEvents.BUNDLE_INSERT,SoundSource.BLOCKS,.8F,.8F+level.random.nextFloat()*.4F);
        }
        if (open) level.scheduleTick(worldPosition,state.getBlock(),20);
    }
    private NonNullList<ItemStack> items = NonNullList.withSize(Suitcase.SIZE,ItemStack.EMPTY);
    public SuitcaseEntity(BlockPos pos, BlockState state) { super(Suitcase.ENTITY.get(),pos,state); }
    @Override protected Component getDefaultName() { return Component.translatable("block.frieren.suitcase"); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> stacks) { items = stacks; }
    @Override public int getContainerSize() { return Suitcase.SIZE; }
    @Override public boolean canPlaceItem(int index, ItemStack stack) { return stack.canFitInsideContainerItems(); }
    @Override protected SuitcaseMenu createMenu(int id, Inventory inv) { return new SuitcaseMenu(id,inv,this,-1); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        ContainerHelper.saveAllItems(tag,items,provider);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        items.clear();
        ContainerHelper.loadAllItems(tag,items,provider);
    }
}
