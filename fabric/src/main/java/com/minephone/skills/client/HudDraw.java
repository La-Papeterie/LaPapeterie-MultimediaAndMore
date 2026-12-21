package com.minephone.skills.client;

import com.minephone.client.Hd;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Formes à bords lissés (anneaux, disques, capsules), icônes et texte du HUD. */
final class HudDraw {
    private HudDraw() {}

    static final int HEART = 0, FOOD = 1, DROP = 2, WC = 3, AIR = 4, SHIELD = 5, DUMBBELL = 6, RUNNER = 7, CAP = 8, CHAT = 9, BOLT = 10,
            MOUSE_L = 11, MOUSE_R = 12, BOOK = 13;
    private static final ResourceLocation ICONS = new ResourceLocation("multimedia", "textures/gui/hud_icons.png");

    private static BufferBuilder buf;
    private static Matrix4f mat;

    private static void begin(GuiGraphics g) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        mat = g.pose().last().pose();
        buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void end() {
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }

    private static void v(float x, float y, int c) {
        buf.vertex(mat, x, y, 0).color(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24).endVertex();
    }

    /** Quadrilatère a-b-c-d ; a et b ont la couleur c0, c et d la couleur c1. */
    private static void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int c0, int c1) {
        v(ax, ay, c0);
        v(bx, by, c0);
        v(cx, cy, c1);
        v(ax, ay, c0);
        v(cx, cy, c1);
        v(dx, dy, c1);
    }

    /** Agrandissement en cours du HUD. */
    static float zoom = 1;

    /** Un pixel écran, en unités de dessin : largeur du fondu des bords. */
    private static float px() {
        return (float) (1 / Minecraft.getInstance().getWindow().getGuiScale()) / zoom;
    }

    static int alpha(int c, float a) {
        return c & 0xFFFFFF | Math.round((c >>> 24) * Mth.clamp(a, 0, 1)) << 24;
    }

    static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = 0;
        for (int s = 0; s < 32; s += 8) r |= Math.round(Mth.lerp(t, a >>> s & 255, b >>> s & 255)) << s;
        return r;
    }

    /** Arc d'anneau, depuis le haut dans le sens horaire ; {@code part} = fraction du tour 0..1, bouts arrondis. */
    static void ring(GuiGraphics g, float cx, float cy, float r, float th, float part, int color) {
        part = Mth.clamp(part, 0, 1);
        if (part <= 0.004f) return;
        begin(g);
        float f = px(), in = r - th / 2, out = r + th / 2;
        int n = Math.max(2, Math.round(56 * part)), clear = color & 0xFFFFFF;
        float px = 0, py = 0;
        for (int i = 0; i <= n; i++) {
            double a = part * Math.PI * 2 * i / n;
            float x = (float) Math.sin(a), y = (float) -Math.cos(a);
            if (i > 0) {
                strip(cx, cy, px, py, x, y, in - f / 2, in + f / 2, clear, color);
                strip(cx, cy, px, py, x, y, in + f / 2, out - f / 2, color, color);
                strip(cx, cy, px, py, x, y, out - f / 2, out + f / 2, color, clear);
            }
            px = x;
            py = y;
        }
        if (part < 0.996f) { // bouts arrondis : demi-disques, pour ne pas recouvrir l'arc
            cap(cx, cy - r, th / 2, Math.PI, color);
            cap(cx + px * r, cy + py * r, th / 2, part * Math.PI * 2, color);
        }
        end();
    }

    private static void strip(float cx, float cy, float ax, float ay, float bx, float by, float r0, float r1, int c0, int c1) {
        quad(cx + ax * r0, cy + ay * r0, cx + bx * r0, cy + by * r0, cx + bx * r1, cy + by * r1, cx + ax * r1, cy + ay * r1, c0, c1);
    }

    private static void cap(float x, float y, float r, double dir, int color) {
        float f = px(), ri = Math.max(0, r - f / 2);
        float qx = 0, qy = 0;
        for (int i = 0; i <= 8; i++) {
            double a = dir - Math.PI / 2 + Math.PI * i / 8 + Math.PI / 2;
            float ux = (float) Math.sin(a), uy = (float) -Math.cos(a);
            if (i > 0) {
                v(x, y, color);
                v(x + qx * ri, y + qy * ri, color);
                v(x + ux * ri, y + uy * ri, color);
                strip(x, y, qx, qy, ux, uy, ri, r + f / 2, color, color & 0xFFFFFF);
            }
            qx = ux;
            qy = uy;
        }
    }

    static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        round(g, cx - r, cy - r, r * 2, r * 2, r, color, color);
    }

    static void round(GuiGraphics g, float x, float y, float w, float h, float r, int color) {
        round(g, x, y, w, h, r, color, color);
    }

    /** Rectangle arrondi à bords lissés, dégradé de haut en bas. */
    static void round(GuiGraphics g, float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        begin(g);
        r = Math.min(r, Math.min(w, h) / 2);
        float f = px() / 2, mx = x + w / 2, my = y + h / 2;
        int seg = Math.max(4, Math.min(16, Math.round(r / px() / 2))), total = (seg + 1) * 4;
        int mid = mix(top, bottom, 0.5f);
        float[] ix = new float[total], iy = new float[total], ox = new float[total], oy = new float[total];
        for (int q = 0, k = 0; q < 4; q++) {
            float ccx = q == 0 || q == 3 ? x + w - r : x + r, ccy = q < 2 ? y + h - r : y + r;
            for (int i = 0; i <= seg; i++, k++) {
                double a = Math.PI / 2 * (q + i / (double) seg);
                float ux = (float) Math.cos(a), uy = (float) Math.sin(a);
                ix[k] = ccx + ux * (r - f);
                iy[k] = ccy + uy * (r - f);
                ox[k] = ccx + ux * (r + f);
                oy[k] = ccy + uy * (r + f);
            }
        }
        for (int k = 0; k < total; k++) {
            int j = (k + 1) % total;
            int ck = mix(top, bottom, (iy[k] - y) / h), cj = mix(top, bottom, (iy[j] - y) / h);
            v(mx, my, mid);
            v(ix[k], iy[k], ck);
            v(ix[j], iy[j], cj);
            v(ix[k], iy[k], ck);
            v(ix[j], iy[j], cj);
            v(ox[j], oy[j], cj & 0xFFFFFF);
            v(ix[k], iy[k], ck);
            v(ox[j], oy[j], cj & 0xFFFFFF);
            v(ox[k], oy[k], ck & 0xFFFFFF);
        }
        end();
    }

    /** Halo : couleur au centre, transparent au bord. */
    static void glow(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        begin(g);
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40, b = Math.PI * 2 * (i + 1) / 40;
            v(cx, cy, color);
            v(cx + (float) Math.cos(a) * rx, cy + (float) Math.sin(a) * ry, color & 0xFFFFFF);
            v(cx + (float) Math.cos(b) * rx, cy + (float) Math.sin(b) * ry, color & 0xFFFFFF);
        }
        end();
    }

    /** Pointe de flèche vers la droite, base centrée en (x, y). */
    static void arrow(GuiGraphics g, float x, float y, float size, int color) {
        begin(g);
        v(x, y - size, color);
        v(x, y + size, color);
        v(x + size * 1.3f, y, color);
        end();
    }

    /** Icône blanche teintée, centrée. */
    static void icon(GuiGraphics g, int id, float cx, float cy, float size, int color) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
        g.pose().pushPose();
        g.pose().translate(cx - size / 2, cy - size / 2, 0);
        g.pose().scale(size / 32, size / 32, 1);
        g.blit(ICONS, 0, 0, id % 8 * 32, id / 8 * 32, 32, 32, 256, 64);
        g.pose().popPose();
        g.setColor(1, 1, 1, 1);
    }

    /** Échelle de texte calée sur une planche de la police : un texel = un pixel écran. */
    private static float crisp(float scale) {
        return Hd.snap(scale / px()) * px();
    }

    /** Position calée sur un pixel écran. */
    private static float snap(float v) {
        return Math.round(v / px()) * px();
    }

    static float width(String s, float scale) {
        return Hd.smooth().width(s) * crisp(scale);
    }

    /** Texte lisse ; {@code align} : 0 gauche, 0.5 centré, 1 droite. {@code y} = haut des majuscules. */
    static void text(GuiGraphics g, String s, float x, float y, float scale, int color, float align) {
        if (color >>> 24 < 8) return; // Minecraft dessine opaque un texte presque transparent
        Font f = Hd.smooth();
        scale = crisp(scale);
        g.pose().pushPose();
        g.pose().translate(snap(x - f.width(s) * scale * align), snap(y), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(f, s, 0, 0, color, false);
        g.pose().popPose();
    }
}
