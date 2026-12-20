package com.minephone.client;

import com.minephone.client.gui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Regarder une impression : feuille A4 de texte ou photo sur papier. */
public class PrintScreen extends Screen {
    private final CompoundTag d;
    private final boolean photo;
    private int scroll;
    private boolean started;

    private PrintScreen(CompoundTag d, boolean photo) {
        super(Component.literal("Impression"));
        this.d = d;
        this.photo = photo;
    }

    public static void open(CompoundTag d, boolean photo) {
        Minecraft.getInstance().setScreen(new PrintScreen(d, photo));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xA0000000);
        if (photo) {
            int w = Math.min(width - 60, 300), h = w * 3 / 4 + 30;
            int x = (width - w) / 2, y = (height - h) / 2;
            g.fill(x, y, x + w, y + h, 0xFFF8F8F4);
            long pid = d.getLong("pid");
            if (VideoCache.isVideo(pid) && !started) { // vidéo imprimée : elle se lance avec le son
                started = true;
                VideoCache.play(pid);
            }
            var p = VideoCache.isVideo(pid) ? VideoCache.frame(pid) : PhotoCache.print(d);
            if (p != null) {
                float s = Math.min((w - 16f) / p.w(), (h - 40f) / p.h());
                int dw = (int) (p.w() * s), dh = (int) (p.h() * s);
                g.blit(p.tex(), x + (w - dw) / 2, y + 8 + (h - 40 - dh) / 2, dw, dh, 0, 0, p.w(), p.h(), p.w(), p.h());
            } else g.drawCenteredString(font, "Chargement…", width / 2, height / 2, 0xFF888888);
            g.drawCenteredString(font, d.getString("title"), width / 2, y + h - 18, 0xFF333333);
            return;
        }
        int w = Math.min(width - 60, 220), h = Math.min(height - 30, (int) (w * 1.41f));
        int x = (width - w) / 2, y = (height - h) / 2;
        g.fill(x, y, x + w, y + h, 0xFFFDFDFB);
        g.fill(x + w, y + 3, x + w + 3, y + h + 3, 0x60000000);
        g.enableScissor(x, y + 6, x + w, y + h - 6);
        int ty = y + 12 - scroll;
        if (!d.getString("title").isEmpty()) {
            g.drawString(font, "§l" + d.getString("title"), x + 12, ty, 0xFF111111, false);
            ty += 16;
        }
        for (String para : d.getString("text").split("\n", -1)) {
            for (String l : Ui.wrap(font, para.isEmpty() ? " " : para, w - 24)) {
                g.drawString(font, l, x + 12, ty, 0xFF222222, false);
                ty += 10;
            }
        }
        g.disableScissor();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll = Math.max(0, scroll - (int) (delta * 12));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
