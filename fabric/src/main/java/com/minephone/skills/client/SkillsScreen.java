package com.minephone.skills.client;

import com.minephone.skills.Skill;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static com.minephone.skills.client.HudDraw.*;
import static com.minephone.skills.client.SkillHud.*;

/** Touche K : le personnage et ses compétences, comment les monter et ce qu'elles apportent. */
public class SkillsScreen extends Screen {
    private static final float W = 452, H = 268, CARD = 116, ROW = 42, PITCH = 46;
    private final long opened = System.currentTimeMillis();
    private final float[] hover = new float[Skill.values().length];

    public SkillsScreen() {
        super(Component.literal("Compétences"));
    }

    private static String bonus(Skill s, int l) {
        return switch (s) {
            case FORCE -> String.format("+%.1f dégâts au corps à corps", l * 0.03);
            case ENDURANCE -> "+" + (l / 10) + " cœur" + (l >= 20 ? "s" : "") + " max, soif ralentie de " + (int) (40 * l / 100f) + " %";
            case INTELLIGENCE -> ClientSkills.books + (ClientSkills.books > 1 ? " livres étudiés" : " livre étudié");
            case SOCIABILITE -> "Reconnu(e) en ville (bonus à venir)";
            case AGILITE -> String.format("+%.1f %% de vitesse", l * 0.08);
        };
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        float k = Math.min(1.6f, Math.min((width - 12) / W, (height - 12) / H));
        SkillHud.scaled(g, k, () -> draw(g, width / k, height / k, mx / k, my / k));
        super.render(g, mx, my, pt);
    }

    private void draw(GuiGraphics g, float sw, float sh, float mx, float my) {
        float t = (System.currentTimeMillis() - opened) / 1000f, x = (sw - W) / 2, y = (sh - H) / 2 + (1 - GymAnim.ease(t / 0.25f)) * 8;
        InventorySkin.panel(g, x, y, W, H, 10);
        InventorySkin.character(g, x + 8, y + 8, CARD, H - 16, mx, my);

        float rx = x + CARD + 18, rw = W - CARD - 26;
        text(g, "Compétences", rx, y + 11, 1.3f, WHITE, 0);
        int sum = 0;
        for (Skill s : Skill.values()) sum += Skill.level(ClientSkills.xp.getDouble(s.key()));
        String total = "Total " + sum;
        float tw = width(total, 0.8f) + 14;
        round(g, rx + rw - tw, y + 11, tw, 13, 6.5f, 0x24FFFFFF);
        text(g, total, rx + rw - tw / 2, y + 14, 0.8f, GOLD, 0.5f);

        for (Skill s : Skill.values()) {
            int i = s.ordinal();
            float ry = y + 32 + i * PITCH;
            boolean on = mx >= rx && mx < rx + rw && my >= ry && my < ry + ROW;
            hover[i] += ((on ? 1 : 0) - hover[i]) * 0.2f;
            row(g, s, rx, ry, rw, GymAnim.ease((t - 0.08f - i * 0.05f) / 0.5f), hover[i]);
        }
    }

    private void row(GuiGraphics g, Skill s, float x, float y, float w, float in, float hot) {
        double xp = ClientSkills.xp.getDouble(s.key());
        int l = Skill.level(xp);
        float v = Skill.progress(xp) * in;
        round(g, x, y, w, ROW, 7, mix(0x14FFFFFF, alpha(s.color, 0.28f), hot), mix(0x0CFFFFFF, alpha(s.color, 0.12f), hot));

        float cx = x + 22, cy = y + ROW / 2;
        glow(g, cx, cy, 21, 21, alpha(s.color, 0.28f + 0.2f * hot));
        disc(g, cx, cy, 15.5f, 0xFF12161E);
        ring(g, cx, cy, 14, 2.4f, 1, TRACK);
        ring(g, cx, cy, 14, 2.4f, v, s.color);
        icon(g, SKILL_ICONS[s.ordinal()], cx, cy, 14 + hot, mix(s.color, WHITE, 0.6f));

        float tx = x + 45, right = x + w - 48;
        text(g, s.label, tx, y + 5, 1, WHITE, 0);
        String next = l >= Skill.MAX ? "Maximum" : Math.round(xp - Skill.xpFor(l)) + " / " + Math.round(Skill.xpFor(l + 1) - Skill.xpFor(l)) + " XP";
        text(g, next, right, y + 6.5f, 0.75f, SOFT, 1);
        round(g, tx, y + 17, right - tx, 3.4f, 1.7f, TRACK);
        fill(g, tx, y + 17, right - tx, 3.4f, v, mix(s.color, 0xFFFFFFFF, 0.3f), s.color);
        text(g, s.how, tx, y + 23.5f, 0.75f, SOFT, 0);
        text(g, bonus(s, l), tx, y + 32, 0.75f, mix(s.color, WHITE, 0.45f), 0);

        round(g, x + w - 41, y + 9, 0.8f, ROW - 18, 0.4f, 0x30FFFFFF);
        text(g, String.valueOf(l), x + w - 20.5f, y + 9, 1.7f, 0xFFFFFFFF, 0.5f);
        text(g, "niveau", x + w - 20.5f, y + 27.5f, 0.7f, SOFT, 0.5f);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
