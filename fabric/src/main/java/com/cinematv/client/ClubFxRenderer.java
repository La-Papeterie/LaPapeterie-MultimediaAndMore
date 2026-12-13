package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.LaserProgram;
import com.cinematv.block.StageLightBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

/** Rendu des nouveaux effets : flammes, UV, derby, laser plafond, programmes laser, enseignes néon. */
public final class ClubFxRenderer {
    private static final int FULL_BRIGHT = 0xF000F0;

    // ---------------------------------------------------------------- Machine à flammes

    public static void flame(ClubDeviceBlockEntity be, long now, PoseStack pose, MultiBufferSource buffers) {
        if (!DjFx.active(be.getBlockPos())) return;
        float p = DjFx.progress(be.getBlockPos());
        float env = p < 0.1f ? p / 0.1f : p > 0.8f ? (1 - p) / 0.2f : 1f;
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        float base = 9 / 16f;
        for (int i = 0; i < 10; i++) {
            float t = i / 10f;
            float flick = (float) (0.75 + 0.25 * Math.sin(now / 37.0 + i * 1.7));
            float y = base + t * 3.2f * env, s = (0.18f + 0.35f * t * (1 - t) * 2.2f) * flick;
            int rgb = t < 0.25f ? 0xFFF2B0 : t < 0.6f ? 0xFF9A2E : 0xE04010;
            Fx.glow(vc, m, 0.5f, y, 0.5f, s, rgb, (0.55f - 0.4f * t) * env);
        }
    }

    // ---------------------------------------------------------------- Canon UV (lumière noire)

    public static void uvCannon(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, boolean hanging,
                                Direction facing, long now, PoseStack pose, MultiBufferSource buffers) {
        int dj = DjFx.uvLevel(be.getBlockPos());
        float i;
        if (dj >= 0) i = dj / 100f;
        else if (mode == StageLightBlock.Mode.STATIC) i = 0.85f;
        else i = 0.35f + 0.65f * AudioLink.smooth(be, AudioLink.target(e, mode, now), now, 0.2);
        if (i < 0.01f) return;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        float oy = hanging ? 1 - 5.5f / 16 : 5.5f / 16;
        float dy = hanging ? -0.45f : 0.12f;
        // grand cône violet très diffus (la lumière noire fait surtout briller les surfaces)
        Fx.cone(vc, pose, 0, oy, 0.27f, 0, dy, 1, 14, 0.3f, 6f, 0x5A1EFF, 0.16f * i, 16);
        Fx.cone(vc, pose, 0, oy, 0.27f, 0, dy, 1, 6, 0.25f, 2.4f, 0x8040FF, 0.12f * i, 12);
        // façade de LED UV (matrice)
        Matrix4f m = pose.last().pose();
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 2; y++) {
                float cx = -0.3f + x * 0.15f, cy = oy - 0.1f + y * 0.18f;
                Fx.glow(vc, m, cx, cy, 0.26f, 0.05f, 0x9B5CFF, 0.9f * i);
            }
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- Derby (jeu de lumière à faisceaux multiples)

    private static final int[] DERBY_COLORS = {0xFF2020, 0x20FF40, 0x3060FF, 0xFFFFFF, 0xFFD020, 0xFF30D0};

    public static void derby(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, boolean hanging,
                             long now, PoseStack pose, MultiBufferSource buffers) {
        float i = e == null ? 0 : AudioLink.smooth(be, AudioLink.target(e, mode, now), now, mode == StageLightBlock.Mode.BASS ? 0.1 : 0.2);
        if (e == null && mode != StageLightBlock.Mode.STATIC) return;
        if (mode == StageLightBlock.Mode.STATIC) i = 1;
        float a = 0.25f + 0.75f * i;
        int beats = e == null ? (int) (now / 500) : e.beats;
        double t = now / 1000.0;
        double swing = Math.sin(t * 0.7) * Math.toRadians(70) + beats * 0.0; // va-et-vient de la tête
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        float oy = hanging ? 1 - 7 / 16f : 7 / 16f;
        float up = hanging ? -1 : 1;
        int n = 18;
        for (int k = 0; k < n; k++) {
            int group = k % DERBY_COLORS.length;
            if (((beats + group) & 3) == 3) continue; // les couleurs s'allument par groupes
            double yaw = swing + (k - n / 2.0) * Math.toRadians(9);
            double pitch = Math.toRadians(35 + (k % 3) * 14);
            float dx = (float) (Math.sin(yaw) * Math.cos(pitch));
            float dz = (float) (Math.cos(yaw) * Math.cos(pitch));
            float dy = (float) Math.sin(pitch) * up;
            Fx.cone(vc, pose, 0.5f, oy, 0.5f, dx, dy * -1 * -1, dz, 16, 0.03f, 0.35f, DERBY_COLORS[group], 0.42f * a, 6);
        }
        Fx.glow(vc, pose.last().pose(), 0.5f, oy, 0.5f, 0.22f, 0xFFFFFF, 0.5f * a);
    }

