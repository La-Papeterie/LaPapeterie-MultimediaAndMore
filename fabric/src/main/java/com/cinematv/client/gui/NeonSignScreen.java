package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.client.ClubFxRenderer;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.NeonSignPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Enseigne néon personnalisée : texte libre, pictogramme et taille. La couleur se choisit à l'ordinateur ou à l'outil. */
public class NeonSignScreen extends Screen {
    private final Screen parent;
    private final BlockPos pos;
    private EditBox text;
    private int icon, size;
    private boolean loaded;

    public NeonSignScreen(Screen parent, BlockPos pos) {
        super(Component.literal("Enseigne néon"));
        this.parent = parent;
        this.pos = pos;
    }

    private ClubDeviceBlockEntity be() {
        return minecraft.level.getBlockEntity(pos) instanceof ClubDeviceBlockEntity b ? b : null;
    }

    @Override
    protected void init() {
        ClubDeviceBlockEntity be = be();
        if (be == null) {
            onClose();
            return;
        }
        String prev = text != null ? text.getValue() : be.neonText;
        if (be.kind() == com.cinematv.block.ClubDeviceBlock.Kind.NEON_LOGO) prev = "";
        if (!loaded) {
            icon = be.neonIcon;
            size = be.neonSize;
            loaded = true;
        }
        int cx = width / 2, w = 240, y = 50;
        boolean logo = be.kind() == com.cinematv.block.ClubDeviceBlock.Kind.NEON_LOGO;
        text = new EditBox(font, cx - w / 2, y, w, 20, Component.literal("Texte"));
        text.visible = !logo;
        text.setMaxLength(24);
        text.setValue(prev);
        text.setHint(Component.literal("Ex. : OPEN, VIP, Bar à cocktails"));
        text.setResponder(s -> apply());
        addRenderableWidget(text);
        y += 30;
        addRenderableWidget(Button.builder(Component.literal("Pictogramme : " + ClubFxRenderer.ICONS[icon]), b -> {
            icon = (icon + 1) % ClubFxRenderer.ICONS.length;
            apply();
            rebuildWidgets();
        }).bounds(cx - w / 2, y, w, 20).build());
        y += 26;
        addRenderableWidget(new AbstractSliderButton(cx - w / 2, y, w, 20, Component.empty(), (size - 30) / 370.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal("Taille : " + (30 + (int) Math.round(value * 370)) + " %")); }
            @Override protected void applyValue() { size = 30 + (int) Math.round(value * 370); apply(); }
        });
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose()).bounds(cx - 50, height - 28, 100, 20).build());
    }

    private void apply() {
        ClubDeviceBlockEntity be = be();
        if (be == null || text == null) return;
        be.neonText = text.getValue();
        be.neonIcon = icon;
        be.neonSize = size;
        ModNetwork.CHANNEL.sendToServer(new NeonSignPacket(pos, text.getValue(), icon, size));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, true);
        Look.card(g, children(), 37);
        Look.header(g, font, width, "ENSEIGNE NÉON", "Couleur : depuis l'ordinateur de gestion ou avec l'outil de réglage", Look.PINK);
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
