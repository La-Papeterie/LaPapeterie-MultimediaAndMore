package com.cinematv.client.gui;

import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.client.ClientHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Réglages : taille de l'écran (en blocs) et volume. */
public class TvSettingsScreen extends Screen {
    private final Screen parent;
    private final ScreenBlockEntity be;
    private int w, h, volume;

    /** Écran OS (sneak + clic droit) : seulement la taille, le reste passe par la télécommande. */
    private boolean sizeOnly;

    public TvSettingsScreen(Screen parent, ScreenBlockEntity be, boolean sizeOnly) {
        this(parent, be);
        this.sizeOnly = sizeOnly;
    }

    public TvSettingsScreen(Screen parent, ScreenBlockEntity be) {
        super(Component.literal("Réglages"));
        this.parent = parent;
        this.be = be;
        this.w = be.getWidth();
        this.h = be.getHeight();
        this.volume = be.getVolume();
    }

    @Override
    protected void init() {
        int cx = width / 2, y = 60;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> w = Mth.clamp(w - 1, 1, ScreenBlockEntity.MAX_SIZE))
                .bounds(cx - 100, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> w = Mth.clamp(w + 1, 1, ScreenBlockEntity.MAX_SIZE))
                .bounds(cx + 80, y, 20, 20).build());
        y += 30;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> h = Mth.clamp(h - 1, 1, ScreenBlockEntity.MAX_SIZE))
                .bounds(cx - 100, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> h = Mth.clamp(h + 1, 1, ScreenBlockEntity.MAX_SIZE))
                .bounds(cx + 80, y, 20, 20).build());
        y += 30;
        addRenderableWidget(Button.builder(Component.literal("Format 16:9"), b -> h = Mth.clamp(Math.round(w * 9 / 16f), 1, ScreenBlockEntity.MAX_SIZE))
                .bounds(cx - 100, y, 200, 20).build());
        y += 30;
        if (!sizeOnly) addRenderableWidget(new AbstractSliderButton(cx - 100, y, 200, 20, Component.empty(), volume / 100.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal("Volume : " + (int) Math.round(value * 100) + " %")); }
            @Override protected void applyValue() { volume = (int) Math.round(value * 100); }
        });
        addRenderableWidget(Button.builder(Component.literal("Appliquer"), b -> { apply(); minecraft.setScreen(parent); })
                .bounds(cx - 100, height - 30, 95, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Annuler"), b -> minecraft.setScreen(parent))
                .bounds(cx + 5, height - 30, 95, 20).build());
    }

    private void apply() {
        ClientHooks.send(be, be.getUrl(), w, h, volume, be.isPowered());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 25);
        Look.header(g, font, width, "RÉGLAGES DE L'ÉCRAN", null, Look.BLUE);
        g.drawCenteredString(font, "Largeur : " + w + " blocs", width / 2, 66, Look.TEXT);
        g.drawCenteredString(font, "Hauteur : " + h + " blocs", width / 2, 96, Look.TEXT);
        super.render(g, mouseX, mouseY, pt);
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