    // ---------------------------------------------------------------- Laser plafond (cône)

    public static void ceilingLaser(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                                    boolean hanging, long now, PoseStack pose, MultiBufferSource buffers) {
        LaserProgram prog = be.laserProgram;
        if (prog.enabled && prog.count() > 0) {
            programmed(be, e, mode, colorId, hanging, Direction.NORTH, now, pose, buffers, true);
            return;
        }
        float i = AudioLink.smooth(be, AudioLink.target(e, mode, now), now, mode == StageLightBlock.Mode.BASS ? 0.08 : 0.18);
        if (mode == StageLightBlock.Mode.STATIC) i = 1;
        if ((e == null && mode != StageLightBlock.Mode.STATIC) || i < 0.01f) return;
        int beats = e == null ? (int) (now / 500) : e.beats;
        double t = now / 1000.0;
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        float oy = hanging ? 11 / 16f : 5 / 16f;
        float dir = hanging ? -1 : 1;
        int rays = 24;
        int program = (beats / 8) % 3;
        for (int k = 0; k < rays; k++) {
            double a = Math.PI * 2 * k / rays + t * 0.8;
            float rgb = 0;
            int col = AudioLink.color(colorId, now, (float) k / rays);
            if (program == 0) {
                // cône qui s'ouvre et se referme (tunnel)
                double open = Math.toRadians(8 + 22 * (0.5 + 0.5 * Math.sin(t * 1.3)));
                float dx = (float) (Math.cos(a) * Math.sin(open)), dz = (float) (Math.sin(a) * Math.sin(open));
                float dy = (float) Math.cos(open) * dir;
                Fx.ray(vc, pose, 0.5f, oy, 0.5f, dx, dy, dz, 24, 0.01f, col, 0.8f * i);
            } else if (program == 1) {
                // cône convergent : les rayons partent d'un anneau et se croisent sous l'appareil
                float r0 = 0.35f;
                float ox = 0.5f + (float) Math.cos(a) * r0, oz = 0.5f + (float) Math.sin(a) * r0;
                double meet = 4 + 2 * Math.sin(t * 0.9);
                float dx = (float) (-Math.cos(a) * r0 / meet), dz = (float) (-Math.sin(a) * r0 / meet);
                Fx.ray(vc, pose, ox, oy, oz, dx, dir, dz, 22, 0.01f, col, 0.8f * i);
            } else {
                // éventail tournant (nappe)
                double open = Math.toRadians(30);
                double aa = Math.PI * 2 * (k % 12) / 12 + t * 2.2;
                float dx = (float) (Math.cos(aa) * Math.sin(open)), dz = (float) (Math.sin(aa) * Math.sin(open));
                Fx.ray(vc, pose, 0.5f, oy, 0.5f, dx, (float) Math.cos(open) * dir, dz, 24, 0.01f, col, (k < 12 ? 0.8f : 0f) * i);
            }
        }
        Fx.glow(vc, pose.last().pose(), 0.5f, oy, 0.5f, 0.07f, AudioLink.color(colorId, now, 0), i);
    }

    // ---------------------------------------------------------------- Laser programmé (forme dessinée)

