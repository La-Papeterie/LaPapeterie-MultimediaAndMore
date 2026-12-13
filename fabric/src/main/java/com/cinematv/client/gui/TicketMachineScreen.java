package com.cinematv.client.gui;

import com.cinematv.block.TicketMachineBlockEntity;
import com.cinematv.compat.Eco;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.ShopPacket;
import com.cinematv.network.TicketMachinePacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/**
 * Réglages du distributeur (ordinateur de gestion ou outil de réglage) : entreprise, soirée, et pour chaque
 * formule (journée, semaine, abonnement) son prix, sa durée de validité et son activation. Impression de tickets offerts.
 */
public class TicketMachineScreen extends Screen {
    private final Screen parent;
    private final BlockPos pos;
    private EditBox company, event, holder, giftDays;
    private final EditBox[] price = new EditBox[3], days = new EditBox[3];
    private final boolean[] on = new boolean[3];
    private int rowsY;

    public TicketMachineScreen(BlockPos pos) {
        this(null, pos);
    }

    public TicketMachineScreen(Screen parent, BlockPos pos) {
        super(Component.literal("Distributeur de tickets"));
        this.parent = parent;
        this.pos = pos;
    }

    private TicketMachineBlockEntity be() {
        return minecraft.level.getBlockEntity(pos) instanceof TicketMachineBlockEntity m ? m : null;
    }

    private EditBox box(int x, int y, int w, String hint, String value, int max) {
        EditBox b = new EditBox(font, x, y, w, 18, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        b.setValue(value);
        return addRenderableWidget(b);
    }

    @Override
    protected void init() {
        TicketMachineBlockEntity m = be();
        if (m == null) {
            onClose();
            return;
        }
        int cx = width / 2, w = 300, x = cx - w / 2, y = 34;
        company = box(x, y, 145, "Nom de l'entreprise", m.company, 32);
        event = box(x + 155, y, 145, "Soirée (facultatif)", m.event, 32);
        y += 34;
        rowsY = y;
        for (int i = 0; i < 3; i++) {
            on[i] = m.enabled[i];
            final int k = i;
            addRenderableWidget(Button.builder(label(i), b -> {
                on[k] = !on[k];
                b.setMessage(label(k));
            }).bounds(x, y, 130, 18).build());
            price[i] = box(x + 140, y, 75, "Prix €", Eco.edit(m.price[i]), 10);
            days[i] = box(x + 225, y, 75, "Jours", String.valueOf(m.days[i]), 4);
            y += 22;
        }
        y += 4;
        addRenderableWidget(Button.builder(Component.literal("Enregistrer les réglages"), b -> save()).bounds(x, y, w, 20).build());
        y += 34;
        holder = box(x, y, 190, "Titulaire du ticket offert", "", 32);
        giftDays = box(x + 200, y, 100, "Jours", "1", 4);
        y += 22;
        addRenderableWidget(Button.builder(Component.literal("Imprimer un ticket offert"), b ->
                ModNetwork.CHANNEL.sendToServer(new TicketMachinePacket(pos, 1, event.getValue(), 0, 0,
                        holder.getValue(), "", giftDays.getValue()))).bounds(x, y, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose()).bounds(cx - 50, height - 26, 100, 20).build());
    }

    private Component label(int i) {
        return Component.literal((on[i] ? "§a✔ " : "§7✖ ") + TicketMachineBlockEntity.NAMES[i]);
    }

    private void save() {
        TicketMachineBlockEntity m = be();
        CompoundTag t = new CompoundTag();
        t.putString("Company", company.getValue());
        t.putString("Event", event.getValue());
        for (int i = 0; i < 3; i++) {
            long p = Eco.parse(price[i].getValue());
            t.putLong("Price" + i, p < 0 ? (m != null ? m.price[i] : 0) : p);
            int d;
            try {
                d = Integer.parseInt(days[i].getValue().trim());
            } catch (NumberFormatException e) {
                d = m != null ? m.days[i] : 1;
            }
            t.putInt("Days" + i, d);
            t.putBoolean("On" + i, on[i]);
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
        Look.card(g, children(), 37);
        Look.header(g, font, width, "DISTRIBUTEUR DE TICKETS", "Paiement en espèces ou par carte (La Papeterie - Économie) · recette versée au gérant", Look.GOLD);
        int x = width / 2 - 150;
        g.drawString(font, "Formule", x, rowsY - 10, Look.LABEL);
        g.drawString(font, "Prix (€)", x + 140, rowsY - 10, Look.LABEL);
        g.drawString(font, "Validité (jours)", x + 225, rowsY - 10, Look.LABEL);
        g.drawString(font, "Abonnement : prélevé automatiquement à chaque fin de période", x, rowsY + 3 * 22 + 30, Look.MUTED);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
