package com.cinematv.client.gui;

import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.UpdateAudioFxPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Appli "Effets audio" de l'OS : presets, égaliseur 5 bandes, réverbération, vitesse. */
public class TvAudioScreen extends Screen {
    private record Preset(String name, int[] eq, int reverb, int speed) {}

    private static final Preset[] PRESETS = {
            new Preset("Normal", new int[]{0, 0, 0, 0, 0}, 0, 100),
            new Preset("Bass boost", new int[]{9, 4, 0, 0, 0}, 0, 100),
            new Preset("Nightcore", new int[]{2, 0, 0, 2, 3}, 0, 125),
            new Preset("Concert", new int[]{2, 0, 0, 1, 2}, 35, 100),
            new Preset("Club", new int[]{6, 2, -1, 2, 4}, 10, 100),
            new Preset("Voix", new int[]{-3, -1, 4, 3, 0}, 0, 100),
            new Preset("Slowed + reverb", new int[]{3, 0, 0, -1, -2}, 45, 85),
    };

    private final Screen parent;
    private final ScreenBlockEntity be;
    private final List<Slider> sliders = new ArrayList<>();
    private boolean dirty;
    private int ticks;

    public TvAudioScreen(Screen parent, ScreenBlockEntity be) {
        super(Component.literal("Effets audio"));
        this.parent = parent;
        this.be = be;
    }

    @Override
    protected void init() {
        sliders.clear();
        int cx = width / 2;
        // Presets (2 lignes)
        int bw = 74, gap = 4, perRow = 4;
        for (int i = 0; i < PRESETS.length; i++) {
            Preset p = PRESETS[i];
            int row = i / perRow, col = i % perRow;
            int rowCount = Math.min(perRow, PRESETS.length - row * perRow);
            int x0 = cx - (rowCount * bw + (rowCount - 1) * gap) / 2;
            addRenderableWidget(Button.builder(Component.literal(p.name), b -> applyPreset(p))
                    .bounds(x0 + col * (bw + gap), 34 + row * 24, bw, 20).build());
        }
        // Égaliseur
        int y = 92, w = 150, colGap = 10;
        int left = cx - w - colGap / 2, right = cx + colGap / 2;
        for (int i = 0; i < ScreenBlockEntity.EQ_BANDS.length; i++) {
            int band = i;
            int x = i < 3 ? left : right, yy = y + (i < 3 ? i : i - 3) * 24;
            sliders.add(addRenderableWidget(new Slider(x, yy, w, -12, 12,
                    () -> be.eq[band], v -> be.eq[band] = v,
                    v -> ScreenBlockEntity.EQ_LABELS[band] + " : " + (v > 0 ? "+" : "") + v + " dB")));
        }
        sliders.add(addRenderableWidget(new Slider(right, y + 48, w, 0, 100,
                () -> be.reverb, v -> be.reverb = v, v -> "Réverb : " + v + " %")));
        sliders.add(addRenderableWidget(new Slider(cx - 100, y + 80, 200, 50, 150,
                () -> be.speed, v -> be.speed = v, v -> "Vitesse : " + v + " %" + (v == 100 ? "" : " (hauteur modifiée)"))));
        addRenderableWidget(Button.builder(Component.literal("Retour"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
    }

    private void applyPreset(Preset p) {
        System.arraycopy(p.eq, 0, be.eq, 0, be.eq.length);
        be.reverb = p.reverb;
        be.speed = p.speed;
        sliders.forEach(Slider::sync);
        dirty = true;
    }

    @Override
    public void tick() {
        if (++ticks % 5 == 0 && dirty) send();
    }

    private void send() {
        dirty = false;
        ModNetwork.CHANNEL.sendToServer(new UpdateAudioFxPacket(be.getBlockPos(), be.eq.clone(), be.reverb, be.speed));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 25);
        Look.header(g, font, width, "EFFETS AUDIO", null, Look.BLUE);
        g.drawCenteredString(font, "Égaliseur", width / 2, 82, Look.LABEL);
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public void removed() {
        if (dirty) send();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Curseur entier [min, max] relié à un champ de l'écran ; aperçu immédiat. */
    private class Slider extends AbstractSliderButton {
        private final int min, max;
        private final java.util.function.IntSupplier get;
        private final java.util.function.IntConsumer set;
        private final java.util.function.IntFunction<String> label;

        Slider(int x, int y, int w, int min, int max, java.util.function.IntSupplier get,
               java.util.function.IntConsumer set, java.util.function.IntFunction<String> label) {
            super(x, y, w, 20, Component.empty(), (get.getAsInt() - min) / (double) (max - min));
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
            this.label = label;
            updateMessage();
        }

        private int intValue() {
            return min + (int) Math.round(value * (max - min));
        }

        void sync() {
            value = (get.getAsInt() - min) / (double) (max - min);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label.apply(intValue())));
        }

        @Override
        protected void applyValue() {
            set.accept(intValue());
            dirty = true;
        }
    }
}
