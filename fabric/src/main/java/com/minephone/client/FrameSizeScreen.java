package com.minephone.client;

import com.minephone.block.PhotoFrameBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Taille d'un cadre photo, en blocs (1 à 8), comme le réglage des écrans. */
public class FrameSizeScreen extends Screen {
    private final BlockPos pos;
    private int w, h;

    private FrameSizeScreen(BlockPos pos, int w, int h) {
        super(Component.literal("Taille du cadre"));
        this.pos = pos;
        this.w = w;
        this.h = h;
    }

    public static void open(BlockPos pos, int w, int h) {
        Minecraft.getInstance().setScreen(new FrameSizeScreen(pos, w, h));
    }

    @Override
    protected void init() {
        int cx = width / 2, cy = height / 2;
        addRenderableWidget(Button.builder(Component.literal("−"), b -> set(w - 1, h)).bounds(cx - 70, cy - 20, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> set(w + 1, h)).bounds(cx + 50, cy - 20, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("−"), b -> set(w, h - 1)).bounds(cx - 70, cy + 6, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> set(w, h + 1)).bounds(cx + 50, cy + 6, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("OK"), b -> onClose()).bounds(cx - 30, cy + 36, 60, 20).build());
    }

    private void set(int nw, int nh) {
        w = Mth.clamp(nw, 1, PhotoFrameBlock.MAX_SIZE);
        h = Mth.clamp(nh, 1, PhotoFrameBlock.MAX_SIZE);
        CompoundTag t = ClientPhone.action("frame_size");
        t.putLong("pos", pos.asLong());
        t.putInt("w", w);
        t.putInt("h", h);
        com.minephone.network.Net.toServer(t);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int cx = width / 2, cy = height / 2;
        g.drawCenteredString(font, "Taille du cadre", cx, cy - 46, 0xFFFFFFFF);
        g.drawCenteredString(font, "Largeur : " + w, cx, cy - 14, 0xFFE0E0E0);
        g.drawCenteredString(font, "Hauteur : " + h, cx, cy + 12, 0xFFE0E0E0);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
