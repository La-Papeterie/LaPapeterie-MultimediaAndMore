package com.minephone.client.pc.sites;

import com.minephone.client.ClientEco;
import com.minephone.client.ClientJobs;
import com.minephone.client.pc.BrowserWin;
import com.minephone.client.pc.ComputerScreen;
import com.minephone.client.pc.Pc;
import com.minephone.client.pc.PcField;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;

/**
 * minetravail.fr : offres d'emploi de la ville, candidature, mon poste. admin.minetravail.fr : espace des agents
 * de la ville (op) pour publier les métiers, traiter les candidatures et gérer les employés.
 * Compte = MineConnect (le même que l'ANTS et Info.gouv).
 */
public class MineTravailSite implements BrowserWin.Site {
    static final int INK = 0xFF14213D, TEAL = 0xFF0FA3A3, ORANGE = 0xFFFF7A1A, SOFT = 0xFFF4F7FB, OK = 0xFF2E9E5B, NO = 0xFFD64545;
    private final boolean adminSite;
    private final ConnectBox connect = new ConnectBox();
    private long view; // offre ouverte (0 = liste)
    private String tab = "offres";
    private long edit = -1; // offre en cours de modification (0 = nouvelle)
    private final PcField motiv = new PcField("Pourquoi toi ? Tes qualités, tes disponibilités…").max(400),
            fName = new PcField("Nom du métier (ex. Policier)").max(32), fTag = new PcField("Préfixe affiché (ex. Police)").max(20),
            fDesc = new PcField("Description du poste, missions, conditions…").max(600), fPlace = new PcField("Lieu (ex. Commissariat)").max(40),
            fSalary = new PcField("Salaire par jour (€)").max(10), fPlaces = new PcField("Postes (0 = illimité)").max(2);
    private boolean fOpen = true;
    private final java.util.Map<Long, PcField> notes = new java.util.HashMap<>();

    public MineTravailSite(boolean adminSite) {
        this.adminSite = adminSite;
    }

    public String title() {
        return adminSite ? "MineTravail - Espace agents" : "MineTravail - Offres d'emploi";
    }

    @Override
    public String icon() {
        return "minetravail";
    }

    @Override
    public void opened(BrowserWin b) {
        ClientEco.request();
        ClientJobs.request();
        fPlaces.digits = true;
    }

    // ------------------------------------------------ mise en page commune

    private int header(GuiGraphics g, int x, int y, int w) {
        int hh = adminSite ? 54 : 86;
        g.fillGradient(x, y, x + w, y + hh, INK, 0xFF1D3557);
        g.fill(x, y + hh - 3, x + w / 3, y + hh, TEAL);
        g.fill(x + w / 3, y + hh - 3, x + 2 * w / 3, y + hh, ORANGE);
        g.fill(x + 2 * w / 3, y + hh - 3, x + w, y + hh, 0xFFFFC300);
        logo(g, x + 16, y + 12, 1.5f);
        if (adminSite) Pc.scaled(g, "ESPACE AGENTS DE LA VILLE", x + 16, y + 34, 0.7f, 0xFFFFC300);
        else {
            Pc.scaled(g, "§lTrouve ton métier en ville.", x + 16, y + 38, 1.2f, 0xFFFFFFFF);
            Pc.scaled(g, ClientJobs.offers.size() + " offre(s) publiée(s) par la mairie · salaire versé chaque jour sur CréditCraft", x + 16, y + 56, 0.7f, 0xFFB8C4D9);
        }
        if (ClientEco.logged()) {
            String who = "● " + ClientEco.email;
            Pc.scaled(g, who, x + w - 10 - Pc.font().width(who) * 0.7f, y + 16, 0.7f, 0xFF9FE3C1);
        }
        return y + hh;
    }

    static void logo(GuiGraphics g, int x, int y, float s) {
        Pc.round(g, x, y, (int) (14 * s), (int) (14 * s), (int) (4 * s), ORANGE);
        Pc.scaled(g, "§lM", x + 3.5f * s, y + 3.2f * s, s, 0xFFFFFFFF);
        Pc.scaled(g, "§lMine", x + 18 * s, y + 3 * s, s, 0xFFFFFFFF);
        Pc.scaled(g, "§lTravail", x + 18 * s + Pc.font().width("§lMine") * s, y + 3 * s, s, ORANGE);
    }

