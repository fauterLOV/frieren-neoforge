package com.mak.frieren.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The player's own mana pool on the HUD: a slim pale-blue bar with a bright
 * head and the numbers, in the calm white-blue palette of Frieren's mana.
 * Drawn at the top-left corner; hidden in spectator mode and with F1.
 */
public final class ManaHud implements LayeredDraw.Layer {
    public static final ManaHud INSTANCE = new ManaHud();
    /** How many frames the bar has been drawn; the client smoke test checks it. */
    public static volatile int drawn;
    public static volatile float lastShownMana = -1.0F;
    public static volatile float lastShownMax = -1.0F;

    private static final int BAR_W = 96;
    private static final int BAR_H = 4;

    private ManaHud() {}

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        if (!ClientMana.ready()) return;
        float cur = ClientMana.mana, max = ClientMana.max;
        lastShownMana = cur;
        lastShownMax = max;
        drawn++;

        int x = 8, y = 8;
        float ratio = Mth.clamp(cur / max, 0.0F, 1.0F);
        int fill = Math.round(BAR_W * ratio);

        // Label + numbers
        Component label = Component.translatable("frieren.mana.hud");
        String value = Math.round(cur) + " / " + Math.round(max);
        int textY = y + 1;
        g.drawString(mc.font, label, x, textY, 0xFFDCEBFF, true);
        int valueX = x + BAR_W - mc.font.width(value);
        g.drawString(mc.font, value, valueX, textY, 0xFFEAF4FF, true);

        int barY = y + mc.font.lineHeight + 3;
        // Dark translucent trough with a thin blue frame
        g.fill(x - 1, barY - 1, x + BAR_W + 1, barY + BAR_H + 1, 0x88101828);
        g.fill(x, barY, x + BAR_W, barY + BAR_H, 0x66101828);
        if (fill > 0) {
            // Pale blue to white gradient across the filled part, drawn in 1px columns
            for (int i = 0; i < fill; i++) {
                float t = (float) i / Math.max(1, BAR_W - 1);
                int r = (int) Mth.lerp(t, 150, 236);
                int gr = (int) Mth.lerp(t, 208, 248);
                int b = 255;
                int a = 235;
                g.fill(x + i, barY, x + i + 1, barY + BAR_H, (a << 24) | (r << 16) | (gr << 8) | b);
            }
            // Bright head of the mana thread
            int headX = x + fill - 1;
            g.fill(headX, barY - 1, Math.min(x + BAR_W, headX + 2), barY + BAR_H + 1, 0xCCFFFFFF);
            if (fill < BAR_W) {
                g.fill(x + fill, barY, Math.min(x + BAR_W, x + fill + 1), barY + BAR_H, 0x55FFFFFF);
            }
        }
        // Subtle glow line above the bar
        g.fill(x, barY - 2, x + BAR_W, barY - 1, 0x335FB8FF);
    }
}
