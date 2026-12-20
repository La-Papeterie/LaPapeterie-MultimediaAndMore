package com.minephone.client.gui;

import com.minephone.MinePhone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import com.cinematv.client.gui.Look;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Mise à jour d'un logiciel (table de DJ, ordinateur), comme celle de MineOS sur le téléphone : à la première ouverture
 * après une nouvelle version du mod, téléchargement, installation sur écran noir, puis ses nouveautés à lui
 * ({@code <id>_nouveautes.txt}). Vue une seule fois par version, mémorisée chez le joueur.
 */
public final class SoftwareUpdate {
    private static final long DL = 2600, INSTALL = 2000;
    private long start;
    private int scroll;
    private boolean done;
    private final String id, name;
    private final int accent;
    private final List<String> news;
    private final String version = com.minephone.Plat.version(MinePhone.MODID);

    private SoftwareUpdate(String id, String name, int accent) {
        this.id = id;
        this.name = name;
        this.accent = accent;
        this.news = lines(id);
    }

    private Path mark() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("multimedia").resolve(id + "_version.txt");
    }

    /** Écran de mise à jour si cette version n'a jamais été vue pour ce logiciel (sinon null). id : "dj", "pc"… */
    public static SoftwareUpdate pending(String id, String name, int accent) {
        SoftwareUpdate u = new SoftwareUpdate(id, name, accent);
        try {
            if (Files.exists(u.mark()) && Files.readString(u.mark()).trim().equals(u.version)) return null;
        } catch (Exception ignored) {}
        return u.news.isEmpty() ? null : u;
    }

    private static List<String> lines(String id) {
        List<String> out = new ArrayList<>();
        try (var in = Minecraft.getInstance().getResourceManager().open(new ResourceLocation(MinePhone.MODID, id + "_nouveautes.txt"));
             var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) if (!l.isBlank()) out.add(l.trim());
        } catch (Exception ignored) {}
        return out;
    }

    public boolean done() {
        return done;
    }

    private void finish() {
        done = true;
        try {
            Files.createDirectories(mark().getParent());
            Files.writeString(mark(), version);
        } catch (Exception ignored) {}
    }

    private int[] button(int w, int h) {
        return new int[]{w / 2 - 50, h - 34, 100, 18};
    }

    public void render(GuiGraphics g, int w, int h, int mx, int my) {
        if (start == 0) start = System.currentTimeMillis();
        long t = System.currentTimeMillis() - start;
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // par-dessus les fenêtres des platines
        g.fill(0, 0, w, h, 0xF2080A0E);
        int cx = w / 2, cy = h / 2;
        if (t < DL) { // téléchargement
            float f = t / (float) DL;
            g.drawCenteredString(font, "Mise à jour : " + name, cx, cy - 30, 0xFFFFFFFF);
            g.drawCenteredString(font, "Multimédia and More " + version, cx, cy - 18, 0xFF9AA3B5);
            Look.round(g, cx - 80, cy, cx + 80, cy + 6, 3, 0xFF2A3040);
            Look.round(g, cx - 80, cy, cx - 80 + Math.max(6, (int) (160 * f)), cy + 6, 3, accent);
            g.drawCenteredString(font, "Téléchargement… " + (int) (f * 100) + " %", cx, cy + 14, 0xFF9AA3B5);
        } else if (t < DL + INSTALL) { // installation : écran noir, logo qui pulse, platine qui tourne
            g.fill(0, 0, w, h, 0xFF000000);
            float a = (float) (0.5 + 0.5 * Math.sin(t / 180.0));
            int col = ((int) (80 + 175 * a) << 24) | 0xFFFFFF;
            double ang = t / 120.0;
            for (int i = 0; i < 12; i++) {
                double b = ang + i * Math.PI / 6;
                int x = cx + (int) (Math.cos(b) * 14), y = cy - 6 + (int) (Math.sin(b) * 14);
                g.fill(x - 1, y - 1, x + 1, y + 1, (((i * 20) + 40) << 24) | (accent & 0xFFFFFF));
            }
            g.drawCenteredString(font, name, cx, cy - 10, col);
            float f = (t - DL) / (float) INSTALL;
            g.fill(cx - 40, cy + 22, cx - 40 + (int) (80 * f), cy + 23, 0xFFFFFFFF);
        } else { // nouveautés
            g.drawCenteredString(font, name + " à jour", cx, 20, 0xFFFFFFFF);
            g.drawCenteredString(font, "Nouveautés de la " + version, cx, 32, accent);
            int top = 50, bottom = h - 44, y = top - scroll, tw = Math.min(360, w - 40), x = cx - tw / 2;
            g.enableScissor(0, top, w, bottom);
            for (String l : news)
                for (var line : font.split(net.minecraft.network.chat.Component.literal(l.startsWith("-") ? "•" + l.substring(1) : l), tw)) {
                    g.drawString(font, line, x, y, 0xFFE0E4EC);
                    y += 11;
                }
            g.disableScissor();
            scrollMax = Math.max(0, y + scroll - bottom);
            int[] b = button(w, h);
            boolean hov = mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
            Look.round(g, b[0], b[1], b[0] + b[2], b[1] + b[3], 5, hov ? 0xFFFFFFFF : accent);
            g.drawCenteredString(font, "Continuer", cx, b[1] + 5, 0xFF0C0E12);
        }
        g.pose().popPose();
    }

    private int scrollMax;

    /** Toute la souris est pour l'écran de mise à jour tant qu'il est là. */
    public void click(double mx, double my, int w, int h) {
        if (System.currentTimeMillis() - start < DL + INSTALL) return;
        int[] b = button(w, h);
        if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) finish();
    }

    public void scroll(double d) {
        scroll = Math.max(0, Math.min(scrollMax, scroll - (int) (d * 12)));
    }
}