    /** Vrai si le laser a dessiné son programme manuel. */
    public static boolean programmed(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                                     boolean hanging, Direction facing, long now, PoseStack pose, MultiBufferSource buffers,
                                     boolean ceiling) {
        LaserProgram prog = be.laserProgram;
        if (!prog.enabled || prog.count() == 0) return false;
        float i;
        if (!prog.followMusic || mode == StageLightBlock.Mode.STATIC) i = 1;
        else {
            if (e == null) return true;
            i = 0.15f + 0.85f * AudioLink.smooth(be, AudioLink.target(e, mode, now), now, 0.15);
        }
        double t = now / 1000.0;
        float[] ang = prog.sample(t, i, Math.min(72, Math.max(32, prog.count() * 4)));
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        float oy = ceiling ? (hanging ? 11 / 16f : 5 / 16f) : (hanging ? 1 - 3 / 16f : 3 / 16f);
        float oz = ceiling ? 0 : 5 / 16f;
        boolean prevHit = false, firstHit = false;
        float prevFree = 0, firstFree = 0, px0 = 0, py0 = 0, pz0 = 0, fx0 = 0, fy0 = 0, fz0 = 0;
        for (int k = 0; k < ang.length / 2; k++) {
            double yaw = ang[k * 2], pitch = ang[k * 2 + 1];
            float dx, dy, dz;
            if (ceiling) {
                // projeté vers le bas : la forme apparaît au sol
                dx = (float) Math.sin(yaw);
                dz = (float) Math.sin(pitch);
                dy = (hanging ? -1 : 1) * (float) Math.sqrt(Math.max(0.05, 1 - dx * dx - dz * dz));
            } else {
                if (hanging) pitch -= Math.toRadians(12);
                if (prog.down) pitch -= Math.toRadians(hanging ? 50 : 40); // forme projetée au sol devant le laser
                dx = (float) (Math.sin(yaw) * Math.cos(pitch));
                dy = (float) Math.sin(pitch);
                dz = (float) (Math.cos(yaw) * Math.cos(pitch));
            }
            int rgb = AudioLink.color(colorId, now, (float) k / (ang.length / 2f));
            float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float free = Fx.ray(vc, pose, 0, oy, oz, dx, dy, dz, 28, 0.011f, rgb, 0.6f * i);
            boolean hit = Fx.lastHit;
            float ex = dx / l * free, ey = oy + dy / l * free, ez = oz + dz / l * free;
            // la forme se dessine là où les rayons touchent (sol, mur, plafond)
            if (hit && prevHit && Math.abs(free - prevFree) < 3f) {
                Fx.line(vc, pose, px0, py0, pz0, ex, ey, ez, 0.035f, rgb, 0.95f * i);
            }
            if (k == 0) {
                fx0 = ex; fy0 = ey; fz0 = ez; firstHit = hit; firstFree = free;
            }
            prevHit = hit;
            prevFree = free;
            px0 = ex; py0 = ey; pz0 = ez;
        }
        if (prog.closedAt(t) && firstHit && prevHit && Math.abs(firstFree - prevFree) < 3f) {
            Fx.line(vc, pose, px0, py0, pz0, fx0, fy0, fz0, 0.035f, AudioLink.color(colorId, now, 0), 0.95f * i);
        }
        Fx.glow(vc, pose.last().pose(), 0, oy, oz, 0.06f, AudioLink.color(colorId, now, 0), i);
        pose.popPose();
        return true;
    }

    // ---------------------------------------------------------------- Enseigne néon personnalisée

    /** Pictogrammes néon : segments dans un carré -1..1. */
    public static final String[] ICONS = {"Aucun", "Cœur", "Étoile", "Cocktail", "Note", "Flèche", "Éclair", "Couronne", "Lèvres", "Diamant", "Smiley"};

