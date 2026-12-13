package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.block.StageLightBlock;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Ordinateur de gestion du lieu : un bureau avec une appli par famille d'appareils
 * (lumières, son, écrans, effets, caméras) et le plan général.
 */
public class ComputerScreen extends Screen {
    public static final int RANGE = 48;

    private static final Set<ClubDeviceBlock.Kind> LIGHTS = EnumSet.of(ClubDeviceBlock.Kind.MOVING_HEAD,
            ClubDeviceBlock.Kind.LASER, ClubDeviceBlock.Kind.STROBE, ClubDeviceBlock.Kind.DISCO_BALL,
            ClubDeviceBlock.Kind.LED_FLOOR, ClubDeviceBlock.Kind.NEON_SIGN, ClubDeviceBlock.Kind.NEON_LOGO, ClubDeviceBlock.Kind.NEON_TUBE,
            ClubDeviceBlock.Kind.BAR_COUNTER, ClubDeviceBlock.Kind.BAR_SHELF, ClubDeviceBlock.Kind.UV_CANNON,
            ClubDeviceBlock.Kind.DERBY_LIGHT, ClubDeviceBlock.Kind.CEILING_LASER);
    private static final Set<ClubDeviceBlock.Kind> EFFECTS = EnumSet.of(ClubDeviceBlock.Kind.SMOKE_MACHINE,
            ClubDeviceBlock.Kind.CONFETTI_CANNON, ClubDeviceBlock.Kind.FLAME_MACHINE, ClubDeviceBlock.Kind.PYRO_FOUNTAIN,
            ClubDeviceBlock.Kind.CO2_JET);
    private static final Set<ClubDeviceBlock.Kind> CAMERAS = EnumSet.of(ClubDeviceBlock.Kind.CAMERA, ClubDeviceBlock.Kind.MONITOR);

    private record App(String name, String glyph, int color, String description, Predicate<BlockEntity> filter) {}

    private static Predicate<BlockEntity> kinds(Set<ClubDeviceBlock.Kind> set) {
        return be -> be.getBlockState().getBlock() instanceof ClubDeviceBlock b && set.contains(b.kind);
    }

    private static final App[] APPS = {
            new App("LUMIÈRES", "☀", 0xFFFFB300, "Lyres, lasers, strobos, boules, néons, LED",
                    kinds(LIGHTS).or(be -> be.getBlockState().getBlock() instanceof StageLightBlock)),
            new App("SON", "♪", 0xFF29B6F6, "Toutes les enceintes et leurs zones",
                    be -> be.getBlockState().getBlock() instanceof ClubDeviceBlock b
                            && (b.kind.isSpeaker() || b.kind == ClubDeviceBlock.Kind.DJ_BOOTH)),
            new App("ÉCRANS", "▣", 0xFF66BB6A, "SmartScreens et Screens", be -> be instanceof ScreenBlockEntity || be instanceof com.cinematv.block.VideoScreenBlockEntity),
            new App("EFFETS", "✦", 0xFFAB47BC, "Fumée, confettis, flammes, pyro, CO2", kinds(EFFECTS)),
            new App("CAMÉRAS", "◉", 0xFFE53935, "Caméras de surveillance et moniteurs", kinds(CAMERAS)),
            new App("BILLETTERIE", "▤", 0xFFFFA000, "Distributeurs : entreprise, formules, prix et validité",
                    be -> be instanceof com.cinematv.block.TicketMachineBlockEntity),
            new App("BAR", "♣", 0xFFEC407A, "Caisses « boîte de nuit » : prix des verres et bouteilles",
                    com.cinematv.compat.EcoBar::isClub),
            new App("PLAN", "⌖", 0xFF78909C, "Vue d'ensemble de tout le lieu", be -> true),
    };

    private final BlockPos pos;
    private int[] counts = new int[APPS.length];
    private int ticks;

    public ComputerScreen(BlockPos pos) {
        super(Component.literal("Ordinateur de gestion"));
        this.pos = pos;
    }

