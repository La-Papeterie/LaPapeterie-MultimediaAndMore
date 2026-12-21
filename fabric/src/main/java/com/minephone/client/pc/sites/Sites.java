package com.minephone.client.pc.sites;

import com.minephone.client.pc.BrowserWin;
import com.minephone.client.pc.ComputerScreen;
import com.minephone.client.pc.Pc;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Annuaire des sites internes et petits outils de mise en page web. */
public final class Sites {
    public record Entry(String host, String name, String desc, String icon) {}

    public static final List<Entry> ALL = List.of(
            new Entry("minemail.fr", "MineMail", "Ta boîte mail et ton compte MineConnect", "mail"),
            new Entry("minegram.com", "MineGram", "Photos et stories de tes amis", "minegram"),
            new Entry("ants.gouv.fr", "ANTS", "Agence Nationale des Titres Sécurisés : amendes, permis, titres", "gov"),
            new Entry("info.gouv.fr", "Info.gouv", "Tes papiers d'identité : créer et consulter ta carte d'identité", "gov"),
            new Entry("creditcraft.fr", "CréditCraft", "Ta banque en ligne : solde, IBAN, virements", "bank"),
            new Entry("minetravail.fr", "MineTravail", "Offres d'emploi de la ville : postule et suis tes candidatures", "minetravail"),
            new Entry("admin.minetravail.fr", "MineTravail Agents", "Espace des agents de la ville : métiers, candidatures, employés", "minetravail"));

    private Sites() {}

    public static String normalize(String u) {
        u = u.trim();
        if (u.isEmpty()) return "";
        String low = u.toLowerCase();
        if (low.startsWith("https://")) low = low.substring(8);
        if (low.startsWith("http://")) low = low.substring(7);
        if (low.startsWith("www.")) low = low.substring(4);
        if (low.endsWith("/")) low = low.substring(0, low.length() - 1);
        if (low.matches("\\d+\\.\\d+\\.\\d+\\.\\d+(/.*)?")) return low;
        if (!low.contains(".") || low.contains(" ")) return "recherche?q=" + u.trim();
        return low;
    }

    public static BrowserWin.Site resolve(String url, ComputerScreen os) {
        String host = url.contains("/") ? url.substring(0, url.indexOf('/')) : url;
        if (url.isEmpty()) return new HomeSite();
        if (os != null && !os.online) return new OfflineSite();
        if (host.equals("192.1.1.18")) return new BoxSite();
        if (url.startsWith("recherche?q=")) return new SearchSite(url.substring(12));
        return switch (host) {
            case "minegram.com" -> new GramSite();
            case "minemail.fr" -> new MailSite();
            case "ants.gouv.fr" -> new AntsSite();
            case "info.gouv.fr" -> new GouvSite();
            case "creditcraft.fr" -> new BankSite();
            case "minetravail.fr" -> new MineTravailSite(false);
            case "admin.minetravail.fr" -> new MineTravailSite(true);
            default -> new NotFoundSite(url);
        };
    }

    // ---------- Mise en page ----------

    /** Vrai quand la page est affichée sur le téléphone (navigateur mobile). */
    public static boolean mobile(ComputerScreen os) {
        return os != null && os.isEmbedded();
    }

    /** Marge latérale du contenu : large sur PC (colonne centrée), étroite sur mobile. */
    public static int margin(ComputerScreen os, int w) {
        return mobile(os) ? 8 : Math.max(16, (w - 380) / 2);
    }

    /** Pied de page sobre commun aux sites. */
    public static int footer(GuiGraphics g, int x, int y, int w, String text) {
        g.fill(x, y, x + w, y + 1, LINE);
        g.fill(x, y + 1, x + w, y + 22, 0xFFF6F7F9);
        Pc.scaled(g, text, x + 12, y + 9, 0.6f, GRAY);
        return y + 22;
    }

    public static final int TEXT = 0xFF1B1B1B, GRAY = 0xFF6B6B6B, LINE = 0xFFE3E3E3;

