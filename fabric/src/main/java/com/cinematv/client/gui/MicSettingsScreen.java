package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.SoundFx;
import com.cinematv.network.MicSettingsPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Réglages du micro d'une table DJ : volume, graves / médiums / aigus, écho (quantité + temps), réverbération. */
public class MicSettingsScreen extends Screen {
    private final Screen parent;
    private final BlockPos pos;
    private boolean dirty;
    private int ticks;

    public MicSettingsScreen(Screen parent, BlockPos pos) {
        super(Component.literal("Réglages du micro"));
        this.parent = parent;
        this.pos = pos;
    }

    private SoundFx fx() {
        return minecraft.level.getBlockEntity(pos) instanceof ClubDeviceBlockEntity dj ? dj.micFx : null;
    }

    @Override
    protected void init() {
        SoundFx f = fx();
        if (f == null) {
            onClose();
            return;
        }
        int w = 240, x = width / 2 - w / 2, y = 40;
        addRenderableWidget(slider(x, y, w, "Volume du micro", " %", 0, 200, () -> f.gain, v -> f.gain = v)); y += 24;
        addRenderableWidget(slider(x, y, w, "Graves", " dB", -24, 12, () -> f.eq[0], v -> { f.eq[0] = v; f.eq[1] = v / 2; })); y += 24;
        addRenderableWidget(slider(x, y, w, "Médiums (voix)", " dB", -24, 12, () -> f.eq[2], v -> f.eq[2] = v)); y += 24;
        addRenderableWidget(slider(x, y, w, "Aigus (présence)", " dB", -24, 12, () -> f.eq[3], v -> { f.eq[3] = v; f.eq[4] = v / 2; })); y += 24;
        addRenderableWidget(slider(x, y, w, "Écho", " %", 0, 90, () -> f.echo, v -> f.echo = v)); y += 24;
        addRenderableWidget(slider(x, y, w, "Temps de l'écho", " ms", 60, 800, () -> f.echoMs, v -> f.echoMs = v)); y += 24;
        addRenderableWidget(slider(x, y, w, "Réverbération", " %", 0, 100, () -> f.reverb, v -> f.reverb = v)); y += 24;
        addRenderableWidget(slider(x, y, w, "Autotune (0 = coupé)", " %", 0, 100, () -> f.autotune, v -> f.autotune = v)); y += 24;
        addRenderableWidget(slider(x, y, w, "Hauteur de la voix", " demi-tons", -12, 12, () -> f.pitch, v -> f.pitch = v)); y += 28;
        // Préréglages d'effets
        String[] names = {"Sono", "Talkie-walkie", "Bébé", "Monstre", "Robot", "Stade", "Radio", "Grotte"};
        int bw = (w - 6) / 4;
        for (int i = 0; i < names.length; i++) {
            int k = i;
            addRenderableWidget(Button.builder(Component.literal(names[i]), b -> {
                f.copyFrom(preset(k));
                dirty = true;
                rebuildWidgets();
            }).bounds(x + (i % 4) * (bw + 2), y + (i / 4) * 20, bw, 18).build());
        }
        y += 44;
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose()).bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    /** Effets prêts à l'emploi pour le micro. */
    private static SoundFx preset(int i) {
        SoundFx f = new SoundFx();
        switch (i) {
            case 1 -> { // talkie-walkie : bande étroite, saturé, sans grave ni aigu
                f.filter = 45; f.muffle = 35; f.eq[2] = 10; f.eq[0] = -24; f.eq[4] = -18; f.gain = 150;
            }
            case 2 -> { f.pitch = 8; f.eq[0] = -10; f.reverb = 10; }                 // bébé
            case 3 -> { f.pitch = -8; f.eq[0] = 6; f.reverb = 30; f.gain = 130; }     // monstre
            case 4 -> { f.autotune = 100; f.echo = 35; f.echoMs = 80; f.eq[3] = 6; }  // robot
            case 5 -> { f.echo = 45; f.echoMs = 420; f.reverb = 70; f.eq[0] = -6; }   // stade
            case 6 -> { f.filter = 30; f.muffle = 20; f.eq[2] = 6; f.eq[0] = -14; }   // radio
            case 7 -> { f.reverb = 95; f.echo = 30; f.echoMs = 650; }                  // grotte
            default -> f.copyFrom(ClubDeviceBlockEntity.defaultMicFx());               // sono
        }
        return f;
    }

    private AbstractSliderButton slider(int x, int y, int w, String label, String unit, int min, int max, IntSupplier get, IntConsumer set) {
        int range = max - min;
        return new AbstractSliderButton(x, y, w, 20, Component.empty(), (get.getAsInt() - min) / (double) range) {
            { updateMessage(); }

            @Override
            protected void updateMessage() {
                int v = min + (int) Math.round(value * range);
                setMessage(Component.literal(label + " : " + (min < 0 && v > 0 ? "+" : "") + v + unit));
            }

            @Override
            protected void applyValue() {
                set.accept(min + (int) Math.round(value * range));
                dirty = true;
            }
        };
    }

    private void send() {
        SoundFx f = fx();
        if (f != null) ModNetwork.CHANNEL.sendToServer(new MicSettingsPacket(pos, f));
        dirty = false;
    }

    @Override
    public void tick() {
        if (++ticks % 5 == 0 && dirty) send();
    }

    @Override
    public void removed() {
        if (dirty) send();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 37);
        Look.header(g, font, width, "MICRO DE LA TABLE DJ", "Lier un micro / une oreillette : accroupi + clic droit sur la table avec l'objet", Look.BLUE);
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
