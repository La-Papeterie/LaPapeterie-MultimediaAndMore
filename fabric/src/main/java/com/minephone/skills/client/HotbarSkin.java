package com.minephone.skills.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import static com.minephone.skills.client.HudDraw.*;

/** Barre d'inventaire du bas de l'écran, au style du HUD ; mêmes places que celle de Minecraft. */
public final class HotbarSkin {
    private HotbarSkin() {}

    private static float sel;
    private static long last;

    /** Remplace un morceau de widgets.png, reconnu à sa largeur ; faux si ce n'en est pas un de la barre. */
    public static boolean draw(GuiGraphics g, int x, int y, int w) {
        switch (w) {
            case 182 -> {
                round(g, x, y, 182, 22, 6, SkillHud.PANEL);
                for (int i = 0; i < 9; i++) round(g, x + 2 + i * 20, y + 2, 18, 18, 4, 0x16FFFFFF);
            }
            case 24 -> { // case choisie : glisse vers sa place
                long now = System.currentTimeMillis();
                float dt = (now - last) / 1000f;
                last = now;
                sel = dt > 0.5f ? x : Mth.lerp(1 - (float) Math.exp(-dt * 28), sel, x);
                round(g, sel + 1, y + 1, 22, 22, 6.5f, 0x38FFFFFF);
                round(g, sel + 2, y + 2, 20, 20, 5.5f, 0xFFFFFFFF, 0xFFB4C0D2);
                round(g, sel + 3.2f, y + 3.2f, 17.6f, 17.6f, 4.5f, 0xFF333D4E, 0xFF1A202B);
            }
            case 29 -> { // main secondaire : objet à 3 px du bord gauche (main gauche) ou à 10 px
                boolean left = x < g.guiWidth() / 2;
                float cx = x + (left ? 0 : 7);
                round(g, cx, y + 1, 22, 22, 6, SkillHud.PANEL);
                round(g, cx + 2, y + 3, 18, 18, 4, 0x16FFFFFF);
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
