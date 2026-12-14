package com.mak.frieren.luggage;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import static com.mak.frieren.luggage.Suitcase.SIZE;

public final class SuitcaseMenu extends AbstractContainerMenu {
    private final Container storage;
    private final int locked;

    static SuitcaseMenu client(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        return new SuitcaseMenu(id,inv,new SimpleContainer(SIZE),buf==null || !buf.isReadable() ? -1 : buf.readByte());
    }

    public static SuitcaseMenu held(int id, Inventory inv, int index) {
        ItemStack bag = inv.getItem(index);
        SimpleContainer contents = new SimpleContainer(SIZE) {
            @Override public boolean stillValid(Player p) {
                return p==inv.player && !bag.isEmpty() && inv.getItem(index)==bag;
            }
        };
        bag.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).copyInto(contents.getItems());
        // Save on each change, including a disconnect or a drop before the close packet.
        contents.addListener(c -> {
            if (contents.stillValid(inv.player)) {
                bag.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents.getItems()));
                inv.setChanged();
            }
        });
        return new SuitcaseMenu(id,inv,contents,index);
    }

    SuitcaseMenu(int id, Inventory inv, Container contents, int locked) {
        super(Suitcase.MENU.get(),id);
        checkContainerSize(contents,SIZE);
        this.storage = contents;
        this.locked = locked;
        storage.startOpen(inv.player);
        for (int i=0;i<SIZE;i++) addSlot(new ShulkerBoxSlot(contents,i,17+18*(i%8),20+18*(i/8)));
        for (int i=9;i<36;i++) addSlot(new Slot(inv,i,8+18*(i%9),124+18*((i-9)/9)));
        for (int i=0;i<9;i++) {
            int x = 8+18*i;
            addSlot(i!=locked ? new Slot(inv,i,x,182) : new Slot(inv,i,x,182) {
                @Override public boolean mayPickup(Player p) { return false; }
                @Override public boolean mayPlace(ItemStack s) { return false; }
            });
        }
    }
    @Override public boolean stillValid(Player p) { return storage.stillValid(p); }
    boolean views(Container container) { return storage == container; }
    @Override public void removed(Player player) {
        super.removed(player);
        storage.stopOpen(player);
    }
    @Override public void clicked(int slot, int button, ClickType type, Player p) {
        if (!stillValid(p) || locked>=0 && (type==ClickType.SWAP && button==locked
                || locked<9 && slot==SIZE+27+locked)) return;
        super.clicked(slot,button,type,p);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index<SIZE) {
            if (!moveItemStackTo(stack,SIZE,slots.size(),true)) return ItemStack.EMPTY;
        } else if (!stack.canFitInsideContainerItems() || !moveItemStackTo(stack,0,SIZE,false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }
}
