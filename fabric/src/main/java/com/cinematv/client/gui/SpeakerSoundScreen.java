package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.SoundFx;
import com.cinematv.client.SoundZones;
import com.cinematv.network.ConfigureSpeakerPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Réglages du SON d'une ou plusieurs enceintes (rien d'autre) : volume, zone de diffusion (boîte autour de
 * l'enceinte, jusqu'à 32 blocs de chaque côté), hauteur, fondu, et effets propres à l'enceinte
 * (égaliseur, son étouffé "extérieur", réverbération, écho, filtre).
 * Tant que ce menu est ouvert, la zone est dessinée dans le monde.
 */
public class SpeakerSoundScreen extends Screen {
    private static final String[] EQ_NAMES = {"Graves 60 Hz", "Bas-médiums 250 Hz", "Médiums 1 kHz", "Présence 4 kHz", "Aigus 12 kHz"};

    private final Screen parent;
    private final java.util.List<BlockPos> positions;
    private final BlockPos pos; // enceinte de référence (valeurs affichées)
    private boolean dirty;
    private int ticks;

    public SpeakerSoundScreen(Screen parent, BlockPos pos) {
        this(parent, java.util.List.of(pos));
    }

    /** Plusieurs enceintes : les réglages s'appliquent à toutes. */
    public SpeakerSoundScreen(Screen parent, java.util.List<BlockPos> positions) {
        super(Component.literal("Son des enceintes"));
        this.parent = parent;
        this.positions = java.util.List.copyOf(positions);
        this.pos = positions.get(0);
    }