    private static float[] icon(int id) {
        return switch (id) {
            case 1 -> closedPath(LaserProgram.preset(2));
            case 2 -> closedPath(LaserProgram.preset(1));
            case 3 -> new float[]{-0.7f, 0.8f, 0.7f, 0.8f, 0.7f, 0.8f, 0, 0, -0.7f, 0.8f, 0, 0, 0, 0, 0, -0.7f, -0.45f, -0.75f, 0.45f, -0.75f,
                    0.3f, 0.95f, 0.6f, 0.4f};
            case 4 -> new float[]{-0.3f, -0.6f, -0.3f, 0.7f, -0.3f, 0.7f, 0.5f, 0.85f, 0.5f, 0.85f, 0.5f, -0.4f,
                    -0.3f, -0.6f, -0.6f, -0.75f, 0.5f, -0.4f, 0.2f, -0.6f};
            case 5 -> new float[]{-0.8f, 0, 0.6f, 0, 0.6f, 0, 0.15f, 0.45f, 0.6f, 0, 0.15f, -0.45f};
            case 6 -> new float[]{0.2f, 0.9f, -0.35f, 0.05f, -0.35f, 0.05f, 0.25f, 0.05f, 0.25f, 0.05f, -0.2f, -0.9f};
            case 7 -> new float[]{-0.8f, -0.5f, 0.8f, -0.5f, -0.8f, -0.5f, -0.8f, 0.5f, -0.8f, 0.5f, -0.4f, 0.05f, -0.4f, 0.05f, 0, 0.6f,
                    0, 0.6f, 0.4f, 0.05f, 0.4f, 0.05f, 0.8f, 0.5f, 0.8f, 0.5f, 0.8f, -0.5f};
            case 8 -> lips();
            case 9 -> new float[]{-0.8f, 0.3f, -0.4f, 0.75f, -0.4f, 0.75f, 0.4f, 0.75f, 0.4f, 0.75f, 0.8f, 0.3f, 0.8f, 0.3f, 0, -0.85f,
                    0, -0.85f, -0.8f, 0.3f, -0.8f, 0.3f, 0.8f, 0.3f, -0.4f, 0.75f, -0.15f, 0.3f, 0.4f, 0.75f, 0.15f, 0.3f,
                    -0.15f, 0.3f, 0, -0.85f, 0.15f, 0.3f, 0, -0.85f};
            case 10 -> smiley();
            default -> new float[0];
        };
    }