    private void count() {
        counts = new int[APPS.length];
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4, r = RANGE / 16 + 1;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!minecraft.level.hasChunk(cx + dx, cz + dz)) continue;
                for (BlockEntity be : minecraft.level.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    BlockPos p = be.getBlockPos();
                    if (p.equals(pos) || Math.abs(p.getX() - pos.getX()) > RANGE || Math.abs(p.getZ() - pos.getZ()) > RANGE
                            || Math.abs(p.getY() - pos.getY()) > 12) continue;
                    if (!(be instanceof ScreenBlockEntity) && !(be instanceof com.cinematv.block.ShopBlockEntity) && !com.cinematv.compat.EcoBar.isCaisse(be) && !be.getBlockState().hasProperty(StageLightBlock.POWERED)) continue;
                    for (int i = 0; i < APPS.length; i++) if (APPS[i].filter.test(be)) counts[i]++;
                }
            }
        }
    }

    @Override
    protected void init() {
        count();
        int tile = 74, gap = 18, cols = 4;
        int gridW = cols * tile + (cols - 1) * gap, gridH = 2 * (tile + 14) + gap;
        int x0 = width / 2 - gridW / 2, y0 = Math.max(40, (height - 28) / 2 - gridH / 2);
        for (int i = 0; i < APPS.length; i++) {
            App a = APPS[i];
            int idx = i;
            addRenderableWidget(new AppIcon(x0 + (i % cols) * (tile + gap), y0 + (i / cols) * (tile + 14 + gap), tile, a,
                    () -> minecraft.setScreen(a.name.equals("BILLETTERIE") || a.name.equals("BAR")
                            ? new ShopPickerScreen(this, pos, RANGE, a.name, a.filter)
                            : new ConsoleScreen(this, pos, RANGE, a.name, a.filter)), idx));
        }
    }

    @Override
    public void tick() {
        if (++ticks % 40 == 0) count();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        // Fond d'écran
        g.fillGradient(0, 0, width, height, 0xFF0D1B2A, 0xFF1B263B);
        for (int i = 0; i < 14; i++) {   // halos décoratifs doux
            int r = 160 - i * 10;
            Look.round(g, width - 120 - r / 2, 90 - r / 2, width - 120 + r / 2, 90 + r / 2, r / 2, Look.alpha(0x4FA3FF, 6 + i));
            Look.round(g, 80 - r / 3, height - 60 - r / 3, 80 + r / 3, height - 60 + r / 3, r / 3, Look.alpha(0xB06CFF, 4 + i / 2));
        }
        g.drawString(font, "CinemaTV Manager", 14, 12, 0xFFFFFFFF);
        g.drawString(font, "Gestion du lieu · " + RANGE + " blocs autour de l'ordinateur", 14, 24, 0xFF8899AA);
        super.render(g, mouseX, mouseY, pt);

        // Barre des tâches
        int ty = height - 22;
        Look.roundV(g, 4, ty - 2, width - 4, height - 2, 7, 0xD0202838, 0xE00A0E16);
        g.fill(10, ty - 2, width - 10, ty - 1, 0x40FFFFFF);
        Look.roundV(g, 6, ty + 3, 22, ty + 17, 4, 0xFF7CC0FF, 0xFF2F7FE0);
        g.drawString(font, "C", 11, ty + 7, 0xFF0A0E16, false);
        int total = 0;
        for (int i = 0; i < APPS.length - 1; i++) total += counts[i];
        g.drawString(font, total + " appareils connectés", 30, ty + 7, 0xFFBBBBBB);
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        g.drawString(font, time, width - font.width(time) - 10, ty + 7, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Icône d'appli du bureau. */
    private class AppIcon extends AbstractButton {
        private final App app;
        private final Runnable action;
        private final int index;

        AppIcon(int x, int y, int size, App app, Runnable action, int index) {
            super(x, y, size, size + 14, Component.literal(app.name));
            this.app = app;
            this.action = action;
            this.index = index;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(app.description)));
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            int x = getX(), y = getY(), s = getWidth();
            boolean hover = isHoveredOrFocused();
            if (hover) Look.round(g, x - 4, y - 4, x + s + 4, y + s + 18, 8, 0x304FA3FF);
            int ac = 0xFF000000 | (app.color & 0xFFFFFF);
            Look.shadow(g, x + 6, y + 2, x + s - 6, y + s - 10, 9, 4);
            Look.roundV(g, x + 6, y + 2, x + s - 6, y + s - 10, 9, Look.mix(ac, 0xFFFFFFFF, 0.28f), Look.mix(ac, 0xFF000000, 0.25f));
            g.fill(x + 12, y + 3, x + s - 12, y + 4, 0x50FFFFFF);
            g.pose().pushPose();
            g.pose().translate(x + s / 2f, y + (s - 8) / 2f - 4, 0);
            g.pose().scale(2.5f, 2.5f, 1);
            g.drawCenteredString(font, app.glyph, 0, -4, 0xFFFFFFFF);
            g.pose().popPose();
            int n = counts[index];
            String badge = String.valueOf(n);
            Look.round(g, x + s - 10 - font.width(badge), y, x + s - 2, y + 11, 5, n > 0 ? 0xFFFF3B30 : 0xFF555555);
            g.drawString(font, badge, x + s - 6 - font.width(badge), y + 2, 0xFFFFFFFF, false);
            g.drawCenteredString(font, app.name, x + s / 2, y + s - 4, 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
