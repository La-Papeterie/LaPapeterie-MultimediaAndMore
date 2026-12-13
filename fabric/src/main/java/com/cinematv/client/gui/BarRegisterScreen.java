package com.cinematv.client.gui;

import com.cinematv.shop.BarPrices;
import com.cinematv.compat.Eco;
import com.cinematv.drink.Drink;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.ShopPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Prix du bar d'une caisse Économie « boîte de nuit » : prix de chaque verre et de chaque bouteille (vide ou 0 = pas à la carte). */
public class BarRegisterScreen extends Screen {
    private final Screen parent;
    private final BlockPos pos;
    private final EditBox[] glass = new EditBox[BarPrices.MENU.length], bottle = new EditBox[BarPrices.MENU.length];
    private int top;

    public BarRegisterScreen(Screen parent, BlockPos pos) {
        super(Component.literal("Caisse du bar"));
        this.parent = parent;
        this.pos = pos;
    }

    private BarPrices be() {
        var be = minecraft.level.getBlockEntity(pos);
        return com.cinematv.compat.EcoBar.isClub(be) ? com.cinematv.compat.EcoBar.read(be) : null;
    }

    private EditBox box(int x, int y, int w, String hint, String value) {
        EditBox b = new EditBox(font, x, y, w, 16, Component.literal(hint));
        b.setMaxLength(10);
        b.setHint(Component.literal(hint));
        b.setValue(value);
        return addRenderableWidget(b);
    }

    @Override
    protected void init() {
        BarPrices r = be();
        if (r == null) {
            onClose();
            return;
        }
        top = 46;
        int n = BarPrices.MENU.length, half = (n + 1) / 2, colW = 210, x0 = width / 2 - colW;
        for (int i = 0; i < n; i++) {
            int x = x0 + (i / half) * colW, y = top + (i % half) * 19;
            glass[i] = box(x + 100, y, 48, "Verre", r.glass[i] > 0 ? Eco.edit(r.glass[i]) : "");
            bottle[i] = box(x + 152, y, 48, "Bout.", r.bottle[i] > 0 ? Eco.edit(r.bottle[i]) : "");
        }
        addRenderableWidget(Button.builder(Component.literal("Enregistrer"), b -> save()).bounds(width / 2 - 105, height - 26, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose()).bounds(width / 2 + 5, height - 26, 100, 20).build());
    }

    private void save() {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < BarPrices.MENU.length; i++) {
            String id = BarPrices.MENU[i].id;
            t.putLong("G_" + id, Math.max(0, Eco.parse(glass[i].getValue())));
            t.putLong("B_" + id, Math.max(0, Eco.parse(bottle[i].getValue())));
        }
        ModNetwork.CHANNEL.sendToServer(ShopPacket.settings(pos, t));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        int n = BarPrices.MENU.length, half = (n + 1) / 2, colW = 210, x0 = width / 2 - colW;
        Look.panel(g, x0 - 8, top - 16, x0 + 2 * colW + 4, top + half * 19 + 4, 6, 0xFF161B26);
        Look.header(g, font, width, "BOÎTE DE NUIT · PRIX DU BAR (€)", null, Look.GOLD);
        g.fill(x0 + colW - 4, top - 12, x0 + colW - 3, top + half * 19, 0x30FFFFFF);
        for (int c = 0; c < 2; c++) {
            g.drawString(font, "Verre", x0 + c * colW + 100, top - 11, Look.LABEL);
            g.drawString(font, "Bouteille", x0 + c * colW + 152, top - 11, Look.LABEL);
        }
        for (int i = 0; i < n; i++) {
            Drink d = BarPrices.MENU[i];
            int x = x0 + (i / half) * colW, y = top + (i % half) * 19;
            if (i % 2 == 0) g.fill(x - 4, y, x + colW - 8, y + 18, 0x0CFFFFFF);
            g.drawString(font, ShopScreen.Clip.fit(font, d.name + (d.alcohol ? " " + d.degree + "°" : ""), 95), x, y + 5, Look.TEXT);
        }
        Look.footer(g, font, width, height - 40, "Case vide = pas à la carte · un verre servi = 2 doses d'alcool ou 4 de diluant", Look.MUTED);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