    private static void chip(GuiGraphics g, String s, int x, int y, int bg, int fg) {
        int w = Pc.font().width(s) + 8;
        Pc.round(g, x, y, w, 11, 5, bg);
        Pc.text(g, s, x + 4, y + 2, fg);
    }

    private static String money(long c) {
        return ClientEco.money(c);
    }

    public int render(BrowserWin b, ComputerScreen os, GuiGraphics g, int x, int y, int w, int viewH) {
        g.fill(x, y, x + w, y + Math.max(viewH, 400), SOFT);
        int cy = header(g, x, y, w) + 12, mx = x + 16, mw = w - 32;
        if (!ClientJobs.loaded || !ClientEco.loaded) {
            Pc.text(g, "Chargement…", mx, cy, Sites.GRAY);
            return cy - y + 30;
        }
        if (!ClientEco.logged()) {
            cy = Sites.para(g, "Connecte-toi avec ton compte MineConnect (le même que l'ANTS et Info.gouv) pour "
                    + (adminSite ? "accéder à l'espace des agents." : "postuler et suivre tes candidatures."), mx, cy, mw, Sites.GRAY) + 6;
            cy += connect.render(os, g, mx, cy, mw, TEAL, "MineTravail, l'ANTS et Info.gouv") + 10;
            if (adminSite) return cy - y + 20;
        }
        if (adminSite) cy = admin(os, g, mx, cy, mw);
        else cy = view != 0 ? offerPage(os, g, mx, cy, mw) : home(os, g, mx, cy, mw);
        cy = Sites.footer(g, x, cy + 10, w, "MineTravail · service de la mairie · " + (adminSite ? "admin.minetravail.fr" : "minetravail.fr"));
        return cy - y;
    }

    // ------------------------------------------------ espace public

    private int home(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        if (ClientEco.logged() && ClientJobs.myJob.contains("job")) {
            CompoundTag o = ClientJobs.offer(ClientJobs.myJob.getLong("job"));
            Sites.box(g, mx, cy, mw, 46, 0xFFFFFFFF, TEAL);
            g.fill(mx, cy, mx + 4, cy + 46, TEAL);
            Pc.scaled(g, "MON POSTE", mx + 12, cy + 7, 0.6f, TEAL);
            Pc.scaled(g, "§l" + (o == null ? "Métier" : o.getString("name")), mx + 12, cy + 16, 1.1f, INK);
            if (o != null) Pc.scaled(g, "#" + o.getString("tag") + " · " + money(o.getLong("salary")) + " par jour travaillé · depuis le "
                    + com.minephone.client.gui.Ui.dateNum(ClientJobs.myJob.getLong("since")), mx + 12, cy + 31, 0.7f, Sites.GRAY);
            Sites.btn(os, g, "Démissionner", mx + mw - 90, cy + 15, 80, 16, 0xFFFFE9E9, NO, () -> ClientJobs.send("job_quit", new CompoundTag()));
            cy += 56;
        }
        Pc.scaled(g, "§lOffres d'emploi", mx, cy, 1.2f, INK);
        cy += 18;
        if (ClientJobs.offers.isEmpty()) {
            Sites.box(g, mx, cy, mw, 40, 0xFFFFFFFF, Sites.LINE);
            Pc.centered(g, "Aucune offre pour le moment. Reviens bientôt !", mx + mw / 2, cy + 16, Sites.GRAY);
            cy += 50;
        }
        int cols = mw > 420 ? 2 : 1, cw = (mw - (cols - 1) * 10) / cols, col = 0, rowH = 92;
        for (CompoundTag o : ClientJobs.offers) {
            int cx = mx + col * (cw + 10);
            card(os, g, o, cx, cy, cw, rowH);
            if (++col == cols) {
                col = 0;
                cy += rowH + 10;
            }
        }
        if (col != 0) cy += rowH + 10;
        if (ClientEco.logged() && !ClientJobs.myApps.isEmpty()) {
            cy += 6;
            Pc.scaled(g, "§lMes candidatures", mx, cy, 1.2f, INK);
            cy += 18;
            for (int i = ClientJobs.myApps.size() - 1; i >= 0; i--) {
                CompoundTag ap = ClientJobs.myApps.get(i);
                CompoundTag o = ClientJobs.offer(ap.getLong("job"));
                Sites.box(g, mx, cy, mw, 26, 0xFFFFFFFF, Sites.LINE);
                Pc.text(g, o == null ? "Offre retirée" : o.getString("name"), mx + 10, cy + 9, INK);
                String st = ap.getString("status");
                chip(g, ClientJobs.status(st), mx + mw - 150, cy + 7, st.equals("ok") ? 0xFFDDF5E6 : st.equals("no") ? 0xFFFBE0E0 : 0xFFFFF1D6,
                        st.equals("ok") ? OK : st.equals("no") ? NO : 0xFFB36B00);
                if (st.equals("wait")) Sites.btn(os, g, "Retirer", mx + mw - 64, cy + 5, 56, 16, 0xFFEEEEEE, Sites.TEXT, () -> {
                    CompoundTag t = new CompoundTag();
                    t.putLong("app", ap.getLong("id"));
                    ClientJobs.send("job_cancel", t);
                });
                cy += 30;
            }
        }
        return cy;
    }

