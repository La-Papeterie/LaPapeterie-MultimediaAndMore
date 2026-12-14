package com.minephone.client.pc.sites;

import com.minephone.client.ClientEco;
import com.minephone.client.pc.BrowserWin;
import com.minephone.client.pc.ComputerScreen;
import com.minephone.client.pc.Pc;
import com.minephone.client.pc.PcField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;

/** Info.gouv : création et consultation de la carte d'identité. */
public class GouvSite implements BrowserWin.Site {
    static final int BLUE = 0xFF000091, RED = 0xFFE1000F;

    private final PcField nom = new PcField("NOM").max(24), prenom = new PcField("Prénom").max(24),
            naissance = new PcField("JJ/MM/AAAA").max(10), lieu = new PcField("Ville de naissance").max(24),
            taille = new PcField("en cm, ex. 178").max(3);
    private String sexe = "";
    private final ConnectBox connect = new ConnectBox();
    private boolean registry;
    private String error = "";

    public String title() {
        return "Info.gouv - Mes papiers";
    }

    @Override
    public String icon() {
        return "gov";
    }

    @Override
    public void opened(BrowserWin b) {
        ClientEco.request();
        taille.digits = true;
    }

    /** Bandeau « République française » commun aux sites de l'État. */
    static int header(GuiGraphics g, int x, int y, int w, String site, String sub) {
        boolean mob = w < 300;
        int hh = mob ? 34 : 46;
        g.fill(x, y, x + w, y + hh, 0xFFFFFFFF);
        // Bloc-marque : drapeau + République Française
        int bx = x + 12, by = y + (mob ? 6 : 8);
        g.fill(bx, by, bx + 4, by + 10, BLUE);
        g.fill(bx + 4, by, bx + 8, by + 10, 0xFFF5F5FE);
        g.fill(bx + 8, by, bx + 12, by + 10, RED);
        Pc.scaled(g, "§lRÉPUBLIQUE", bx, by + 13, mob ? 0.5f : 0.6f, Sites.TEXT);
        Pc.scaled(g, "§lFRANÇAISE", bx, by + (mob ? 18 : 19), mob ? 0.5f : 0.6f, Sites.TEXT);
        if (!mob) Pc.scaled(g, "§oLiberté Égalité Fraternité", bx, by + 26, 0.42f, Sites.GRAY);
        int sx = x + (mob ? 62 : 80);
        g.fill(sx - 7, y + 8, sx - 6, y + hh - 8, Sites.LINE);
        Pc.scaled(g, "§l" + site, sx, y + (mob ? 9 : 12), mob ? 1f : 1.2f, Sites.TEXT);
        Pc.scaled(g, sub, sx, y + (mob ? 21 : 27), mob ? 0.5f : 0.65f, Sites.GRAY);
        if (!mob) Pc.scaled(g, "⌕ Rechercher", x + w - 70, y + 18, 0.7f, BLUE);
        g.fill(x, y + hh, x + w, y + hh + 1, Sites.LINE);
        g.fill(x, y + hh + 1, x + w, y + hh + 2, 0xFFEEEEF6);
        return y + hh + 2;
    }

