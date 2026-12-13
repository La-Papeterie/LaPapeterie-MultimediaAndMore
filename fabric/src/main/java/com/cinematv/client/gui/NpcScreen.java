package com.cinematv.client.gui;

import com.cinematv.client.npc.NpcSkins;
import com.cinematv.entity.ClubNpc;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.NpcPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Réglages d'un membre du personnel : rôle, nom, tenue, danse (emote Emotecraft), zone et rythme. */
public class NpcScreen extends Screen {
    private final ClubNpc npc;
    private int role, outfit;
    private boolean poles;
    private EditBox name, emote, radius, dance, walk;
    private Button roleBtn, outfitBtn, polesBtn, lookBtn;
    private boolean newLook;

    public NpcScreen(ClubNpc npc) {
        super(Component.literal("Personnel"));
        this.npc = npc;
    }

    private EditBox box(int x, int y, int w, String hint, String v, int max) {
        EditBox b = new EditBox(font, x, y, w, 18, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        b.setValue(v);
        return addRenderableWidget(b);
    }

    @Override
    protected void init() {
        var t = npc.settings();
        role = npc.role();
        outfit = npc.outfit();
        poles = t.getBoolean("Poles");
        int x = width / 2 - 120, y = 36;
        roleBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            role = 1 - role;
            refresh();
        }).bounds(x, y, 115, 20).build());
        outfitBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            outfit = (outfit + 1) % ClubNpc.OUTFITS;
            refresh();
        }).bounds(x + 125, y, 115, 20).build());
        y += 28;
        name = box(x, y, 240, "Nom affiché (vide = aucun)", t.getString("Name"), 32);
        y += 30;
        emote = box(x, y, 240, "Emote Emotecraft", t.getString("Emote"), 64);
        y += 30;
        radius = box(x, y, 75, "Zone", String.valueOf(t.getInt("Radius")), 2);
        dance = box(x + 82, y, 75, "Danse (s)", String.valueOf(t.getInt("Dance")), 3);
        walk = box(x + 165, y, 75, "Balade (s)", String.valueOf(t.getInt("Walk")), 3);
        y += 26;
        polesBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            poles = !poles;
            refresh();
        }).bounds(x, y, 240, 20).build());
        y += 26;
        lookBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            newLook = !newLook;
            refresh();
        }).bounds(x, y, 240, 20).build());
        lookBtn.visible = com.cinematv.compat.Perso.loaded();
        y += 24;
        var custom = addRenderableWidget(Button.builder(Component.literal("Personnaliser l'apparence…"), b ->
                com.cinematv.compat.Perso.openEditor(npc, look -> {
                    var st = npc.settings();
                    st.put("Look", look);
                    ModNetwork.CHANNEL.sendToServer(new NpcPacket(npc.getId(), st));
                })).bounds(x, y, 240, 20).build());
        custom.visible = com.cinematv.compat.Perso.loaded();
        y += 30;
        addRenderableWidget(Button.builder(Component.literal("Enregistrer"), b -> save()).bounds(x, y, 115, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Fermer"), b -> onClose()).bounds(x + 125, y, 115, 20).build());
        refresh();
    }

    private void refresh() {
        roleBtn.setMessage(Component.literal(role == ClubNpc.BARMAN ? "Rôle : Barman" : "Rôle : Danseuse"));
        outfitBtn.setMessage(Component.literal("Tenue : " + NpcSkins.name(role, outfit)));
        polesBtn.setMessage(Component.literal(poles ? "§a✔ Danse aux barres de pole dance" : "§7✖ Danse sur place (sans barre)"));
        lookBtn.setMessage(Component.literal(newLook ? "§a✔ Nouveau visage à l'enregistrement" : "Nouveau visage aléatoire (PersoManager)"));
        boolean dancer = role == ClubNpc.DANCER;
        emote.visible = dancer;
        dance.visible = dancer;
        walk.visible = dancer;
        polesBtn.visible = dancer;
    }

    private static int num(EditBox b, int def) {
        try {
            return Integer.parseInt(b.getValue().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private void save() {
        var t = npc.settings();
        t.putString("Name", name.getValue());
        t.putInt("Role", role);
        t.putInt("Outfit", outfit);
        t.putString("Emote", emote.getValue());
        t.putInt("Radius", num(radius, 12));
        t.putInt("Dance", num(dance, 40));
        t.putInt("Walk", num(walk, 15));
        t.putBoolean("Poles", poles);
        t.putBoolean("NewLook", newLook);
        ModNetwork.CHANNEL.sendToServer(new NpcPacket(npc.getId(), t));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 50);
        Look.header(g, font, width, "PERSONNEL DE LA BOÎTE", null, Look.GOLD);
        int x = width / 2 - 120;
        g.drawString(font, "Nom", x, 56, Look.LABEL);
        if (role == ClubNpc.DANCER) {
            g.drawString(font, "Danse (nom de l'emote, dossier emotes/ ou intégrée)", x, 86, Look.LABEL);
            g.drawString(font, "Zone (blocs) · Danse (s) · Balade (s)", x, 116, Look.LABEL);
            boolean emotes = com.cinematv.client.npc.NpcAnim.available();
            Look.footer(g, font, width, height - 20, emotes ? "Emotecraft détecté" : "Emotecraft absent : danse simplifiée", emotes ? 0xFF7CDB8A : Look.ERROR);
        } else {
            g.drawString(font, "Zone (blocs autour de sa place)", x, 116, Look.LABEL);
            Look.footer(g, font, width, height - 20, "Clic droit sur le barman : commander à la caisse la plus proche", Look.MUTED);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
