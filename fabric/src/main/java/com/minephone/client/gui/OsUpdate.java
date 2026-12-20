package com.minephone.client.gui;

import com.minephone.MinePhone;
import com.minephone.client.ClientPhone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * « Mise à jour logicielle » façon iPhone : à chaque nouvelle version du mod, le téléphone propose (et impose)
 * l'installation de la nouvelle version de MineOS, avec téléchargement, installation sur écran noir, puis
 * la page des nouveautés. Vue une seule fois par version (mémorisée dans les réglages du téléphone).
 */
public final class OsUpdate {
    private OsUpdate() {}

    private static String modVersion;
    private static List<String> news;
    private static int step; // 0 proposition, 1 téléchargement, 2 installation, 3 nouveautés
    static long t0;
    private static int scroll, maxScroll;

    /** Molette sur la page des nouveautés. */
    public static boolean scroll(double d) {
        if (step != 3) return false;
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (d * 18)));
        return true;
    }

    public static String modVersion() {
        if (modVersion == null) {
            modVersion = java.util.Optional.of(com.minephone.Plat.version(MinePhone.MODID))
                    .orElse("0.0.0");
        }
        return modVersion;
    }

    /** MinePhone 2.42.0 → MineOS 42.0 ; Multimédia 1.0.24 → MineOS 43.24 (la suite). */
    private static String mineOs(String v) {
        String[] p = v.split("\\.");
        if (p.length < 3) return "MineOS " + v;
        if (p[0].equals("1")) return "MineOS " + (43 + parse(p[1])) + "." + p[2];
        return "MineOS " + p[1] + "." + p[2];
    }

    /** Version de MineOS affichée (ex. mod 2.20.2 → MineOS 20.2). */
    public static String osVersion() {
        return mineOs(modVersion());
    }

    /** Version installée sur ce téléphone (celle qu'il affiche dans Réglages). */
    public static String installed() {
        String s = ClientPhone.settings().getString("osSeen");
        if (s.isEmpty()) return osVersion();
        return mineOs(s);
    }

    private static String logged;

    /** Téléphone pas encore à jour : vrai dès que la version du mod (ou ses nouveautés) a changé. */
    public static boolean pending() {
        if (ClientPhone.id == null) return false; // téléphone pas encore reçu du serveur
        if (Setup.pending()) return false; // téléphone neuf : la première configuration installe MineOS
        String seen = ClientPhone.settings().getString("osSeen");
        boolean p = !seen.equals(modVersion()) || !ClientPhone.settings().getString("osNews").equals(newsKey());
        String l = seen + "|" + p;
        if (!l.equals(logged)) {
            logged = l;
            MinePhone.LOGGER.info("MineOS : installé {} / mod {} → mise à jour {}", seen, modVersion(), p ? "proposée" : "non");
        }
        return p;
    }

    private static String newsKey() {
        return newsKeyPublic();
    }

    private static List<String> lines(String file) {
        List<String> out = new ArrayList<>();
        try (var in = Minecraft.getInstance().getResourceManager()
                .open(new ResourceLocation(MinePhone.MODID, file));
             var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) if (!l.isBlank()) out.add(l.trim());
        } catch (Exception ignored) {}
        return out;
    }

    /** Multimédia and More repart de 1.0.0 : ses versions viennent après celles de MinePhone (2.x). */
    private static String norm(String v) {
        return v.startsWith("1.") ? "3." + v.substring(2) : v;
    }

    private static int cmp(String a, String b) {
        String[] x = norm(a).split("[.]"), y = norm(b).split("[.]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int u = i < x.length ? parse(x[i]) : 0, v = i < y.length ? parse(y[i]) : 0;
            if (u != v) return Integer.compare(u, v);
        }
        return 0;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private static String newsFor;

    /**
     * Nouveautés à afficher : celles de cette version, ou, si le téléphone a sauté des mises à jour
     * (joueur absent), le résumé de toutes les versions manquées (historique.txt).
     */
    private static List<String> news() {
        String seen = ClientPhone.settings().getString("osSeen");
        if (news != null && seen.equals(newsFor)) return news;
        newsFor = seen;
        if (!seen.isEmpty() && cmp(seen, modVersion()) < 0) {
            List<String> all = new ArrayList<>();
            int versions = 0;
            boolean take = false;
            for (String l : lines("historique.txt")) {
                if (l.startsWith("#")) {
                    String v = l.substring(1).trim();
                    take = cmp(v, seen) > 0 && cmp(v, modVersion()) <= 0;
                    if (take) {
                        versions++;
                        all.add("Version " + v);
                    }
                } else if (take) all.add(l.startsWith("-") ? l : "- " + l);
            }
            if (versions >= 2) {
                all.add(0, versions + " mises à jour manquées depuis la " + seen + " :");
                news = all;
                return news;
            }
        }
        news = baseNews();
        return news;
    }

    private static List<String> base;

    private static List<String> baseNews() {
        if (base != null) return base;
        base = lines("nouveautes.txt");
        if (base.isEmpty()) base.add("Améliorations et corrections.");
        return base;
    }

    public static String newsKeyPublic() {
        return Integer.toHexString(baseNews().hashCode());
    }

    private static void finish() {
        ClientPhone.settings().putString("osSeen", modVersion());
        ClientPhone.settings().putString("osNews", newsKey());
        ClientPhone.saveSettings();
        step = 0;
    }

    /** Installation (proposition, téléchargement, écran noir) pour la première configuration : true une fois finie. */
    public static boolean renderInstall(PhoneScreen os, GuiGraphics g, int x, int y, int w, int h) {
        installOnly = true;
        render(os, g, x, y, w, h);
        installOnly = false;
        if (step == 3) {
            step = 0;
            return true;
        }
        return false;
    }

    private static boolean installOnly;

    public static void render(PhoneScreen os, GuiGraphics g, int x, int y, int w, int h) {
        var font = Ui.font();
        long now = System.currentTimeMillis();
        int top = y + 22;
        if (step == 2) {
            // Installation : écran noir, logo, barre de progression
            g.fill(x, y, x + w, y + h, 0xFF000000);
            float p = Math.min(1f, (now - t0) / 7000f);
            int cx = x + w / 2, cy = y + h / 2 - 20;
            Ui.circle(g, cx, cy, 14, 0xFFFFFFFF);
            Ui.circle(g, cx + 6, cy - 8, 6, 0xFF000000);
            g.fill(cx - 2, cy - 22, cx + 3, cy - 15, 0xFFFFFFFF);
            int bw = w / 2, bx = cx - bw / 2, by = cy + 40;
            Ui.roundRect(g, bx, by, bw, 4, 2, 0xFF3A3A3C);
            Ui.roundRect(g, bx, by, Math.max(4, (int) (bw * p)), 4, 2, 0xFFFFFFFF);
            if (p >= 1) {
                step = 3;
                scroll = 0;
            }
            return;
        }
        g.fill(x, y, x + w, y + h, Ui.bg());
        int fg = Ui.fg(), sub = Ui.sub();
        if (step == 3) {
            Ui.scaled(g, "§lNouveautés", x + 10, top, 1.4f, fg, false);
            Ui.scaled(g, osVersion(), x + 10, top + 16, 0.8f, sub, false);
            int ly = top + 30 - scroll;
            os.pushClip(g, x, top + 28, x + w, y + h - 40);
            for (String l : news()) {
                boolean bullet = l.startsWith("-");
                String t = bullet ? l.substring(1).trim() : l;
                List<String> lines = Ui.wrap(font, t, (int) ((w - 30) / 0.75f));
                if (bullet) Ui.circle(g, x + 13, ly + 3, 2, Ui.BLUE);
                for (String s : lines) {
                    Ui.scaled(g, bullet ? s : "§l" + s, x + (bullet ? 20 : 10), ly, 0.75f, fg, false);
                    ly += 9;
                }
                ly += 4;
            }
            os.popClip(g);
            int total = ly + scroll - (top + 30), view = (y + h - 40) - (top + 28);
            maxScroll = Math.max(0, total - view);
            if (scroll > maxScroll) scroll = maxScroll;
            if (total > view) {
                // barre de défilement
                int th = Math.max(16, view * view / total), ty = top + 28 + (view - th) * scroll / Math.max(1, maxScroll);
                Ui.roundRect(g, x + w - 5, top + 28, 3, view, 1, Ui.dark() ? 0x33FFFFFF : 0x22000000);
                Ui.roundRect(g, x + w - 5, ty, 3, th, 1, Ui.dark() ? 0xAAFFFFFF : 0x88000000);
                os.hit(x, top + 28, w, 30, () -> scroll = Math.max(0, scroll - 30));
                os.hit(x, y + h - 70, w, 30, () -> scroll = Math.min(maxScroll, scroll + 30));
            }
            Ui.roundRect(g, x + 10, y + h - 34, w - 20, 20, 10, Ui.BLUE);
            Ui.centered(g, "§lContinuer", x + w / 2, y + h - 28, 0xFFFFFFFF);
            os.hit(x + 10, y + h - 34, w - 20, 20, OsUpdate::finish);
            return;
        }
        // Page « Mise à jour logicielle »
        Ui.scaled(g, installOnly ? "§lInstallation de MineOS" : "§lMise à jour logicielle", x + w / 2f, top, 0.9f, fg, true);
        int cy = top + 22;
        Ui.roundRect(g, x + 8, cy, w - 16, 112, 10, Ui.card());
        // Icône (engrenage stylisé)
        Ui.roundRect(g, x + 16, cy + 8, 26, 26, 7, 0xFF8E8E93);
        Ui.circle(g, x + 29, cy + 21, 8, 0xFFE5E5EA);
        Ui.circle(g, x + 29, cy + 21, 4, 0xFF8E8E93);
        float ts = Math.min(0.8f, (w - 60) / (float) font.width("§lNouvelle mise à jour"));
        Ui.scaled(g, installOnly ? "§lMineOS" : "§lNouvelle mise à jour", x + 48, cy + 9, ts, fg, false);
        Ui.scaled(g, osVersion(), x + 48, cy + 19, 0.75f, fg, false);
        Ui.scaled(g, "La Papeterie · 1,4 Go", x + 48, cy + 28, 0.6f, sub, false);
        int ly = cy + 42;
        int n = 0;
        outer:
        for (String l : news()) {
            String t = l.startsWith("-") ? "• " + l.substring(1).trim() : l;
            for (String s : Ui.wrap(font, t, (int) ((w - 32) / 0.6f))) {
                if (n >= 6) break outer;
                Ui.scaled(g, s, x + 16, ly, 0.6f, fg, false);
                ly += 8;
                n++;
            }
        }
        Ui.scaled(g, installOnly ? "Installation requise pour utiliser le téléphone." : "Mise à jour requise pour utiliser le téléphone.", x + 16, cy + 100, 0.55f, sub, false);
        int by = cy + 122;
        if (step == 0) {
            Ui.roundRect(g, x + 10, by, w - 20, 20, 10, Ui.BLUE);
            float bs = Math.min(0.85f, (w - 36) / (float) font.width("§lTélécharger et installer"));
            Ui.scaled(g, "§lTélécharger et installer", x + w / 2f, by + 10 - 4 * bs, bs, 0xFFFFFFFF, true);
            os.hit(x + 10, by, w - 20, 20, () -> {
                step = 1;
                t0 = System.currentTimeMillis();
            });
        } else {
            float p = Math.min(1f, (now - t0) / 6000f);
            Ui.roundRect(g, x + 10, by + 4, w - 20, 5, 2, Ui.dark() ? 0xFF3A3A3C : 0xFFD1D1D6);
            Ui.roundRect(g, x + 10, by + 4, Math.max(5, (int) ((w - 20) * p)), 5, 2, Ui.BLUE);
            String st = p < 0.85f ? String.format("Téléchargement… %.1f Go sur 1,4 Go", 1.4f * p).replace('.', ',')
                    : "Préparation de la mise à jour…";
            Ui.scaled(g, st, x + w / 2f, by + 14, 0.65f, sub, true);
            if (p >= 1) {
                step = 2;
                t0 = System.currentTimeMillis();
            }
        }
    }
}