    private void card(ComputerScreen os, GuiGraphics g, CompoundTag o, int x, int y, int w, int h) {
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x14000000);
        Pc.round(g, x, y, w, h, 6, 0xFFFFFFFF);
        Pc.round(g, x + 10, y + 10, 22, 22, 6, TEAL);
        Pc.centered(g, "§l" + o.getString("name").substring(0, 1).toUpperCase(), x + 21, y + 17, 0xFFFFFFFF);
        Pc.scaled(g, "§l" + Pc.clip(o.getString("name"), (int) ((w - 120) / 1.05f)), x + 40, y + 11, 1.05f, INK);
        Pc.scaled(g, (o.getString("place").isEmpty() ? "En ville" : o.getString("place")) + " · #" + o.getString("tag"), x + 40, y + 24, 0.7f, Sites.GRAY);
        String sal = money(o.getLong("salary")) + "/jour";
        chip(g, sal, x + w - Pc.font().width(sal) - 18, y + 10, 0xFFFFEEDD, ORANGE);
        int ly = y + 40;
        for (String l : Pc.wrap(o.getString("desc"), (int) ((w - 20) / 0.75f)).stream().limit(3).toList()) {
            Pc.scaled(g, l, x + 10, ly, 0.75f, 0xFF4A5568);
            ly += 9;
        }
        int places = o.getInt("places"), taken = o.getInt("taken");
        String left = places == 0 ? "Postes illimités" : Math.max(0, places - taken) + " poste(s) libre(s)";
        Pc.scaled(g, left, x + 10, y + h - 14, 0.7f, places != 0 && taken >= places ? NO : OK);
        Sites.btn(os, g, "Voir l'offre ›", x + w - 86, y + h - 20, 76, 14, INK, 0xFFFFFFFF, () -> view = o.getLong("id"));
        os.hit(x, y, w - 90, h, () -> view = o.getLong("id"));
    }

    private int offerPage(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        CompoundTag o = ClientJobs.offer(view);
        Pc.text(g, "‹ Toutes les offres", mx, cy, TEAL);
        os.hit(mx, cy - 2, 100, 12, () -> view = 0);
        cy += 16;
        if (o == null) {
            Pc.text(g, "Cette offre n'existe plus.", mx, cy, Sites.GRAY);
            return cy + 20;
        }
        int top = cy;
        Pc.round(g, mx, cy, mw, 10, 0, 0xFFFFFFFF);
        cy += 12;
        Pc.scaled(g, "§l" + o.getString("name"), mx + 14, cy, 1.5f, INK);
        cy += 18;
        chip(g, money(o.getLong("salary")) + " par jour", mx + 14, cy, 0xFFFFEEDD, ORANGE);
        chip(g, "#" + o.getString("tag"), mx + 110, cy, 0xFFE0F5F5, TEAL);
        if (!o.getString("place").isEmpty()) chip(g, o.getString("place"), mx + 180, cy, 0xFFEEF0F5, INK);
        cy += 18;
        for (String l : Pc.wrap(o.getString("desc"), mw - 28)) {
            Pc.text(g, l, mx + 14, cy, 0xFF2D3748);
            cy += 10;
        }
        cy += 8;
        g.fill(mx + 14, cy, mx + mw - 14, cy + 1, Sites.LINE);
        cy += 10;
        boolean employed = ClientJobs.myJob.getLong("job") == o.getLong("id");
        boolean waiting = ClientJobs.myApps.stream().anyMatch(a -> a.getLong("job") == o.getLong("id") && a.getString("status").equals("wait"));
        if (!ClientEco.logged()) Pc.text(g, "Connecte-toi plus haut pour postuler.", mx + 14, cy, Sites.GRAY);
        else if (employed) Pc.text(g, "✔ Tu occupes déjà ce poste.", mx + 14, cy, OK);
        else if (waiting) Pc.text(g, "⏳ Candidature envoyée : la mairie va te répondre par MineMail.", mx + 14, cy, 0xFFB36B00);
        else {
            Pc.scaled(g, "§lPostuler", mx + 14, cy, 1f, INK);
            cy += 14;
            motiv.render(os, g, mx + 14, cy, mw - 28, 16);
            cy += 22;
            Sites.btn(os, g, "Envoyer ma candidature", mx + 14, cy, 140, 18, ORANGE, 0xFFFFFFFF, () -> {
                CompoundTag t = new CompoundTag();
                t.putLong("job", o.getLong("id"));
                t.putString("text", motiv.value);
                ClientJobs.send("job_apply", t);
                motiv.value = "";
            });
            cy += 8;
        }
        cy += 18;
        Sites.box(g, mx, top, mw, cy - top, 0x00FFFFFF, Sites.LINE);
        return cy + 6;
    }

    // ------------------------------------------------ espace agents

    private int admin(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        if (!ClientJobs.admin) {
            Sites.box(g, mx, cy, mw, 44, 0xFFFFFFFF, NO);
            Pc.scaled(g, "§lAccès refusé", mx + 12, cy + 9, 1.1f, NO);
            Pc.text(g, "Cet espace est réservé aux agents de la ville.", mx + 12, cy + 25, Sites.GRAY);
            return cy + 54;
        }
        long waiting = ClientJobs.apps.stream().filter(a -> a.getString("status").equals("wait")).count();
        String[][] tabs = {{"offres", "Métiers (" + ClientJobs.offers.size() + ")"}, {"cand", "Candidatures (" + waiting + ")"},
                {"staff", "Employés (" + ClientJobs.staff.size() + ")"}};
        int bx = mx;
        for (String[] t : tabs) {
            int bw = Pc.font().width(t[1]) + 16;
            boolean sel = tab.equals(t[0]);
            Sites.btn(os, g, t[1], bx, cy, bw, 18, sel ? INK : 0xFFFFFFFF, sel ? 0xFFFFFFFF : INK, () -> {
                tab = t[0];
                edit = -1;
            });
            bx += bw + 6;
        }
        cy += 28;
        return switch (tab) {
            case "cand" -> candidates(os, g, mx, cy, mw);
            case "staff" -> employees(os, g, mx, cy, mw);
            default -> edit >= 0 ? editor(os, g, mx, cy, mw) : offers(os, g, mx, cy, mw);
        };
    }

    private int offers(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        Sites.btn(os, g, "+ Nouveau métier", mx, cy, 110, 18, ORANGE, 0xFFFFFFFF, () -> open(null));
        cy += 26;
        for (CompoundTag o : ClientJobs.offers) {
            Sites.box(g, mx, cy, mw, 34, 0xFFFFFFFF, Sites.LINE);
            g.fill(mx, cy, mx + 4, cy + 34, o.getBoolean("open") ? OK : 0xFFAAAAAA);
            Pc.text(g, "§l" + o.getString("name"), mx + 12, cy + 6, INK);
            Pc.scaled(g, "#" + o.getString("tag") + " · " + money(o.getLong("salary")) + "/jour · " + o.getInt("taken") + "/"
                    + (o.getInt("places") == 0 ? "∞" : o.getInt("places")) + " employé(s) · " + (o.getBoolean("open") ? "offre publiée" : "offre masquée"),
                    mx + 12, cy + 20, 0.7f, Sites.GRAY);
            Sites.btn(os, g, "Modifier", mx + mw - 136, cy + 9, 60, 16, 0xFFEEF0F5, INK, () -> open(o));
            Sites.btn(os, g, "Supprimer", mx + mw - 70, cy + 9, 62, 16, 0xFFFFE9E9, NO, () -> {
                CompoundTag t = new CompoundTag();
                t.putLong("id", o.getLong("id"));
                ClientJobs.send("job_delete", t);
            });
            cy += 40;
        }
        return cy;
    }

    private void open(CompoundTag o) {
        edit = o == null ? 0 : o.getLong("id");
        fName.value = o == null ? "" : o.getString("name");
        fTag.value = o == null ? "" : o.getString("tag");
        fDesc.value = o == null ? "" : o.getString("desc");
        fPlace.value = o == null ? "" : o.getString("place");
        fSalary.value = o == null ? "" : String.valueOf(o.getLong("salary") / 100.0).replace(".0", "");
        fPlaces.value = o == null ? "1" : String.valueOf(o.getInt("places"));
        fOpen = o == null || o.getBoolean("open");
    }

    private int editor(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        int top = cy;
        Sites.box(g, mx, cy, mw, 196, 0xFFFFFFFF, Sites.LINE);
        cy += 10;
        Pc.scaled(g, "§l" + (edit == 0 ? "Nouveau métier" : "Modifier le métier"), mx + 12, cy, 1.1f, INK);
        cy += 18;
        int lw = 110, fw = mw - lw - 24;
        Object[][] rows = {{"Métier", fName}, {"Préfixe du pseudo", fTag}, {"Lieu", fPlace}, {"Salaire / jour (€)", fSalary}, {"Nombre de postes", fPlaces}, {"Description", fDesc}};
        for (Object[] r : rows) {
            Pc.text(g, (String) r[0], mx + 12, cy + 4, Sites.TEXT);
            ((PcField) r[1]).render(os, g, mx + 12 + lw, cy, fw, 14);
            cy += 18;
        }
        String tag = fTag.value.isBlank() ? fName.value : fTag.value;
        Pc.scaled(g, "Aperçu du pseudo : §6#" + tag.replace("#", "") + " §7- §fPseudo", mx + 12 + lw, cy, 0.75f, Sites.GRAY);
        g.fill(mx + 10 + lw, cy - 2, mx + 12 + lw + 140, cy + 9, 0x00000000);
        cy += 14;
        Sites.btn(os, g, fOpen ? "☑ Offre publiée" : "☐ Offre masquée", mx + 12 + lw, cy, 100, 14, fOpen ? 0xFFDDF5E6 : 0xFFEEEEEE, fOpen ? OK : Sites.TEXT, () -> fOpen = !fOpen);
        cy += 22;
        Sites.btn(os, g, "Enregistrer", mx + 12 + lw, cy, 90, 18, TEAL, 0xFFFFFFFF, () -> {
            CompoundTag t = new CompoundTag();
            t.putLong("id", edit);
            t.putString("name", fName.value);
            t.putString("tag", fTag.value);
            t.putString("desc", fDesc.value);
            t.putString("place", fPlace.value);
            t.putLong("salary", ClientEco.parse(fSalary.value));
            int pl = 0;
            try {
                pl = Integer.parseInt(fPlaces.value.trim());
            } catch (NumberFormatException ignored) {}
            t.putInt("places", pl);
            t.putBoolean("open", fOpen);
            ClientJobs.send("job_save", t);
            edit = -1;
        });
        Sites.btn(os, g, "Annuler", mx + 108 + lw, cy, 70, 18, 0xFFEEEEEE, Sites.TEXT, () -> edit = -1);
        return Math.max(cy + 30, top + 206);
    }

    private int candidates(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        if (ClientJobs.apps.isEmpty()) Pc.text(g, "Aucune candidature.", mx, cy, Sites.GRAY);
        for (int i = ClientJobs.apps.size() - 1; i >= 0; i--) {
            CompoundTag ap = ClientJobs.apps.get(i);
            CompoundTag o = ClientJobs.offer(ap.getLong("job"));
            boolean wait = ap.getString("status").equals("wait");
            var lines = Pc.wrap(ap.getString("text").isEmpty() ? "(pas de message)" : "« " + ap.getString("text") + " »", (int) ((mw - 24) / 0.8f));
            int h = 34 + lines.size() * 9 + (wait ? 24 : 0);
            Sites.box(g, mx, cy, mw, h, 0xFFFFFFFF, Sites.LINE);
            Pc.text(g, "§l" + ap.getString("name"), mx + 12, cy + 7, INK);
            Pc.scaled(g, "pour " + (o == null ? "offre retirée" : o.getString("name")) + " · " + com.minephone.client.gui.Ui.dateNum(ap.getLong("ts"))
                    + " · " + ap.getString("email"), mx + 12, cy + 19, 0.7f, Sites.GRAY);
            String st = ap.getString("status");
            chip(g, ClientJobs.status(st), mx + mw - 80, cy + 7, st.equals("ok") ? 0xFFDDF5E6 : st.equals("no") ? 0xFFFBE0E0 : 0xFFFFF1D6,
                    st.equals("ok") ? OK : st.equals("no") ? NO : 0xFFB36B00);
            int ly = cy + 31;
            for (String l : lines) {
                Pc.scaled(g, l, mx + 12, ly, 0.8f, 0xFF4A5568);
                ly += 9;
            }
            if (wait) {
                PcField note = notes.computeIfAbsent(ap.getLong("id"), k -> new PcField("Message au candidat (facultatif)").max(200));
                int bw = 70;
                note.render(os, g, mx + 12, ly + 2, mw - 24 - 2 * (bw + 6), 14);
                Sites.btn(os, g, "Embaucher", mx + mw - 12 - 2 * bw - 6, ly + 1, bw, 16, OK, 0xFFFFFFFF, () -> decide(ap, true, note));
                Sites.btn(os, g, "Refuser", mx + mw - 12 - bw, ly + 1, bw, 16, NO, 0xFFFFFFFF, () -> decide(ap, false, note));
            }
            cy += h + 6;
        }
        return cy + 10;
    }

    private void decide(CompoundTag ap, boolean yes, PcField note) {
        CompoundTag t = new CompoundTag();
        t.putLong("app", ap.getLong("id"));
        t.putBoolean("accept", yes);
        t.putString("note", note.value);
        ClientJobs.send("job_decide", t);
    }

    private int employees(ComputerScreen os, GuiGraphics g, int mx, int cy, int mw) {
        if (ClientJobs.staff.isEmpty()) Pc.text(g, "Personne n'est encore embauché.", mx, cy, Sites.GRAY);
        for (CompoundTag e : ClientJobs.staff) {
            CompoundTag o = ClientJobs.offer(e.getLong("job"));
            Sites.box(g, mx, cy, mw, 30, 0xFFFFFFFF, Sites.LINE);
            Pc.text(g, "§6#" + (o == null ? "?" : o.getString("tag")) + " §7- §0" + e.getString("name"), mx + 12, cy + 6, INK);
            Pc.scaled(g, (o == null ? "" : money(o.getLong("salary")) + "/jour · ") + "depuis le " + com.minephone.client.gui.Ui.dateNum(e.getLong("since")),
                    mx + 12, cy + 18, 0.7f, Sites.GRAY);
            Sites.btn(os, g, "Retirer du poste", mx + mw - 100, cy + 7, 92, 16, 0xFFFFE9E9, NO, () -> {
                CompoundTag t = new CompoundTag();
                t.putUUID("player", e.getUUID("player"));
                ClientJobs.send("job_fire", t);
            });
            cy += 36;
        }
        return cy + 10;
    }
}