    /** Paragraphe qui revient à la ligne ; renvoie le y suivant. */
    public static int para(GuiGraphics g, String s, int x, int y, int w, int color) {
        for (String l : Pc.wrap(s, w)) {
            Pc.text(g, l, x, y, color);
            y += 10;
        }
        return y;
    }

    public static void title(GuiGraphics g, String s, int x, int y, float scale, int color) {
        Pc.scaled(g, s, x, y, scale, color);
    }

    public static void link(ComputerScreen os, GuiGraphics g, BrowserWin b, String label, String url, int x, int y, int color) {
        Pc.text(g, "§n" + label, x, y, color);
        os.hit(x, y - 1, Pc.font().width(label), 10, () -> b.go(url));
    }

    public static void box(GuiGraphics g, int x, int y, int w, int h, int bg, int border) {
        g.fill(x, y, x + w, y + h, bg);
        if (border != 0) {
            g.fill(x, y, x + w, y + 1, border);
            g.fill(x, y + h - 1, x + w, y + h, border);
            g.fill(x, y, x + 1, y + h, border);
            g.fill(x + w - 1, y, x + w, y + h, border);
        }
    }

    public static void btn(ComputerScreen os, GuiGraphics g, String label, int x, int y, int w, int h, int bg, int fg, Runnable r) {
        Pc.round(g, x, y, w, h, 3, bg);
        Pc.centered(g, Pc.clip(label, w - 4), x + w / 2, y + (h - 8) / 2, fg);
        os.hit(x, y, w, h, r);
    }

    /** Petite icône de site (dans les tuiles). */
    public static void siteIcon(GuiGraphics g, String icon, int x, int y, int s) {
        if (icon.equals("minegram") || icon.equals("minetravail")) com.minephone.client.gui.Apps.drawIcon(g, icon, x, y, s);
        else Pc.icon(g, icon, x, y, s);
    }

    // ---------- Pages simples ----------

    static class HomeSite implements BrowserWin.Site {
        private final com.minephone.client.pc.PcField search = new com.minephone.client.pc.PcField("Rechercher sur le web").max(100);

        public String title() {
            return "Nouvel onglet";
        }

        public int render(BrowserWin b, ComputerScreen os, GuiGraphics g, int x, int y, int w, int viewH) {
            g.fill(x, y, x + w, y + Math.max(viewH, 240), 0xFFFFFFFF);
            boolean mob = mobile(os);
            int cx = x + w / 2;
            int ty = y + (mob ? 22 : 34);
            // Logo MineSearch multicolore, sobre
            String[] parts = {"M", "ine", "S", "earch"};
            int[] cols = {0xFF0067C0, 0xFF0067C0, 0xFF00A884, 0xFF00A884};
            float sc = mob ? 1.6f : 2f;
            int lw = (int) (Pc.font().width("MineSearch") * sc), lx = cx - lw / 2;
            for (int i = 0; i < 4; i++) {
                Pc.scaled(g, "§l" + parts[i], lx, ty, sc, cols[i]);
                lx += (int) (Pc.font().width("§l" + parts[i]) * sc);
            }
            search.onEnter = v -> b.go(v);
            int sw = Math.min(280, w - 24);
            int sy = ty + (int) (12 * sc) + 10;
            Pc.round(g, cx - sw / 2 - 2, sy - 2, sw + 4, 20, 10, 0xFFE3E7EC);
            search.render(os, g, cx - sw / 2 + 6, sy + 1, sw - 12, 14);
            // Raccourcis : grille qui revient à la ligne
            int tw = mob ? 64 : 72, gap = 8, perRow = Math.max(1, Math.min(ALL.size(), (w - 16 + gap) / (tw + gap)));
            int rows = (ALL.size() + perRow - 1) / perRow;
            int by0 = sy + 32;
            for (int i = 0; i < ALL.size(); i++) {
                Entry e = ALL.get(i);
                int row = i / perRow, col = i % perRow;
                int inRow = Math.min(perRow, ALL.size() - row * perRow);
                int tx = cx - (inRow * (tw + gap) - gap) / 2;
                int bx = tx + col * (tw + gap), by = by0 + row * 52;
                com.minephone.client.gui.Ui.circle(g, bx + tw / 2, by + 14, 13, 0xFFF1F3F5);
                siteIcon(g, e.icon(), bx + tw / 2 - 8, by + 6, 16);
                Pc.centered(g, Pc.clip(e.name(), tw - 2), bx + tw / 2, by + 32, TEXT);
                os.hit(bx, by, tw, 46, () -> b.go(e.host()));
            }
            return by0 - y + rows * 52 + 20;
        }
    }

