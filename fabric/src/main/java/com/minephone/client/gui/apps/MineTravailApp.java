package com.minephone.client.gui.apps;

import com.minephone.client.ClientEco;
import com.minephone.client.ClientJobs;
import com.minephone.client.gui.App;
import com.minephone.client.gui.TextField;
import com.minephone.client.gui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;

/** MineTravail sur le téléphone : mon poste, offres d'emploi, candidature, suivi. Compte MineConnect (app Mail). */
public class MineTravailApp extends App {
    private static final int INK = 0xFF14213D, TEAL = 0xFF0FA3A3, ORANGE = 0xFFFF7A1A, OK = 0xFF2E9E5B, NO = 0xFFD64545;
    private long view;
    private boolean appsPage;
    private int scroll;
    private final TextField motiv = new TextField("Ta motivation…");

    @Override
    public void open(String arg) {
        ClientEco.request();
        ClientJobs.request();
        motiv.maxLen = 400;
    }

    @Override
    public boolean back() {
        if (view != 0 || appsPage) {
            view = 0;
            appsPage = false;
            scroll = 0;
            return true;
        }
        return false;
    }

    @Override
    public boolean scroll(double mx, double my, double d) {
        scroll = Math.max(0, scroll - (int) (d * 14));
        return true;
    }

