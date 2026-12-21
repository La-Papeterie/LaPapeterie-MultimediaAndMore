package com.minephone.skills.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import static com.minephone.skills.client.HudDraw.*;
import static com.minephone.skills.client.SkillHud.*;

/** Inventaire du joueur au style du HUD. Les cases gardent leur place (Trinkets, JEI… s'y accrochent). */
public final class InventorySkin {
    private InventorySkin() {}

    private static final int GAP = 4;

    /** Largeur de la fiche du personnage à gauche de l'inventaire, 0 s'il n'y a pas la place. */
    public static int cardWidth(int left) {
        int w = Math.min(96, left - GAP - 4);
        return w < 56 ? 0 : w;
    }

    public static boolean onCard(double mx, double my, int left, int top) {
        int w = cardWidth(left);
        return w > 0 && mx >= left - GAP - w && mx < left && my >= top && my < top + 166;
    }

    /** Petit panneau opaque (saisie du chat, effets de potion). */
    public static void bar(GuiGraphics g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, 5);
    }

    static void panel(GuiGraphics g, float x, float y, float w, float h, float r) {
        round(g, x - 0.75f, y - 0.75f, w + 1.5f, h + 1.5f, r + 0.75f, 0x50FFFFFF, 0x20FFFFFF);
        round(g, x, y, w, h, r, 0xF81B212C, 0xF80F131A);
    }

    public static void background(GuiGraphics g, int x, int y, AbstractContainerMenu menu, boolean card) {
        panel(g, x, y, 176, 166, 8);
        for (int i = 0; i < Math.min(46, menu.slots.size()); i++) { // au-delà : cases ajoutées par d'autres mods
            Slot s = menu.slots.get(i);
            boolean bar = i >= 36 && i < 45;
            if (i == 0) round(g, x + s.x - 3, y + s.y - 3, 22, 22, 5, 0x30FFFFFF);
            else round(g, x + s.x - 0.5f, y + s.y - 0.5f, 17, 17, 3.5f, bar ? 0x2CFFFFFF : 0x1AFFFFFF);
        }
        // flèche de fabrication
        round(g, x + 136, y + 35.2f, 9, 1.6f, 0.8f, SOFT);
        arrow(g, x + 143.5f, y + 36, 3, SOFT);
        text(g, "Fabrication", x + 98, y + 7.5f, 0.75f, SOFT, 0);
        if (card) stats(g, x + 28, y + 9);
        else round(g, x + 26, y + 8, 49, 70, 5, 0xFF313C4F, 0xFF1A202B);
    }

    /** Case survolée. */
    public static void highlight(GuiGraphics g, int x, int y) {
        round(g, x - 0.5f, y - 0.5f, 17, 17, 3.5f, 0x48FFFFFF);
    }

    /** À la place du petit aperçu : vie, armure, faim, soif. */
    private static void stats(GuiGraphics g, float x, float y) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        stat(g, x, y, HEART, 0xFFFF6B6B, Mth.ceil(p.getHealth()) + "/" + Mth.ceil(p.getMaxHealth()), p.getHealth() / p.getMaxHealth());
        stat(g, x, y + 17, SHIELD, 0xFFC4D2E0, String.valueOf(p.getArmorValue()), p.getArmorValue() / 20f);
        stat(g, x, y + 34, FOOD, 0xFFFFA23E, p.getFoodData().getFoodLevel() * 5 + " %", p.getFoodData().getFoodLevel() / 20f);
        stat(g, x, y + 51, DROP, 0xFF45B4FF, Math.round(ClientSkills.thirst) + " %", ClientSkills.thirst / 100f);
    }

    private static void stat(GuiGraphics g, float x, float y, int icon, int color, String value, float v) {
        disc(g, x + 6.5f, y + 8, 6.5f, alpha(color, 0.2f));
        icon(g, icon, x + 6.5f, y + 8, 7.5f, mix(color, WHITE, 0.3f));
        text(g, value, x + 16, y + 2.5f, 0.75f, WHITE, 0);
        round(g, x + 16, y + 11, 29, 2, 1, TRACK);
        if (v > 0.01f) round(g, x + 16, y + 11, 29 * Mth.clamp(v, 0, 1), 2, 1, color);
    }

    /** Fiche à gauche de l'inventaire. */
    public static void card(GuiGraphics g, int left, int top, float mx, float my) {
        int w = cardWidth(left);
        character(g, left - GAP - w, top, w, 166, mx, my);
    }

    /** Grand personnage sur fond éclairé, avec son nom et son niveau ; il suit la souris du regard. */
    static void character(GuiGraphics g, float x, float y, float w, float h, float mx, float my) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        panel(g, x, y, w, h, 8);
        float cx = x + w / 2, feet = y + h - 26, s = Math.min((h - 54) / 1.95f, (w - 10) / 1.2f);
        round(g, x + 4, y + 18, w - 8, h - 38, 6, 0xFF52617A, 0xFF252D3B);
        glow(g, cx, feet - s * 1.05f, w * 0.48f, s * 1.05f, 0x90C9DBF5); // lumière derrière : un skin sombre se détache aussi
        glow(g, cx, feet, s * 0.6f, s * 0.13f, 0xB0000000);
        String name = p.getGameProfile().getName();
        text(g, name, cx, y + 5, Math.min(0.95f, (w - 10) / Math.max(1, width(name, 1))), WHITE, 0.5f);

        float k = HudDraw.zoom;
        g.flush();
        g.enableScissor(Math.round((x + 4) * k), Math.round((y + 18) * k), Math.round((x + w - 4) * k), Math.round((y + h - 20) * k));
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, Math.round(cx), Math.round(feet), Math.round(s), (cx - mx) * 0.6f, (feet - s * 1.62f - my) * 0.6f, p);
        g.disableScissor();

        String lv = "Niveau " + p.experienceLevel;
        round(g, x + 6, y + h - 14, w - 12, 9, 4.5f, TRACK);
        fill(g, x + 6, y + h - 14, w - 12, 9, p.experienceProgress, 0xFF5FA832, 0xFF3F7A1C);
        text(g, lv, cx, y + h - 12.6f, 0.75f, 0xFFFFFFFF, 0.5f);
    }
}