    static class OfflineSite implements BrowserWin.Site {
        public String title() {
            return "Pas de connexion";
        }

        public int render(BrowserWin b, ComputerScreen os, GuiGraphics g, int x, int y, int w, int viewH) {
            int cy = y + 30;
            Pc.scaled(g, "Vous n'êtes pas connecté", x + 20, cy, 1.3f, TEXT);
            cy += 22;
            cy = para(g, "Ce PC n'est relié à aucune box. Connecte-toi au Wi-Fi : Paramètres › Réseau et Internet, choisis le réseau "
                    + "de ta box et saisis la clé écrite sur son étiquette (clic droit sur la box).", x + 20, cy, w - 40, GRAY) + 8;
            btn(os, g, "Ouvrir les paramètres réseau", x + 20, cy, 150, 16, 0xFF0067C0, 0xFFFFFFFF, () -> os.openApp("network"));
            return cy - y + 30;
        }
    }

    static class SearchSite implements BrowserWin.Site {
        private final String q;

        SearchSite(String q) {
            this.q = q;
        }

        public String title() {
            return q + " - MineSearch";
        }

        public int render(BrowserWin b, ComputerScreen os, GuiGraphics g, int x, int y, int w, int viewH) {
            int cy = y + 10;
            Pc.scaled(g, "MineSearch", x + 12, cy, 1.4f, 0xFF0067C0);
            cy += 20;
            Pc.text(g, "Résultats pour « " + q + " »", x + 12, cy, GRAY);
            cy += 16;
            String ql = q.toLowerCase();
            int found = 0;
            for (Entry e : ALL) {
                boolean match = e.name().toLowerCase().contains(ql) || e.desc().toLowerCase().contains(ql) || e.host().contains(ql)
                        || ql.contains(e.name().toLowerCase());
                for (String word : ql.split(" ")) if (word.length() > 2 && (e.desc().toLowerCase().contains(word))) match = true;
                if (!match) continue;
                found++;
                Pc.scaled(g, "https://" + e.host(), x + 12, cy, 0.7f, 0xFF0E6E2E);
                link(os, g, b, e.name(), e.host(), x + 12, cy + 8, 0xFF1A0DAB);
                cy = para(g, e.desc(), x + 12, cy + 20, w - 30, GRAY) + 8;
            }
            if (found == 0) {
                cy = para(g, "Aucun résultat. Sites disponibles :", x + 12, cy, w - 30, TEXT) + 4;
                for (Entry e : ALL) {
                    link(os, g, b, e.name() + " (" + e.host() + ")", e.host(), x + 16, cy, 0xFF1A0DAB);
                    cy += 12;
                }
            }
            return cy - y + 10;
        }
    }

    static class NotFoundSite implements BrowserWin.Site {
        private final String url;

        NotFoundSite(String url) {
            this.url = url;
        }

        public String title() {
            return url;
        }

        public int render(BrowserWin b, ComputerScreen os, GuiGraphics g, int x, int y, int w, int viewH) {
            int cy = y + 30;
            Pc.scaled(g, "Hmmm… impossible d'atteindre cette page", x + 20, cy, 1.2f, TEXT);
            cy += 20;
            cy = para(g, "Vérifie l'orthographe de " + url + ". Sites disponibles sur le réseau :", x + 20, cy, w - 40, GRAY) + 6;
            for (Entry e : ALL) {
                link(os, g, b, e.host(), e.host(), x + 24, cy, 0xFF1A0DAB);
                cy += 12;
            }
            return cy - y + 10;
        }
    }
}