    /** Recopie les valeurs de l'enceinte de référence sur les autres (aperçu côté client). */
    private void copyToGroup() {
        ClubDeviceBlockEntity ref = be();
        if (ref == null) return;
        for (BlockPos p : positions) {
            if (minecraft.level.getBlockEntity(p) instanceof ClubDeviceBlockEntity o && o != ref) {
                o.spkVolume = ref.spkVolume;
                o.zWest = ref.zWest;
                o.zEast = ref.zEast;
                o.zNorth = ref.zNorth;
                o.zSouth = ref.zSouth;
                o.zDown = ref.zDown;
                o.zUp = ref.zUp;
                o.fadeDist = ref.fadeDist;
                o.speakerFx.copyFrom(ref.speakerFx);
            }
        }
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
        SoundZones.EDITING.clear();
        SoundZones.EDITING.addAll(positions);
        SoundFx fx = be.speakerFx;
        int colW = Math.min(200, (width - 30) / 2);
        int lx = width / 2 - colW - 5, rx = width / 2 + 5;
        int max = ClubDeviceBlockEntity.MAX_RANGE;

        // ---- Colonne gauche : volume et zone
        int y = 40;
        addRenderableWidget(slider(lx, y, colW, "Volume", " %", 0, 100, () -> be.spkVolume, v -> be.spkVolume = v));
        y += 26;
        addRenderableWidget(slider(lx, y, colW, "Ouest", " blocs", 0, max, () -> be.zWest, v -> be.zWest = v));
        y += 22;
        addRenderableWidget(slider(lx, y, colW, "Est", " blocs", 0, max, () -> be.zEast, v -> be.zEast = v));
        y += 22;
        addRenderableWidget(slider(lx, y, colW, "Nord", " blocs", 0, max, () -> be.zNorth, v -> be.zNorth = v));
        y += 22;
        addRenderableWidget(slider(lx, y, colW, "Sud", " blocs", 0, max, () -> be.zSouth, v -> be.zSouth = v));
        y += 22;
        addRenderableWidget(slider(lx, y, colW, "Hauteur au-dessus", " blocs", 0, 16, () -> be.zUp, v -> be.zUp = v));
        y += 22;
        addRenderableWidget(slider(lx, y, colW, "Profondeur en dessous", " blocs", 0, 16, () -> be.zDown, v -> be.zDown = v));
        y += 22;
        addRenderableWidget(slider(lx, y, colW, "Fondu après la zone", " blocs", 0, 16, () -> be.fadeDist, v -> be.fadeDist = v));

        // ---- Colonne droite : effets de l'enceinte
        y = 40;
        for (int i = 0; i < 5; i++) {
            final int b = i;
            addRenderableWidget(slider(rx, y, colW, EQ_NAMES[i], " dB", -24, 12, () -> fx.eq[b], v -> fx.eq[b] = v));
            y += 22;
        }
        y += 4;
        addRenderableWidget(slider(rx, y, colW, "Étouffé (extérieur)", " %", 0, 100, () -> fx.muffle, v -> fx.muffle = v));
        y += 22;
        addRenderableWidget(slider(rx, y, colW, "Réverbération", " %", 0, 100, () -> fx.reverb, v -> fx.reverb = v));
        y += 22;
        addRenderableWidget(slider(rx, y, colW, "Écho", " %", 0, 100, () -> fx.echo, v -> fx.echo = v));
        y += 22;
        addRenderableWidget(slider(rx, y, colW, "Filtre (- grave / + aigu)", "", -100, 100, () -> fx.filter, v -> fx.filter = v));

        int by = height - 26;
        addRenderableWidget(Button.builder(Component.literal("Préréglage : extérieur"), b -> {
            fx.copyFrom(new SoundFx());
            fx.muffle = 70;
            fx.eq[0] = 6;
            fx.eq[4] = -12;
            fx.reverb = 10;
            changed();
            rebuildWidgets();
        }).bounds(width / 2 - 205, by, 130, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Effets à zéro"), b -> {
            fx.copyFrom(new SoundFx());
            changed();
            rebuildWidgets();
        }).bounds(width / 2 - 70, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose())
                .bounds(width / 2 + 35, by, 100, 20).build());
    }

    private void changed() {
        copyToGroup();
        dirty = true;
    }

    private AbstractSliderButton slider(int x, int y, int w, String label, String unit, int min, int max,
                                        IntSupplier get, IntConsumer set) {
        int range = max - min;
        return new AbstractSliderButton(x, y, w, 20, Component.empty(), (get.getAsInt() - min) / (double) range) {
            {
                updateMessage();
            }

            private int current() {
                return min + (int) Math.round(value * range);
            }

            @Override
            protected void updateMessage() {
                int v = current();
                setMessage(Component.literal(label + " : " + (min < 0 && v > 0 ? "+" : "") + v + unit));
            }

            @Override
            protected void applyValue() {
                set.accept(current()); // aperçu immédiat
                changed();
            }
        };
    }

    @Override
    public void tick() {
        // Envoie au serveur au plus 4 fois par seconde pendant qu'on bouge les curseurs
        if (++ticks % 5 == 0 && dirty) send();
    }

    private void send() {
        ClubDeviceBlockEntity be = be();
        if (be == null) return;
        dirty = false;
        for (BlockPos p : positions) {
            ModNetwork.CHANNEL.sendToServer(new ConfigureSpeakerPacket(p, be.spkVolume, be.zone(), be.fadeDist, be.speakerFx));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        // Fond léger : on voit la zone dessinée dans le monde derrière le menu
        Look.backdrop(g, width, height, true);
        Look.card(g, children(), 25);
        Look.header(g, font, width, positions.size() > 1 ? "SON DE " + positions.size() + " ENCEINTES" : "SON DE L'ENCEINTE", null, Look.BLUE);
        int colW = Math.min(200, (width - 30) / 2);
        g.drawCenteredString(font, "Zone de diffusion", width / 2 - 5 - colW / 2, 28, Look.LABEL);
        g.drawCenteredString(font, "Effets de l'enceinte", width / 2 + 5 + colW / 2, 28, Look.LABEL);
        ClubDeviceBlockEntity be = be();
        if (be != null) {
            String src = be.linkedSource == null ? "Source : la plus proche (lier avec l'outil son)"
                    : "Source liée : " + be.linkedSource.toShortString();
            Look.footer(g, font, width, height - 40, src, Look.MUTED);
        }
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public void removed() {
        if (dirty) send();
        SoundZones.EDITING.clear();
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