    private static float[] closedPath(float[] pts) {
        int n = pts.length / 2;
        float[] s = new float[n * 4];
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s[i * 4] = pts[i * 2];
            s[i * 4 + 1] = -pts[i * 2 + 1];
            s[i * 4 + 2] = pts[j * 2];
            s[i * 4 + 3] = -pts[j * 2 + 1];
        }
        return s;
    }

    private static float[] smiley() {
        java.util.List<Float> s = new java.util.ArrayList<>();
        int n = 24;
        for (int i = 0; i < n; i++) { // visage
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            s.add((float) Math.cos(a0) * 0.85f); s.add((float) Math.sin(a0) * 0.85f);
            s.add((float) Math.cos(a1) * 0.85f); s.add((float) Math.sin(a1) * 0.85f);
        }
        for (int i = 0; i < 10; i++) { // sourire
            double a0 = Math.PI * (1.15 + 0.7 * i / 10), a1 = Math.PI * (1.15 + 0.7 * (i + 1) / 10);
            s.add((float) Math.cos(a0) * 0.5f); s.add((float) Math.sin(a0) * 0.5f - 0.05f);
            s.add((float) Math.cos(a1) * 0.5f); s.add((float) Math.sin(a1) * 0.5f - 0.05f);
        }
        for (float ex : new float[]{-0.3f, 0.3f}) { s.add(ex); s.add(0.2f); s.add(ex); s.add(0.4f); } // yeux
        float[] out = new float[s.size()];
        for (int i = 0; i < out.length; i++) out[i] = s.get(i);
        return out;
    }

    private static float[] lips() {
        int n = 20;
        float[] up = new float[n * 2], lo = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double x = -0.9 + 1.8 * i / (n - 1);
            up[i * 2] = (float) x;
            up[i * 2 + 1] = (float) (0.35 * Math.cos(x * 1.7) + 0.12 * Math.abs(Math.sin(x * 3.4)));
            lo[i * 2] = (float) x;
            lo[i * 2 + 1] = (float) (-0.45 * Math.cos(x * 1.7));
        }
        float[] s = new float[(n - 1) * 8 + 4];
        int k = 0;
        for (int i = 0; i < n - 1; i++) {
            s[k++] = up[i * 2]; s[k++] = up[i * 2 + 1]; s[k++] = up[i * 2 + 2]; s[k++] = up[i * 2 + 3];
            s[k++] = lo[i * 2]; s[k++] = lo[i * 2 + 1]; s[k++] = lo[i * 2 + 2]; s[k++] = lo[i * 2 + 3];
        }
        s[k++] = -0.9f; s[k++] = 0f; s[k++] = 0.9f; s[k] = 0f;
        return s;
    }

    /**
     * Enseigne néon : texte libre et/ou pictogramme en tubes lumineux, avec halo coloré sur le mur.
     * Repère : déjà tourné selon l'orientation (+Z = devant), origine au centre bas du bloc.
     */
    public static void neonSign(ClubDeviceBlockEntity be, int colorId, float level, long now, PoseStack pose, MultiBufferSource buffers) {
        var p = be.getBlockPos();
        int rgb = AudioLink.color(colorId, now, (p.getX() + p.getZ()) * 0.06f);
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float scale = be.neonSize / 100f;
        float px = 1 / 16f, z = 0.5f - 14.5f * px + 0.008f;
        String text = be.neonText;
        float[] ic = icon(be.neonIcon);
        Font font = Minecraft.getInstance().font;
        int tw = text.isEmpty() ? 0 : font.width(text);
        // dimensions en blocs
        float textH = 0.42f * scale, k = textH / 8f, textW = tw * k;
        float iconS = (text.isEmpty() ? 0.6f : 0.42f) * scale;
        float gap = ic.length > 0 && tw > 0 ? 0.08f * scale : 0;
        float totalW = textW + (ic.length > 0 ? iconS : 0) + gap;
        float x0 = -totalW / 2, cy = 0.5f;
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        float a = Math.min(1f, level * 1.3f);
        // pictogramme
        if (ic.length > 0) {
            float icx = x0 + iconS / 2, h2 = iconS / 2;
            for (int i = 0; i + 3 < ic.length; i += 4) {
                float ax = icx + ic[i] * h2, ay = cy + ic[i + 1] * h2, bx = icx + ic[i + 2] * h2, by = cy + ic[i + 3] * h2;
                segment(vc, m, ax, ay, bx, by, z + 0.004f, 0.016f * scale + 0.006f, r, g, b, a);
                segment(vc, m, ax, ay, bx, by, z, 0.05f * scale + 0.01f, r, g, b, 0.22f * level);
            }
        }
        // texte : police du jeu, tube clair + contour coloré lumineux
        if (tw > 0) {
            float tx = x0 + (ic.length > 0 ? iconS + gap : 0);
            pose.pushPose();
            pose.translate(tx, cy + textH / 2, z + 0.008f);
            pose.scale(k, -k, k);
            int core = 0xFF000000 | mix(rgb, 0xFFFFFF, 0.55f);
            int outline = 0xFF000000 | rgb;
            font.drawInBatch8xOutline(Component.literal(text).getVisualOrderText(), 0, 0, core, outline,
                    pose.last().pose(), buffers, FULL_BRIGHT);
            pose.popPose();
        }
    }

    private static int mix(int a, int b, float f) {
        int r = (int) ((a >> 16 & 0xFF) * (1 - f) + (b >> 16 & 0xFF) * f);
        int g = (int) ((a >> 8 & 0xFF) * (1 - f) + (b >> 8 & 0xFF) * f);
        int bl = (int) ((a & 0xFF) * (1 - f) + (b & 0xFF) * f);
        return r << 16 | g << 8 | bl;
    }

    static void segment(VertexConsumer vc, Matrix4f m, float ax, float ay, float bx, float by, float z,
                        float half, float r, float g, float b, float a) {
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-5f) return;
        float nx = -dy / len * half, ny = dx / len * half, ex = dx / len * half, ey = dy / len * half;
        ax -= ex; ay -= ey; bx += ex; by += ey;
        Fx.quad(vc, m, ax + nx, ay + ny, z, ax - nx, ay - ny, z, bx - nx, by - ny, z, bx + nx, by + ny, z, r, g, b, a, a);
    }

    private ClubFxRenderer() {}
}
