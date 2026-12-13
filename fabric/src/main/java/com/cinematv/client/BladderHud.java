package com.cinematv.client;

import net.minecraft.client.Minecraft;

/** Petite jauge de vessie à gauche des cœurs, visible seulement après avoir bu. */
public final class BladderHud {
    public static volatile float level;
    public static volatile boolean active;

    private BladderHud() {}

    /** Fabric : appelé par HudRenderCallback. */
    public static void render(net.minecraft.client.gui.GuiGraphics g) {
        {
            var mc = Minecraft.getInstance();
            int w = g.guiWidth(), h = g.guiHeight();
            if (!active || mc.options.hideGui || mc.player == null || mc.player.isSpectator() || mc.gameMode == null
                    || !mc.gameMode.canHurtPlayer()) return;
            int x = w / 2 - 91 - 12, y = h - 39 - 9, bh = 18;
            float f = Math.min(1, level / 100f);
            boolean full = f >= 1;
            boolean blink = full && (mc.player.tickCount / 5) % 2 == 0;
            g.fill(x - 1, y - 1, x + 8, y + bh + 1, blink ? 0xFFFF3030 : 0xFF202020);
            g.fill(x, y, x + 7, y + bh, 0xFF5A5A5A);
            int fh = Math.round(bh * f);
            int col = f < 0.7f ? 0xFFF2D24B : f < 1 ? 0xFFF0A020 : 0xFFE04020;
            g.fill(x, y + bh - fh, x + 7, y + bh, col);
            g.fill(x + 1, y + bh - fh, x + 2, y + bh, 0x55FFFFFF);
            g.drawString(mc.font, "🚻", x - 1, y - 10, 0xFFFFFFFF, true);
        }
    }
}
