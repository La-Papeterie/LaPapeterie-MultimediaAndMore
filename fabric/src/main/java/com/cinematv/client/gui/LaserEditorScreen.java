package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.LaserProgram;
import com.cinematv.network.LaserProgramPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Programmation d'un laser : plusieurs dessins enchaînés (onglets 1..8). Pour chaque dessin : clic = ajouter
 * un point, glisser = déplacer (Maj = grille), clic droit = supprimer, ou partir d'une forme prête.
 * En mode "tracé", le laser dessine la forme progressivement, puis passe au dessin suivant.
 */
public class LaserEditorScreen extends Screen {
    private final Screen parent;
    private final List<BlockPos> lasers;
    private final LaserProgram prog;
    private int current;
    private int cx, cy, cs; // zone de dessin
    private int dragging = -1;
    private boolean dirty;
    private int ticks;

    public LaserEditorScreen(Screen parent, List<BlockPos> lasers) {
        super(Component.literal("Programme laser"));
        this.parent = parent;
        this.lasers = List.copyOf(lasers);
        LaserProgram p = new LaserProgram();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(lasers.get(0)) instanceof ClubDeviceBlockEntity be) p = be.laserProgram.copy();
        prog = p;
        if (prog.shapes.isEmpty()) prog.shapes.add(new LaserProgram.Shape(new float[0], true));
    }

    private LaserProgram.Shape shape() {
        current = Mth.clamp(current, 0, prog.shapes.size() - 1);
        return prog.shapes.get(current);
    }

    private void changed() {
        dirty = true;
    }

    private void send() {
        dirty = false;
        for (BlockPos p : lasers) {
            ModNetwork.CHANNEL.sendToServer(new LaserProgramPacket(p, prog.save()));
            if (minecraft.level.getBlockEntity(p) instanceof ClubDeviceBlockEntity be) be.laserProgram.load(prog.save()); // aperçu
        }
    }

    @Override
    protected void init() {
        cs = Math.min(height - 92, width / 2 - 30);
        cx = 20;
        cy = 58;
        // onglets des dessins
        int tx = cx;
        for (int i = 0; i < prog.shapes.size(); i++) {
            int k = i;
            Button b = addRenderableWidget(Button.builder(Component.literal(String.valueOf(i + 1)), bt -> { current = k; rebuildWidgets(); })
                    .bounds(tx, 36, 18, 18).build());
            b.active = i != current;
            tx += 20;
        }
        if (prog.shapes.size() < LaserProgram.MAX_SHAPES) {
            addRenderableWidget(Button.builder(Component.literal("+"), bt -> {
                prog.shapes.add(new LaserProgram.Shape(new float[0], true));
                current = prog.shapes.size() - 1;
                changed();
                rebuildWidgets();
            }).bounds(tx, 36, 18, 18).build());
            tx += 20;
        }
        if (prog.shapes.size() > 1) {
            addRenderableWidget(Button.builder(Component.literal("✖ Ce dessin"), bt -> {
                prog.shapes.remove(current);
                current = Math.max(0, current - 1);
                changed();
                rebuildWidgets();
            }).bounds(tx + 4, 36, 70, 18).build());
        }

        int px = cx + cs + 20, pw = Math.min(230, width - px - 12), y = 36;
        addRenderableWidget(Button.builder(Component.literal(prog.enabled ? "● Programme ACTIF" : "○ Motifs automatiques (programme inactif)"),
                b -> { prog.enabled = !prog.enabled; changed(); rebuildWidgets(); }).bounds(px, y, pw, 20).build());
        y += 24;
        int bw = (pw - 6) / 4;
        for (int i = 0; i < LaserProgram.PRESETS.length; i++) {
            int k = i;
            addRenderableWidget(Button.builder(Component.literal(LaserProgram.PRESETS[i]), b -> {
                shape().pts = LaserProgram.preset(k);
                shape().closed = LaserProgram.presetClosed(k);
                prog.enabled = true;
                changed();
                rebuildWidgets();
            }).bounds(px + (i % 4) * (bw + 2), y + (i / 4) * 18, bw, 16).build());
        }
        y += ((LaserProgram.PRESETS.length + 3) / 4) * 18 + 4;
        int hw = (pw - 4) / 2;
        addRenderableWidget(Button.builder(Component.literal(prog.trace ? "Tracé progressif : OUI" : "Tracé progressif : NON"),
                b -> { prog.trace = !prog.trace; changed(); rebuildWidgets(); }).bounds(px, y, hw, 20).build());
        addRenderableWidget(slider(px + hw + 4, y, hw, "Durée/dessin", 1, 30, " s", () -> prog.hold, v -> prog.hold = v));
        y += 22;
        addRenderableWidget(slider(px, y, hw, "Rotation", -100, 100, "", () -> prog.rotate, v -> prog.rotate = v));
        addRenderableWidget(slider(px + hw + 4, y, hw, "Taille", 5, 100, "", () -> prog.size, v -> prog.size = v));
        y += 22;
        addRenderableWidget(slider(px, y, hw, "Zoom pulsé", 0, 100, "", () -> prog.zoom, v -> prog.zoom = v));
        addRenderableWidget(slider(px + hw + 4, y, hw, "Inclinaison", -60, 60, "°", () -> prog.tilt, v -> prog.tilt = v));
        y += 22;
        addRenderableWidget(slider(px, y, hw, "Balayage H", 0, 100, "", () -> prog.scanX, v -> prog.scanX = v));
        addRenderableWidget(slider(px + hw + 4, y, hw, "Balayage V", 0, 100, "", () -> prog.scanY, v -> prog.scanY = v));
        y += 22;
        addRenderableWidget(slider(px, y, pw, "Vitesse des balayages", 0, 100, "", () -> prog.scanSpeed, v -> prog.scanSpeed = v));
        y += 24;
        addRenderableWidget(Button.builder(Component.literal(shape().closed ? "Forme fermée" : "Forme ouverte"),
                b -> { shape().closed = !shape().closed; changed(); rebuildWidgets(); }).bounds(px, y, hw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(prog.followMusic ? "Suit la musique" : "Toujours allumé"),
                b -> { prog.followMusic = !prog.followMusic; changed(); rebuildWidgets(); }).bounds(px + hw + 4, y, hw, 20).build());
        y += 22;
        addRenderableWidget(Button.builder(Component.literal(prog.down ? "Projection : au sol" : "Projection : devant (murs)"),
                b -> { prog.down = !prog.down; changed(); rebuildWidgets(); }).bounds(px, y, hw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Effacer ce dessin"), b -> { shape().pts = new float[0]; changed(); })
                .bounds(px + hw + 4, y, hw, 20).build());
        y += 24;
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose()).bounds(px, y, pw, 20).build());
    }

    private AbstractSliderButton slider(int x, int y, int w, String label, int min, int max, String unit,
                                        IntSupplier get, IntConsumer set) {
        int range = max - min;
        return new AbstractSliderButton(x, y, w, 20, Component.empty(), (get.getAsInt() - min) / (double) range) {
            { updateMessage(); }

            @Override
            protected void updateMessage() {
                setMessage(Component.literal(label + " : " + (min + (int) Math.round(value * range)) + unit));
            }

            @Override
            protected void applyValue() {
                set.accept(min + (int) Math.round(value * range));
                changed();
            }
        };
    }

    // ------------------------------------------------------------------ dessin

    private boolean inCanvas(double mx, double my) {
        return mx >= cx && my >= cy && mx < cx + cs && my < cy + cs;
    }

    private float toX(double mx) {
        return Mth.clamp((float) ((mx - cx) / cs * 2 - 1), -1, 1);
    }

    private float toY(double my) {
        return Mth.clamp((float) ((my - cy) / cs * 2 - 1), -1, 1);
    }

    private int nearest(double mx, double my) {
        float[] p = shape().pts;
        int best = -1;
        double bd = 36;
        for (int i = 0; i < p.length / 2; i++) {
            double sx = cx + (p[i * 2] + 1) / 2 * cs, sy = cy + (p[i * 2 + 1] + 1) / 2 * cs;
            double d = (sx - mx) * (sx - mx) + (sy - my) * (sy - my);
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private void removePoint(int i) {
        float[] p = shape().pts, q = new float[p.length - 2];
        System.arraycopy(p, 0, q, 0, i * 2);
        System.arraycopy(p, i * 2 + 2, q, i * 2, p.length - i * 2 - 2);
        shape().pts = q;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (inCanvas(mx, my)) {
            int n = nearest(mx, my);
            if (button == 1) {
                if (n >= 0) {
                    removePoint(n);
                    changed();
                }
            } else if (n >= 0) {
                dragging = n;
            } else if (shape().count() < LaserProgram.MAX_POINTS) {
                float[] p = shape().pts, q = java.util.Arrays.copyOf(p, p.length + 2);
                q[p.length] = toX(mx);
                q[p.length + 1] = toY(my);
                shape().pts = q;
                dragging = q.length / 2 - 1;
                if (!prog.enabled) {
                    prog.enabled = true;
                    rebuildWidgets();
                }
                changed();
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        float[] p = shape().pts;
        if (dragging >= 0 && dragging < p.length / 2) {
            float x = toX(mx), y = toY(my);
            if (hasShiftDown()) {
                x = Math.round(x * 8) / 8f;
                y = Math.round(y * 8) / 8f;
            }
            p[dragging * 2] = x;
            p[dragging * 2 + 1] = y;
            changed();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = -1;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void tick() {
        if (++ticks % 5 == 0 && dirty) send();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        g.fillGradient(0, 0, width, 34, 0xF0141A28, 0xF00C111B);
        g.fill(0, 34, width, 35, Look.alpha(Look.GREEN, 0x90));
        g.drawString(font, "PROGRAMME LASER" + (lasers.size() > 1 ? " · " + lasers.size() + " lasers" : "")
                + " · " + prog.shapes.size() + " dessin(s) enchaînés", 20, 10, Look.GREEN);
        g.drawString(font, "Clic : point · Glisser : déplacer (Maj = grille) · Clic droit : supprimer", 20, 22, Look.MUTED);
        Look.shadow(g, cx - 1, cy - 1, cx + cs + 1, cy + cs + 1, 2, 3);
        g.fill(cx - 1, cy - 1, cx + cs + 1, cy + cs + 1, 0xFF2A3346);
        g.fill(cx, cy, cx + cs, cy + cs, 0xFF020304);
        for (int i = 1; i < 8; i++) {
            int gx = cx + cs * i / 8, gy = cy + cs * i / 8;
            g.fill(gx, cy, gx + 1, cy + cs, i == 4 ? 0x30FFFFFF : 0x12FFFFFF);
            g.fill(cx, gy, cx + cs, gy + 1, i == 4 ? 0x30FFFFFF : 0x12FFFFFF);
        }
        // dessin en cours d'édition
        LaserProgram.Shape sh = shape();
        float[] p = sh.pts;
        int n = p.length / 2;
        for (int i = 0; i < n; i++) {
            if (i + 1 < n || (sh.closed && n > 2)) {
                int j = (i + 1) % n;
                line(g, cx + (p[i * 2] + 1) / 2 * cs, cy + (p[i * 2 + 1] + 1) / 2 * cs,
                        cx + (p[j * 2] + 1) / 2 * cs, cy + (p[j * 2 + 1] + 1) / 2 * cs, 0xFF33FF55);
            }
        }
        for (int i = 0; i < n; i++) {
            int sx = cx + (int) ((p[i * 2] + 1) / 2 * cs), sy = cy + (int) ((p[i * 2 + 1] + 1) / 2 * cs);
            g.fill(sx - 2, sy - 2, sx + 3, sy + 3, i == 0 ? 0xFFFFD54F : 0xFFFFFFFF);
        }
        // aperçu animé du programme complet (petite fenêtre en bas à droite du dessin)
        int ps = Math.min(90, cs / 3), ppx = cx + cs - ps - 4, ppy = cy + cs - ps - 4;
        g.fill(ppx - 1, ppy - 1, ppx + ps + 1, ppy + ps + 1, 0xFF2A3346);
        g.fill(ppx, ppy, ppx + ps, ppy + ps, 0xFF000000);
        double t = System.currentTimeMillis() / 1000.0;
        float[] ang = prog.sample(t, 1, 96);
        double spreadMax = Math.toRadians(5 + 100 * 0.4) * 1.5 + Math.toRadians(30);
        int lx = -1, ly = -1;
        for (int k = 0; k < ang.length / 2; k++) {
            int ax = ppx + ps / 2 + (int) (ang[k * 2] / spreadMax * ps / 2), ay = ppy + ps / 2 - (int) (ang[k * 2 + 1] / spreadMax * ps / 2);
            if (lx >= 0) line(g, lx, ly, ax, ay, 0xFF33FF55);
            lx = ax;
            ly = ay;
        }
        g.drawString(font, "Aperçu", ppx + 2, ppy + 2, 0xFF6B7891);
        g.drawString(font, "Dessin " + (current + 1) + " : " + n + " / " + LaserProgram.MAX_POINTS + " points", cx, cy + cs + 4, 0xFF6B7891);
        super.render(g, mx, my, pt);
    }

    private static void line(GuiGraphics g, double x0, double y0, double x1, double y1, int col) {
        int n = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) + 1;
        for (int i = 0; i <= n; i++) {
            int x = (int) (x0 + (x1 - x0) * i / n), y = (int) (y0 + (y1 - y0) * i / n);
            g.fill(x, y, x + 1, y + 1, col);
        }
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
}
