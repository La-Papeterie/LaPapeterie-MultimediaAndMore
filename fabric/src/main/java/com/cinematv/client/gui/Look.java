package com.cinematv.client.gui;

import net.minecraft.client.gui.GuiGraphics;

/** Petits outils de dessin partagés par les interfaces : coins arrondis, reliefs, ombres douces, lueurs. */
public final class Look {
    private Look() {}

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int s = 0; s <= 24; s += 8) {
            int ca = a >>> s & 0xFF, cb = b >>> s & 0xFF;
            r |= Math.round(ca + (cb - ca) * t) << s;
        }
        return r;
    }

    public static int alpha(int c, int a) {
        return (c & 0xFFFFFF) | (a << 24);
    }

    /** Rectangle à coins arrondis, plein. */
    public static void round(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int c) {
        roundV(g, x0, y0, x1, y1, r, c, c);
    }

    /** Rectangle à coins arrondis, dégradé vertical. */
    public static void roundV(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int top, int bottom) {
        int h = y1 - y0;
        r = Math.max(0, Math.min(r, Math.min(x1 - x0, h) / 2));
        for (int y = y0; y < y1; y++) {
            int dy = y < y0 + r ? y0 + r - y : y >= y1 - r ? y - (y1 - r - 1) : 0;
            int in = dy == 0 ? 0 : r - (int) Math.round(Math.sqrt(Math.max(0, r * r - (dy - 0.5) * (dy - 0.5))));
            g.fill(x0 + in, y, x1 - in, y + 1, mix(top, bottom, h <= 1 ? 0 : (y - y0) / (float) (h - 1)));
        }
    }

    /** Ombre douce autour d'un bloc. */
    public static void shadow(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int size) {
        for (int i = size; i > 0; i--) round(g, x0 - i, y0 - i + size / 2, x1 + i, y1 + i + size / 2, r + i, alpha(0, 34 / size + 6));
    }

    /** Panneau en relief : ombre, bord clair en haut, dégradé, filet intérieur. */
    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int base) {
        shadow(g, x0, y0, x1, y1, r, 3);
        round(g, x0, y0, x1, y1, r, mix(base, 0xFF000000, 0.55f));
        roundV(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, r - 1, mix(base, 0xFFFFFFFF, 0.10f), mix(base, 0xFF000000, 0.18f));
        g.fill(x0 + r, y0 + 1, x1 - r, y0 + 2, mix(base, 0xFFFFFFFF, 0.22f));
    }

    /** Creux (fente, écran encastré). */
    public static void inset(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int base) {
        round(g, x0, y0, x1, y1, r, mix(base, 0xFF000000, 0.6f));
        roundV(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, r - 1, mix(base, 0xFF000000, 0.35f), base);
        g.fill(x0 + r, y1 - 1, x1 - r, y1, mix(base, 0xFFFFFFFF, 0.12f));
    }

    /** Lueur colorée (LED, pad allumé). */
    public static void glow(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int c, int size) {
        for (int i = size; i > 0; i--) round(g, x0 - i, y0 - i, x1 + i, y1 + i, r + i, alpha(c, 70 / size));
    }

    /** Disque avec éclairage venant d'en haut à gauche (bouton métal). */
    public static void sphereDisc(GuiGraphics g, int cx, int cy, int r, int base) {
        for (int dy = -r; dy <= r; dy++) {
            int w = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            for (int dx = -w; dx <= w; dx += 1) {
                int x0 = dx;
                // regroupe par bandes de 2 px pour limiter le nombre de remplissages
                int x1 = Math.min(w, dx + 1);
                float l = 0.5f - (dx * 0.35f + dy * 0.6f) / (r * 2f);
                g.fill(cx + x0, cy + dy, cx + x1 + 1, cy + dy + 1, l > 0.5f ? mix(base, 0xFFFFFFFF, (l - 0.5f) * 0.9f) : mix(base, 0xFF000000, (0.5f - l) * 0.9f));
                dx = x1;
            }
        }
    }

    // ---------- charte commune des menus de réglage ----------
    public static final int BLUE = 0xFF4FA3FF, GOLD = 0xFFFFD54F, PINK = 0xFFFF4FD8, ORANGE = 0xFFF57C00, GREEN = 0xFF66FF66;
    public static final int TEXT = 0xFFE8ECF4, LABEL = 0xFFAEB6C8, MUTED = 0xFF7A859C, ERROR = 0xFFE57373;
    private static final int CARD = 0xFF161B26;

    /** Fond de menu : dégradé sombre et vignette. {@code seeThrough} laisse voir le monde (zones, éclairages réglés en direct). */
    public static void backdrop(GuiGraphics g, int w, int h, boolean seeThrough) {
        int a = seeThrough ? 0x70 : 0xE6;
        g.fillGradient(0, 0, w, h, alpha(0x0E1320, a), alpha(0x05070C, a));
        int v = Math.max(8, Math.min(w, h) / 10);
        for (int i = 0; i < v; i++) {
            int c = alpha(0, (int) (seeThrough ? 2 : 4) * (v - i) / v * 6);
            g.fill(0, i, w, i + 1, c);
            g.fill(0, h - 1 - i, w, h - i, c);
        }
    }

    /** Bandeau de titre : titre dans la couleur du menu, sous-titre discret, filet d'accent. Renvoie le bas du bandeau. */
    public static int header(GuiGraphics g, net.minecraft.client.gui.Font font, int w, String title, String sub, int accent) {
        int h = sub == null || sub.isEmpty() ? 24 : 36;
        g.fillGradient(0, 0, w, h, 0xF0141A28, 0xF00C111B);
        g.fill(0, h, w, h + 1, alpha(accent, 0x90));
        int tw = font.width(title);
        g.fill(w / 2 - tw / 2 - 12, h - 1, w / 2 + tw / 2 + 12, h + 1, accent);
        g.drawCenteredString(font, title, w / 2, 8, accent);
        if (h > 24) g.drawCenteredString(font, GuiFitText.fit(font, sub, w - 20), w / 2, 21, LABEL);
        return h + 1;
    }

    /** Carte en relief derrière les réglages d'un menu (boutons, champs, curseurs), d'après leur emprise. */
    public static void card(GuiGraphics g, java.util.List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children, int minY) {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
        for (var c : children) {
            if (!(c instanceof net.minecraft.client.gui.components.AbstractWidget wd) || !wd.visible) continue;
            if (wd.getY() < minY) continue;
            x0 = Math.min(x0, wd.getX()); y0 = Math.min(y0, wd.getY());
            x1 = Math.max(x1, wd.getX() + wd.getWidth()); y1 = Math.max(y1, wd.getY() + wd.getHeight());
        }
        if (x0 == Integer.MAX_VALUE) return;
        panel(g, x0 - 10, y0 - 10, x1 + 10, y1 + 10, 6, CARD);
    }

    /** Ligne d'aide en bas de l'écran, dans une pastille. */
    public static void footer(GuiGraphics g, net.minecraft.client.gui.Font font, int w, int y, String text, int color) {
        String s = GuiFitText.fit(font, text, w - 30);
        int tw = font.width(s);
        round(g, w / 2 - tw / 2 - 8, y - 4, w / 2 + tw / 2 + 8, y + 12, 6, 0xC0101520);
        g.drawCenteredString(font, s, w / 2, y, color);
    }

    /** Coupe un texte trop long avec « … ». */
    static final class GuiFitText {
        static String fit(net.minecraft.client.gui.Font font, String s, int max) {
            if (font.width(s) <= max) return s;
            while (!s.isEmpty() && font.width(s + "…") > max) s = s.substring(0, s.length() - 1);
            return s + "…";
        }
    }

    /** Fond de châssis brossé (lignes fines horizontales). */
    public static void brushed(GuiGraphics g, int x0, int y0, int x1, int y1, int top, int bottom) {
        g.fillGradient(x0, y0, x1, y1, top, bottom);
        for (int y = y0; y < y1; y += 2) {
            int n = (y * 73 ^ y * 151) & 7;
            g.fill(x0, y, x1, y + 1, alpha(n > 4 ? 0xFFFFFF : 0x000000, 6 + n));
        }
    }
}
