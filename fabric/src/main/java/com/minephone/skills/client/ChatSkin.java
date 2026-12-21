package com.minephone.skills.client;

import com.minephone.client.Hd;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.minephone.skills.client.HudDraw.*;
import static com.minephone.skills.client.SkillHud.*;

/** Chat au style du HUD : une bulle par message, tête du joueur à gauche. Durées, défilement et réglages de Minecraft. */
public final class ChatSkin {
    private ChatSkin() {}

    /** Place de la tête, à gauche du texte. */
    public static final int INDENT = 13;
    /** Ajouté à la hauteur de ligne. */
    public static final int LEADING = 2;

    /** Têtes déjà cherchées, par première ligne de message ; NONE = message sans joueur. */
    private static final Map<GuiMessage.Line, ResourceLocation> HEADS = new IdentityHashMap<>();
    private static final ResourceLocation NONE = new ResourceLocation("multimedia", "none");
    private static GuiMessage.Line newest;
    private static long newestAt;

    public static int bottom() {
        return Math.max(40, SkillHud.height() + 1);
    }

    public static void render(GuiGraphics g, List<GuiMessage.Line> lines, int scroll, int page, int lh, float scale, int width, boolean open, boolean unread, int tick) {
        Minecraft mc = Minecraft.getInstance();
        double textOp = mc.options.chatOpacity().get() * 0.9 + 0.1, backOp = Math.min(1, mc.options.textBackgroundOpacity().get() * 1.45);
        int base = Mth.floor((g.guiHeight() - bottom()) / scale), size = lines.size();
        long now = System.currentTimeMillis();
        if (lines.get(0) != newest) {
            newest = lines.get(0);
            newestAt = now;
        }
        float slide = 1 - GymAnim.ease((now - newestAt) / 180f);
        float old = HudDraw.zoom;
        HudDraw.zoom = scale;
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        int end = Math.min(size, scroll + page);
        for (int a = scroll, b; a < end; a = b + 1) { // a = ligne du bas du message, b = sa ligne du haut
            b = a;
            while (b + 1 < end && !lines.get(b + 1).endOfEntry()) b++;
            int age = tick - lines.get(a).addedTime();
            if (age >= 200 && !open) continue;
            double fade = open ? 1 : Math.pow(Mth.clamp((1 - age / 200.0) * 10, 0, 1), 2);
            float x = 4 + INDENT, in = 1;
            if (a == 0) {
                in = 1 - slide;
                x -= Math.round(slide * 14);
            }
            int ta = (int) (255 * fade * textOp * in);
            if (ta <= 8) continue;
            float w = 0;
            for (int i = a; i <= b; i++) w = Math.max(w, Hd.smooth().width(plain(lines.get(i).content())));
            float top = base - (b - scroll + 1) * lh;
            round(g, x - INDENT - 2, top + 0.5f, w + INDENT + 7, (b - a + 1) * lh - 1, 4, alpha(0xFF0B0E14, (float) (fade * backOp * in)));
            if (b + 1 >= size || lines.get(b + 1).endOfEntry()) sender(g, lines.get(b), x, top, lh, ta);
            for (int i = a; i <= b; i++)
                g.drawString(Hd.smooth(), plain(lines.get(i).content()), (int) x, base - (i - scroll + 1) * lh + (lh - 8) / 2, 0xF4F6FA | ta << 24, false);
        }
        if (open && size > page) {
            float h = page * lh, th = Math.max(8, h * page / size), y = base - (h - th) * scroll / (size - page) - th;
            round(g, 0.5f, base - h, 1, h, 0.5f, 0x28FFFFFF);
            round(g, 0.2f, y, 1.6f, th, 0.8f, unread ? ALERT : 0xB0FFFFFF);
        }
        long queue = mc.getChatListener().queueSize();
        if (queue > 0) {
            String q = Component.translatable("chat.queue", queue).getString();
            round(g, 2, base + 0.5f, HudDraw.width(q, 1) + 10, 10, 4, alpha(0xFF0B0E14, (float) backOp));
            text(g, q, 7, base + 1.5f, 1, SOFT, 0);
        }
        g.pose().popPose();
        HudDraw.zoom = old;
    }

    /** Sans gras : la police lisse l'imite par un double trait. */
    private static FormattedCharSequence plain(FormattedCharSequence s) {
        return sink -> s.accept((i, st, cp) -> sink.accept(i, st.isBold() ? st.withBold(false) : st, cp));
    }

    private static void sender(GuiGraphics g, GuiMessage.Line first, float x, float top, int lh, int a) {
        if (HEADS.size() > 400) HEADS.clear();
        ResourceLocation head = HEADS.computeIfAbsent(first, ChatSkin::find);
        float hx = x - INDENT + 1, hy = top + (lh - 8) / 2f;
        if (head == NONE) {
            var tag = first.tag();
            disc(g, hx + 4, hy + 4, 1.3f, (tag != null && tag.icon() != null ? tag.indicatorColor() : 0xAEB6C4) | a << 24);
            return;
        }
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1, 1, 1, a / 255f);
        PlayerFaceRenderer.draw(g, head, Math.round(hx), Math.round(hy), 8);
        g.setColor(1, 1, 1, 1);
    }

    /** Auteur : un joueur connecté dont le nom est suivi de près par « : », « > » ou « » ». */
    private static ResourceLocation find(GuiMessage.Line line) {
        var net = Minecraft.getInstance().getConnection();
        if (net == null) return NONE;
        StringBuilder sb = new StringBuilder();
        line.content().accept((i, st, cp) -> {
            sb.appendCodePoint(cp);
            return true;
        });
        PlayerInfo best = null;
        int at = Integer.MAX_VALUE;
        for (PlayerInfo p : net.getOnlinePlayers()) {
            var m = Pattern.compile("(?<!\\w)" + Pattern.quote(p.getProfile().getName()) + "(?!\\w)[^:>»]{0,16}[:>»]").matcher(sb);
            if (m.find() && m.start() < at) {
                at = m.start();
                best = p;
            }
        }
        return best == null ? NONE : best.getSkinLocation();
    }
}