    @Override
    public boolean lightStatus() {
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, Ui.dark() ? 0xFF0E1424 : 0xFFF4F7FB);
        g.fillGradient(x, y, x + w, y + TOP + 34, INK, 0xFF1D3557);
        g.fill(x, y + TOP + 32, x + w / 3, y + TOP + 34, TEAL);
        g.fill(x + w / 3, y + TOP + 32, x + 2 * w / 3, y + TOP + 34, ORANGE);
        g.fill(x + 2 * w / 3, y + TOP + 32, x + w, y + TOP + 34, 0xFFFFC300);
        Ui.scaled(g, "§lMine§6§lTravail", x + 10, y + TOP + 6, 1.3f, 0xFFFFFFFF, false);
        Ui.scaled(g, "Les métiers de la ville", x + 10, y + TOP + 20, 0.7f, 0xFFB8C4D9, false);
        int top = y + TOP + 34;
        if (!ClientJobs.loaded || !ClientEco.loaded) {
            Ui.centered(g, "Chargement…", x + w / 2, y + h / 2, Ui.sub());
            return;
        }
        if (!ClientEco.logged()) {
            int cy = top + 20;
            for (String l : Ui.wrap(font, "Connecte-toi à ton compte MineConnect (le même que l'ANTS) dans l'app Mail pour utiliser MineTravail.", w - 20)) {
                Ui.centered(g, l, x + w / 2, cy, Ui.fg());
                cy += 10;
            }
            button(g, "Ouvrir Mail", x + 20, cy + 10, w - 40, 20, TEAL, () -> os.launch("mail", ""));
            return;
        }
        os.pushClip(g, x, top, x + w, y + h - 10);
        int cy = top + 8 - scroll;
        cy = view != 0 ? offer(g, cy) : appsPage ? myApps(g, cy) : home(g, cy);
        int content = cy + scroll - top;
        os.popClip(g);
        scroll = Math.max(0, Math.min(scroll, content - (y + h - 10 - top)));
    }

    private int card(int cy, int ch) {
        Ui.roundRect(g0, x + 8, cy, w - 16, ch, 8, Ui.dark() ? 0xFF1B2236 : 0xFFFFFFFF);
        return cy;
    }

    private GuiGraphics g0;

    private int home(GuiGraphics g, int cy) {
        g0 = g;
        if (ClientJobs.myJob.contains("job")) {
            CompoundTag o = ClientJobs.offer(ClientJobs.myJob.getLong("job"));
            card(cy, 40);
            g.fill(x + 8, cy + 4, x + 11, cy + 36, TEAL);
            Ui.scaled(g, "MON POSTE", x + 16, cy + 6, 0.6f, TEAL, false);
            Ui.text(g, "§l" + (o == null ? "Métier" : o.getString("name")), x + 16, cy + 15, Ui.fg());
            if (o != null) Ui.scaled(g, ClientEco.money(o.getLong("salary")) + " / jour travaillé", x + 16, cy + 27, 0.7f, Ui.sub(), false);
            cy += 46;
        }
        long n = ClientJobs.myApps.size();
        if (n > 0) {
            button(g, "Mes candidatures (" + n + ")", x + 8, cy, w - 16, 16, INK, () -> {
                appsPage = true;
                scroll = 0;
            });
            cy += 22;
        }
        Ui.text(g, "§lOffres d'emploi", x + 10, cy, Ui.fg());
        cy += 13;
        if (ClientJobs.offers.isEmpty()) Ui.centered(g, "Aucune offre pour le moment", x + w / 2, cy + 6, Ui.sub());
        for (CompoundTag o : ClientJobs.offers) {
            card(cy, 34);
            Ui.roundRect(g, x + 14, cy + 6, 22, 22, 6, TEAL);
            Ui.centered(g, "§l" + o.getString("name").substring(0, 1).toUpperCase(), x + 25, cy + 13, 0xFFFFFFFF);
            Ui.text(g, "§l" + Ui.clip(font, o.getString("name"), w - 110), x + 42, cy + 7, Ui.fg());
            Ui.scaled(g, o.getString("place").isEmpty() ? "En ville" : o.getString("place"), x + 42, cy + 20, 0.7f, Ui.sub(), false);
            String sal = ClientEco.money(o.getLong("salary"));
            Ui.scaled(g, "§l" + sal, x + w - 14 - font.width("§l" + sal) * 0.8f, cy + 9, 0.8f, ORANGE, false);
            Ui.scaled(g, "/jour", x + w - 14 - font.width("/jour") * 0.6f, cy + 20, 0.6f, Ui.sub(), false);
            long id = o.getLong("id");
            os.hit(x + 8, cy, w - 16, 34, () -> {
                view = id;
                scroll = 0;
            });
            cy += 40;
        }
        return cy;
    }

    private int offer(GuiGraphics g, int cy) {
        CompoundTag o = ClientJobs.offer(view);
        Ui.text(g, "‹ Offres", x + 8, cy, TEAL);
        os.hit(x, cy - 3, 60, 14, this::back);
        cy += 16;
        if (o == null) return cy;
        Ui.scaled(g, "§l" + o.getString("name"), x + 10, cy, 1.3f, Ui.fg(), false);
        cy += 16;
        Ui.scaled(g, "§6" + ClientEco.money(o.getLong("salary")) + "/jour §7· #" + o.getString("tag")
                + (o.getString("place").isEmpty() ? "" : " · " + o.getString("place")), x + 10, cy, 0.75f, Ui.sub(), false);
        cy += 12;
        for (String l : Ui.wrap(font, o.getString("desc"), (int) ((w - 20) / 0.8f))) {
            Ui.scaled(g, l, x + 10, cy, 0.8f, Ui.fg(), false);
            cy += 9;
        }
        cy += 8;
        boolean employed = ClientJobs.myJob.getLong("job") == o.getLong("id");
        boolean waiting = ClientJobs.myApps.stream().anyMatch(a -> a.getLong("job") == o.getLong("id") && a.getString("status").equals("wait"));
        if (employed) Ui.text(g, "✔ Tu occupes ce poste", x + 10, cy, OK);
        else if (waiting) Ui.text(g, "⏳ Candidature envoyée", x + 10, cy, 0xFFB36B00);
        else {
            motiv.render(os, g, x + 8, cy, w - 16, 16, Ui.dark() ? 0xFF1B2236 : 0xFFFFFFFF);
            cy += 22;
            button(g, "Postuler", x + 8, cy, w - 16, 20, ORANGE, () -> {
                CompoundTag t = new CompoundTag();
                t.putLong("job", o.getLong("id"));
                t.putString("text", motiv.value);
                ClientJobs.send("job_apply", t);
                motiv.value = "";
                os.focused = null;
            });
            cy += 20;
        }
        if (employed) {
            cy += 14;
            button(g, "Démissionner", x + 8, cy, w - 16, 18, NO, () -> ClientJobs.send("job_quit", new CompoundTag()));
            cy += 18;
        }
        return cy + 10;
    }

    private int myApps(GuiGraphics g, int cy) {
        g0 = g;
        Ui.text(g, "‹ Offres", x + 8, cy, TEAL);
        os.hit(x, cy - 3, 60, 14, this::back);
        cy += 16;
        for (int i = ClientJobs.myApps.size() - 1; i >= 0; i--) {
            CompoundTag ap = ClientJobs.myApps.get(i);
            CompoundTag o = ClientJobs.offer(ap.getLong("job"));
            String st = ap.getString("status");
            card(cy, 28);
            Ui.text(g, Ui.clip(font, o == null ? "Offre retirée" : o.getString("name"), w - 90), x + 14, cy + 6, Ui.fg());
            Ui.scaled(g, Ui.dateNum(ap.getLong("ts")), x + 14, cy + 17, 0.65f, Ui.sub(), false);
            String s = ClientJobs.status(st);
            Ui.scaled(g, "§l" + s, x + w - 14 - font.width("§l" + s) * 0.75f, cy + 10, 0.75f,
                    st.equals("ok") ? OK : st.equals("no") ? NO : 0xFFB36B00, false);
            cy += 32;
        }
        return cy;
    }
}
