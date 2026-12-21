package com.minephone.client;

import com.minephone.client.gui.Apps;
import com.minephone.client.gui.PhoneScreen;
import com.minephone.client.gui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.Deque;

/** Notifications façon iOS en haut de l'écran de jeu, et bandeau d'appel. */
public final class Banners {
    private record Banner(String app, String title, String text, long at) {}

    private static final Deque<Banner> QUEUE = new ArrayDeque<>();
    private static final long LIFE = 4500;

    private Banners() {}

    public static void push(String app, String title, String text) {
        QUEUE.addLast(new Banner(app, title, text, 0));
        while (QUEUE.size() > 5) QUEUE.removeFirst();
    }

    public static void render(GuiGraphics g, int w, int h) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        int bw = Math.min(260, w - 20), bx = (w - bw) / 2;
        // Bandeau d'appel permanent si le téléphone est rangé.
        if (!ClientPhone.callState.isEmpty() && !(mc.screen instanceof PhoneScreen)) {
            String txt = switch (ClientPhone.callState) {
                case "in" -> "Appel entrant : " + ClientPhone.callName();
                case "out" -> "Appel de " + ClientPhone.callName() + "…";
                default -> ClientPhone.callName() + "  " + Ui.duration(System.currentTimeMillis() - ClientPhone.callSince);
            };
            int y = 6;
            Ui.roundRect(g, bx, y, bw, 26, 13, 0xF0101012);
            Ui.circle(g, bx + 13, y + 13, 8, ClientPhone.callState.equals("in") ? 0xFF34C759 : 0xFF34C759);
            g.drawCenteredString(font, "☎", bx + 13, y + 9, 0xFFFFFFFF);
            g.drawString(font, Ui.clip(font, txt, bw - 90), bx + 26, y + 5, 0xFFFFFFFF);
            g.drawString(font, "Touche " + ClientSetup.keyName() + " : ouvrir", bx + 26, y + 15, 0xFF9A9A9F);
            if (ClientPhone.callState.equals("active")) {
                int lv = (int) (VoiceClient.level * 30);
                for (int i = 0; i < 5; i++)
                    g.fill(bx + bw - 40 + i * 6, y + 18 - Math.min(10, lv * (i + 1) / 5), bx + bw - 36 + i * 6, y + 18, 0xFF34C759);
            }
            return;
        }
        // Petit indicateur de musique en arrière-plan, téléphone rangé
        if (BackgroundMedia.playing() && !(mc.screen instanceof PhoneScreen)) {
            var e = BackgroundMedia.all().values().iterator().next();
            String s = (e.paused ? "❚❚ " : "♪ ") + com.minephone.client.gui.Apps.name(e.app);
            int tw = font.width(s) + 12;
            Ui.roundRect(g, w - tw - 6, 6, tw, 14, 7, 0xC0101012);
            g.drawString(font, s, w - tw, 9, e.paused ? 0xFFB0B0B8 : 0xFFFF4D6A, false);
        }
        // Guidage GPS téléphone rangé
        if (Gps.active && !(mc.screen instanceof PhoneScreen)) {
            int[] t = Gps.nextTurn();
            if (t != null) {
                String arrow = t[1] == -1 ? "↰" : t[1] == 1 ? "↱" : t[1] == 2 ? "⚑" : t[1] == 3 ? "⟳" : "↑";
                String l1 = Gps.distanceText(Gps.distTo(t[0])), l2 = Gps.durationText(Gps.remaining()) + " · " + Gps.distanceText(Gps.remaining());
                int gw = Math.max(font.width(l1), font.width(l2)) + 36;
                Ui.roundRect(g, 6, 30, gw, 26, 8, 0xE00F7B4F);
                Ui.scaled(g, arrow, 18, 34, 1.8f, 0xFFFFFFFF, true);
                g.drawString(font, l1, 30, 34, 0xFFFFFFFF, false);
                g.drawString(font, l2, 30, 45, 0xFFD8F5E6, false);
            }
            int ms = Math.min(110, h / 3);
            com.minephone.client.gui.apps.GpsApp.renderMini(g, 8, h - ms - Math.max(8, com.minephone.skills.client.SkillHud.height() + 4), ms);
        }
        Banner b = QUEUE.peekFirst();
        if (b == null) return;
        long now = System.currentTimeMillis();
        if (b.at() == 0) {
            QUEUE.removeFirst();
            b = new Banner(b.app(), b.title(), b.text(), now);
            QUEUE.addFirst(b);
        }
        long age = now - b.at();
        if (age > LIFE) {
            QUEUE.removeFirst();
            return;
        }
        float slide = Math.min(1, Math.min(age, LIFE - age) / 250f);
        int y = (int) (-40 + 46 * slide);
        boolean dark = ClientPhone.dark();
        Ui.roundRect(g, bx, y, bw, 34, 10, dark ? 0xF02C2C2E : 0xF0F2F2F7);
        Apps.drawIcon(g, b.app(), bx + 6, y + 6, 22);
        int fg = dark ? 0xFFFFFFFF : 0xFF000000;
        g.drawString(font, Ui.clip(font, b.title(), bw - 80), bx + 34, y + 7, fg, false);
        g.drawString(font, "maintenant", bx + bw - 6 - font.width("maintenant"), y + 7, 0xFF8E8E93, false);
        g.drawString(font, Ui.clip(font, b.text(), bw - 42), bx + 34, y + 19, dark ? 0xFFD0D0D0 : 0xFF3A3A3C, false);
    }
}
