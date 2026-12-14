package com.mak.frieren.client;

import com.mak.frieren.luggage.SuitcaseMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class SuitcaseScreen extends AbstractContainerScreen<SuitcaseMenu> {
    SuitcaseScreen(SuitcaseMenu menu, Inventory inv, Component title) {
        super(menu,inv,title);
        imageHeight = 207;
        inventoryLabelY = 112;
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
        int l=leftPos, t=topPos;
        g.fill(l,t,l+176,t+207,0xff271a20);
        g.fill(l+1,t+1,l+175,t+206,0xff966044);
        g.fill(l+3,t+3,l+173,t+204,0xff4b2c27);
        g.fill(l+5,t+5,l+171,t+109,0xff684032);
        g.fill(l+5,t+110,l+171,t+201,0xffdbc6a3);
        for (int i=0;i<2;i++) {
            int bx=l+7+155*i;
            g.fill(bx,t+2,bx+7,t+5,0xffedc071);
            g.fill(bx,t+202,bx+7,t+205,0xffedc071);
            g.fill(bx,t+103,bx+7,t+112,0xff342328);
            g.fill(bx+1,t+104,bx+6,t+111,0xffda9b4b);
            g.fill(bx+1,t+105,bx+6,t+107,0xffffdf91);
        }
        for (var slot : menu.slots) {
            int sx=l+slot.x, sy=t+slot.y;
            boolean bag=slot.index<40;
            g.fill(sx-1,sy-1,sx+17,sy+17,bag ? 0xffaf784f : 0xfffbe8bf);
            g.fill(sx-1,sy-1,sx+16,sy+16,bag ? 0xff2c1c1b : 0xff675348);
            g.fill(sx,sy,sx+16,sy+16,bag ? 0xff50302a : 0xff99846e);
        }
    }
    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        String name = font.plainSubstrByWidth(title.getString(),155);
        g.drawString(font,name,(imageWidth-font.width(name))/2,8,0xfffee1a2,false);
        g.drawString(font,playerInventoryTitle,inventoryLabelX,inventoryLabelY,0xff453325,false);
    }
    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
    }
}
