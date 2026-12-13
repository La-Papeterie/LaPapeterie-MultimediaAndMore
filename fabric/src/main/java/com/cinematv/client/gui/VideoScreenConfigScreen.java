package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.NamedDevice;
import com.cinematv.block.VideoScreenBlockEntity;
import com.cinematv.network.ConfigureVideoScreenPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Réglages d'un "Screen" : taille de l'image et table DJ dont il affiche la fenêtre vidéo. */
public class VideoScreenConfigScreen extends Screen {
    private final BlockPos pos;
    private int w, h;
    private BlockPos booth;
    private final List<BlockPos> booths = new ArrayList<>();

    public VideoScreenConfigScreen(BlockPos pos) {
        super(Component.literal("Screen"));
        this.pos = pos;
    }

    private VideoScreenBlockEntity be() {
        return minecraft.level.getBlockEntity(pos) instanceof VideoScreenBlockEntity v ? v : null;
    }

    @Override
    protected void init() {
        VideoScreenBlockEntity be = be();
        if (be == null) {
            onClose();
            return;
        }
        if (booths.isEmpty()) {
            w = be.width;
            h = be.height;
            booth = be.booth;
            for (BlockPos d : ClubDeviceBlockEntity.CLIENT_DJ) if (d.distSqr(pos) < 96 * 96) booths.add(d);
            booths.sort(java.util.Comparator.comparingDouble(d -> d.distSqr(pos)));
        }
        int cx = width / 2, y = 50, bw = 220;
        int max = VideoScreenBlockEntity.MAX_SIZE;
        addRenderableWidget(new AbstractSliderButton(cx - bw / 2, y, bw, 20, Component.empty(), (w - 1) / (double) (max - 1)) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal("Largeur : " + (1 + (int) Math.round(value * (max - 1))) + " blocs")); }
            @Override protected void applyValue() { w = 1 + (int) Math.round(value * (max - 1)); send(); }
        });
        y += 24;
        addRenderableWidget(new AbstractSliderButton(cx - bw / 2, y, bw, 20, Component.empty(), (h - 1) / (double) (max - 1)) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal("Hauteur : " + (1 + (int) Math.round(value * (max - 1))) + " blocs")); }
            @Override protected void applyValue() { h = 1 + (int) Math.round(value * (max - 1)); send(); }
        });
        y += 24;
        addRenderableWidget(Button.builder(Component.literal("Format 16:9 (selon la largeur)"), b -> {
            h = Math.max(1, Math.round(w * 9 / 16f));
            send();
            rebuildWidgets();
        }).bounds(cx - bw / 2, y, bw, 20).build());
        y += 34;
        addRenderableWidget(Button.builder(Component.literal(boothLabel()), b -> {
            int i = booth == null ? -1 : booths.indexOf(booth);
            i++;
            booth = i >= booths.size() ? null : booths.get(i);
            send();
            rebuildWidgets();
        }).bounds(cx - bw / 2, y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
    }

    private String boothLabel() {
        if (booth == null) return "Source : table DJ la plus proche";
        return "Source : " + NamedDevice.displayName(minecraft.level, booth) + " (" + booth.toShortString() + ")";
    }

    private void send() {
        VideoScreenBlockEntity be = be();
        if (be == null) return;
        be.width = w;
        be.height = h;
        be.booth = booth;
        ModNetwork.CHANNEL.sendToServer(new ConfigureVideoScreenPacket(pos, w, h, booth));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, true);
        Look.card(g, children(), 37);
        Look.header(g, font, width, "ÉCRAN VIDÉO DE LA TABLE DJ", "Lier aussi avec l'outil de réglage : accroupi + clic sur l'écran, puis clic sur la table", Look.BLUE);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