    public int render(BrowserWin b, ComputerScreen os, GuiGraphics g, int x, int y, int w, int viewH) {
        int cy = header(g, x, y, w, "Info.gouv", "Le site officiel de vos démarches") + 10;
        int mx = x + 16, mw = w - 32;
        if (!ClientEco.loaded) {
            Pc.text(g, "Chargement…", mx, cy, Sites.GRAY);
            return cy - y + 20;
        }
        if (!ClientEco.logged()) {
            cy = Sites.para(g, "Connectez-vous pour accéder à vos papiers.", mx, cy, mw, Sites.GRAY) + 6;
            cy += connect.render(os, g, mx, cy, mw, BLUE, "Info.gouv et l'ANTS");
            return cy - y + 20;
        }
        ConnectBox.connected(os, g, mx, cy - 4, mw, BLUE);
        cy += 8;
        if (ClientEco.role.equals("agent")) {
            Sites.btn(os, g, "Mes papiers", mx, cy, 70, 14, registry ? 0xFFEEEEEE : BLUE, registry ? Sites.TEXT : 0xFFFFFFFF, () -> registry = false);
            Sites.btn(os, g, "Registre (agent)", mx + 74, cy, 90, 14, registry ? BLUE : 0xFFEEEEEE, registry ? 0xFFFFFFFF : Sites.TEXT, () -> {
                registry = true;
                ClientEco.send("pro_ants_list", new CompoundTag());
            });
            cy += 20;
            if (registry) {
                Pc.scaled(g, "§lRegistre des cartes d'identité", mx, cy, 1.1f, Sites.TEXT);
                cy += 16;
                for (var t0 : ClientEco.agent.getList("people", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    CompoundTag p = (CompoundTag) t0;
                    CompoundTag id = p.getCompound("id");
                    if (id.getString("nom").isEmpty()) continue;
                    Sites.box(g, mx, cy, mw, 24, 0xFFFFFFFF, Sites.LINE);
                    Pc.text(g, "§l" + id.getString("nom") + " " + id.getString("prenom") + "§r  (" + p.getString("name") + ")", mx + 6, cy + 3, Sites.TEXT);
                    Pc.scaled(g, "N° " + id.getString("numero") + " · né(e) le " + id.getString("naissance") + " à " + id.getString("lieu")
                            + " · " + id.getString("sexe") + " · " + id.getString("taille"), mx + 6, cy + 14, 0.6f, Sites.GRAY);
                    String uuid = p.getString("uuid");
                    Sites.btn(os, g, "Révoquer", mx + mw - 54, cy + 6, 50, 12, RED, 0xFFFFFFFF, () -> {
                        CompoundTag t = new CompoundTag();
                        t.putString("uuid", uuid);
                        ClientEco.send("pro_id_revoke", t);
                    });
                    cy += 28;
                }
                return cy - y + 20;
            }
        }
        Pc.scaled(g, "§lMes papiers", mx, cy, 1.3f, Sites.TEXT);
        cy += 18;
        if (ClientEco.hasId()) {
            cy = Sites.para(g, "Votre carte nationale d'identité est disponible ci-dessous. Elle est valable 15 ans.", mx, cy, mw, Sites.GRAY) + 8;
            cy = idCard(g, ClientEco.id, mx, cy, Math.min(260, mw)) + 10;
            Sites.btn(os, g, "Obtenir un duplicata de la carte", mx, cy, 170, 14, BLUE, 0xFFFFFFFF,
                    () -> ClientEco.send("eco_id_duplicate", new CompoundTag()));
            cy += 22;
            Sites.box(g, mx, cy, mw, 34, 0xFFF5F5FE, BLUE);
            Pc.text(g, "Démarches liées", mx + 8, cy + 6, BLUE);
            Sites.link(os, g, b, "Amendes et permis sur le site de l'ANTS ›", "ants.gouv.fr", mx + 8, cy + 19, BLUE);
            return cy - y + 50;
        }
        cy = Sites.para(g, "Vous n'avez pas encore de carte nationale d'identité. Remplissez ce formulaire pour en faire la demande : "
                + "elle est délivrée immédiatement.", mx, cy, mw, Sites.GRAY) + 8;
        Sites.box(g, mx, cy, mw, 196, 0xFFF6F6F6, Sites.LINE);
        int fx = mx + 10, fw = mw - 20, fy = cy + 8;
        Pc.scaled(g, "§lDemande de carte d'identité", fx, fy, 1f, Sites.TEXT);
        fy += 16;
        fy = field(os, g, "Nom de famille", nom, fx, fy, fw);
        fy = field(os, g, "Prénom(s)", prenom, fx, fy, fw);
        fy = field(os, g, "Date de naissance", naissance, fx, fy, fw);
        fy = field(os, g, "Lieu de naissance", lieu, fx, fy, fw);
        Pc.text(g, "Sexe", fx, fy, Sites.TEXT);
        String[] sx = {"M", "F", "X"};
        for (int i = 0; i < 3; i++) {
            String v = sx[i];
            int bx = fx + 40 + i * 30;
            boolean sel = sexe.equals(v);
            Sites.btn(os, g, v, bx, fy - 2, 26, 12, sel ? BLUE : 0xFFFFFFFF, sel ? 0xFFFFFFFF : Sites.TEXT, () -> sexe = v);
            if (!sel) Sites.box(g, bx, fy - 2, 26, 12, 0, 0xFFBBBBBB);
        }
        fy += 14;
        fy = field(os, g, "Taille (cm)", taille, fx, fy, 160);
        if (!error.isEmpty()) Pc.text(g, error, fx, fy, RED);
        Sites.btn(os, g, "Valider ma demande", fx + fw - 110, fy - 2, 110, 16, BLUE, 0xFFFFFFFF, this::submit);
        return cy - y + 210;
    }

    private void submit() {
        if (nom.value.isBlank() || prenom.value.isBlank() || lieu.value.isBlank() || sexe.isEmpty() || taille.value.isBlank()) {
            error = "Tous les champs sont obligatoires.";
            return;
        }
        if (!naissance.value.matches("\\d{2}/\\d{2}/\\d{4}")) {
            error = "Date de naissance : format JJ/MM/AAAA.";
            return;
        }
        error = "";
        CompoundTag t = new CompoundTag();
        t.putString("nom", nom.value);
        t.putString("prenom", prenom.value);
        t.putString("naissance", naissance.value);
        t.putString("lieu", lieu.value);
        t.putString("sexe", sexe);
        t.putString("taille", taille.value + " cm");
        ClientEco.send("eco_id_create", t);
    }

    private static int field(ComputerScreen os, GuiGraphics g, String label, PcField f, int x, int y, int w) {
        Pc.text(g, label, x, y, Sites.TEXT);
        f.render(os, g, x + 100, y - 3, Math.min(w - 100, 150), 14);
        return y + 20;
    }

    /** Permis de conduire dessiné (rose, catégories, points). */
    public static int licenseCard(GuiGraphics g, CompoundTag pm, int x, int y, int w) {
        int h = w * 63 / 100;
        com.minephone.client.gui.Ui.roundRectV(g, x, y, w, h, 8, 0xFFF7D6E0, 0xFFE9B9C9);
        g.fill(x + 4, y + 4, x + 22, y + 22, BLUE);
        Pc.scaled(g, "§lF", x + 9, y + 9, 1.2f, 0xFFFFD700);
        Pc.scaled(g, "§lPERMIS DE CONDUIRE", x + 28, y + 7, 0.8f, 0xFF7A1F3D);
        Pc.scaled(g, "RÉPUBLIQUE FRANÇAISE", x + 28, y + 15, 0.55f, 0xFF7A1F3D);
        int ps = h * 42 / 100, px = x + 8, py = y + 28;
        g.fill(px - 1, py - 1, px + ps + 1, py + ps * 5 / 4 + 1, 0xFFB0A0A8);
        g.fill(px, py, px + ps, py + ps * 5 / 4, 0xFFEFE4E8);
        var mc = Minecraft.getInstance();
        if (mc.player != null) {
            var skin = mc.player.getSkinTextureLocation();
            if (pm.hasUUID("owner") && mc.getConnection() != null) {
                var info = mc.getConnection().getPlayerInfo(pm.getUUID("owner"));
                if (info != null) skin = info.getSkinLocation();
            }
            int fs = ps * 3 / 4, fx = px + (ps - fs) / 2, fy = py + 4;
            if (!portrait(g, pm, fx, fy, fs)) {
                g.blit(skin, fx, fy, fs, fs, 8, 8, 8, 8, 64, 64);
                g.blit(skin, fx, fy, fs, fs, 40, 8, 8, 8, 64, 64);
            }
        }
        int tx = px + ps + 8, ty = py;
        String deliv = com.minephone.client.gui.Ui.dateNum(pm.getLong("delivre"));
        String[][] rows = {{"1.", pm.getString("nom")}, {"2.", pm.getString("prenom")},
                {"3.", pm.getString("naissance") + " " + pm.getString("lieu")}, {"4a.", deliv}, {"5.", pm.getString("numero")}};
        for (String[] r : rows) {
            Pc.scaled(g, r[0], tx, ty + 1, 0.55f, 0xFF7A1F3D);
            Pc.scaled(g, "§l" + r[1], tx + 12, ty, 0.7f, Sites.TEXT);
            ty += 11;
        }
        Pc.scaled(g, "9. §lB", tx, ty + 2, 0.75f, Sites.TEXT);
        if (pm.contains("points")) {
            boolean ok = pm.getBoolean("valid");
            Pc.scaled(g, ok ? pm.getInt("points") + "/12 pts" : "ANNULÉ", x + w - 52, y + h - 16, 0.8f, ok ? 0xFF2E7D32 : RED);
            if (!ok) {
                // tampon « ANNULÉ » en travers de la carte
                g.pose().pushPose();
                g.pose().translate(x + w / 2f, y + h / 2f, 300);
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-18));
                Pc.round(g, -62, -12, 124, 24, 4, 0x30E1000F);
                Pc.outline(g, -62, -12, 124, 24, RED);
                Pc.scaled(g, "§lPERMIS ANNULÉ", -50, -6, 1.3f, RED);
                g.pose().popPose();
            }
        }
        return y + h;
    }

    /** Photo du personnage PersoManager du titulaire ; false sans PersoManager ou s'il n'a jamais été vu. */
    private static boolean portrait(GuiGraphics g, CompoundTag card, int x, int y, int size) {
        if (!com.minephone.Plat.loaded("persomanager")) return false;
        var mc = Minecraft.getInstance();
        java.util.UUID owner = card.hasUUID("owner") ? card.getUUID("owner") : mc.player.getUUID();
        try {
            return (Boolean) Class.forName("com.persomanager.client.PersoClientApi")
                    .getMethod("portrait", GuiGraphics.class, java.util.UUID.class, float.class, float.class, float.class)
                    .invoke(null, g, owner, x + size / 2f, y + size * 0.625f, size * 0.75f);
        } catch (ReflectiveOperationException e) {
            return false; // PersoManager trop ancien
        }
    }

    /** Carte d'identité dessinée (avec la tête du skin du joueur). */
    public static int idCard(GuiGraphics g, CompoundTag id, int x, int y, int w) {
        int h = w * 63 / 100;
        com.minephone.client.gui.Ui.roundRectV(g, x, y, w, h, 8, 0xFFE8F0FA, 0xFFF6E4EC);
        g.fill(x + 4, y + 4, x + w - 4, y + 18, 0x30000091);
        Pc.scaled(g, "§lRÉPUBLIQUE FRANÇAISE", x + 8, y + 6, 0.7f, BLUE);
        Pc.scaled(g, "CARTE NATIONALE D'IDENTITÉ", x + 8, y + 12, 0.55f, BLUE);
        Pc.scaled(g, "FRA", x + w - 24, y + 8, 0.8f, BLUE);
        // Photo
        int ps = h * 45 / 100, px = x + 8, py = y + 24;
        g.fill(px - 1, py - 1, px + ps + 1, py + ps * 5 / 4 + 1, 0xFFB0B0B8);
        g.fill(px, py, px + ps, py + ps * 5 / 4, 0xFFDDE3EA);
        var p = Minecraft.getInstance().player;
        if (p != null) {
            var skin = p.getSkinTextureLocation();
            if (id.hasUUID("owner") && Minecraft.getInstance().getConnection() != null) {
                var info = Minecraft.getInstance().getConnection().getPlayerInfo(id.getUUID("owner"));
                if (info != null) skin = info.getSkinLocation();
            }
            int fs = ps * 3 / 4, fx = px + (ps - fs) / 2, fy = py + 4;
            if (!portrait(g, id, fx, fy, fs)) {
                g.blit(skin, fx, fy, fs, fs, 8, 8, 8, 8, 64, 64);
                g.blit(skin, fx, fy, fs, fs, 40, 8, 8, 8, 64, 64);
            }
            g.fill(fx - 2, fy + fs, fx + fs + 2, py + ps * 5 / 4, 0xFF3B5B8A);
        }
        int tx = px + ps + 8, ty = py;
        String[][] rows = {{"Nom", id.getString("nom")}, {"Prénom(s)", id.getString("prenom")},
                {"Sexe", id.getString("sexe")}, {"Né(e) le", id.getString("naissance")}, {"à", id.getString("lieu")},
                {"Taille", id.getString("taille")}};
        for (String[] r : rows) {
            Pc.scaled(g, r[0], tx, ty, 0.5f, Sites.GRAY);
            Pc.scaled(g, "§l" + r[1], tx, ty + 5, 0.7f, Sites.TEXT);
            ty += 13;
        }
        Pc.scaled(g, "N° " + id.getString("numero"), x + w - 76, y + 24, 0.6f, Sites.TEXT);
        String deliv = com.minephone.client.gui.Ui.dateNum(id.getLong("delivre"));
        Pc.scaled(g, "Délivrée le " + deliv, x + w - 76, y + 31, 0.5f, Sites.GRAY);
        // Bande de lecture automatique
        String mrz = ("IDFRA" + id.getString("nom").replace(' ', '<') + "<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<").substring(0, 30);
        g.fill(x + 4, y + h - 16, x + w - 4, y + h - 4, 0x20000000);
        Pc.scaled(g, mrz, x + 8, y + h - 13, 0.6f, 0xFF333333);
        return y + h;
    }
}
