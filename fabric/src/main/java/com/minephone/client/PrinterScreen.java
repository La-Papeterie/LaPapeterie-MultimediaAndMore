package com.minephone.client;

import com.minephone.client.gui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Petit écran de l'imprimante : choisir le réseau Wi-Fi et saisir la clé. */
public class PrinterScreen extends Screen {
    private final BlockPos pos;
    private String ssid;
    private boolean online;
    private long selected;
    private EditBox key;

    private final boolean owner;

    public PrinterScreen(BlockPos pos, String ssid, boolean online, boolean owner) {
        super(Component.literal("Imprimante"));
        this.owner = owner;
        this.pos = pos;
        this.ssid = ssid;
        this.online = online;
        ClientWifi.networks.clear();
        CompoundTag t = new CompoundTag();
        t.putLong("printer", pos.asLong());
        ClientWifi.send("wifi_scan", t);
    }

    public void connected(String s) {
        ssid = s;
        online = true;
        selected = 0;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        int cx = width / 2;
        key = new EditBox(font, cx - 90, height / 2 + 50, 120, 18, Component.literal("Clé"));
        key.setHint(Component.literal("Clé Wi-Fi"));
        key.setMaxLength(40);
        key.visible = selected != 0;
        addRenderableWidget(key);
        addRenderableWidget(Button.builder(Component.literal("Connecter"), b -> {
            CompoundTag t = new CompoundTag();
            t.putLong("printer", pos.asLong());
            t.putLong("box", selected);
            t.putString("key", key.getValue());
            ClientWifi.send("wifi_join", t);
        }).bounds(cx + 34, height / 2 + 50, 60, 18).build()).visible = selected != 0;
        addRenderableWidget(Button.builder(Component.literal("Fermer"), b -> onClose()).bounds(cx + 4, height / 2 + 76, 60, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Photocopie"), b -> minecraft.setScreen(new CopyScreen(pos)))
                .bounds(cx - 84, height / 2 + 76, 80, 18).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (!owner) { // pas à moi : photocopie seulement
            minecraft.setScreen(new CopyScreen(pos));
            return;
        }
        renderBackground(g);
        int cx = width / 2, y = height / 2 - 80;
        Ui.roundRect(g, cx - 110, y - 10, 220, 190, 8, 0xF0F4F4F6);
        g.drawCenteredString(font, "§lImprimante Wi-Fi", cx, y, 0xFF222222);
        g.drawCenteredString(font, online ? "Connectée à " + ssid : "Non connectée", cx, y + 14, online ? 0xFF2E8B57 : 0xFFC42B1C);
        g.drawString(font, "Réseaux à portée :", cx - 100, y + 32, 0xFF555555, false);
        int ry = y + 44;
        for (var n : ClientWifi.networks) {
            long box = n.getLong("box");
            boolean sel = box == selected;
            g.fill(cx - 100, ry, cx + 100, ry + 14, sel ? 0xFFD6E6FA : 0xFFFFFFFF);
            g.drawString(font, "≋ " + n.getString("ssid"), cx - 96, ry + 3, 0xFF222222, false);
            ry += 16;
            if (ry > y + 120) break;
        }
        if (ClientWifi.networks.isEmpty()) g.drawString(font, "Aucun réseau (box à moins de 40 blocs)", cx - 100, ry, 0xFF888888, false);
        g.drawString(font, "Imprime depuis le téléphone ou le PC du même réseau.", cx - 100, y + 168, 0xFF888888, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int cx = width / 2, ry = height / 2 - 80 + 44;
        for (var n : ClientWifi.networks) {
            if (mx >= cx - 100 && mx < cx + 100 && my >= ry && my < ry + 14) {
                selected = n.getLong("box");
                rebuildWidgets();
                setFocused(key);
                return true;
            }
            ry += 16;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
