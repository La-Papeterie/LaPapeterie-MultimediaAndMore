package com.cinematv.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Choix d'une radio (flux en direct). */
public class RadioScreen extends Screen {
    private final Screen parent;
    private final Consumer<String> onPick;

    public RadioScreen(Screen parent, Consumer<String> onPick) {
        super(Component.literal("Radio"));
        this.parent = parent;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        int w = 200, x = width / 2 - w / 2, y = 50;
        for (String[] r : DjScreen.RADIOS) {
            addRenderableWidget(Button.builder(Component.literal(r[0]), b -> onPick.accept(r[1])).bounds(x, y, w, 20).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.literal("Retour"), b -> minecraft.setScreen(parent))
                .bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 25);
        Look.header(g, font, width, "RADIOS EN DIRECT", null, Look.ORANGE);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
