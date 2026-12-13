package com.cinematv.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Primitives de dessin pour les effets lumineux (mélange additif, voir {@link ModRenderTypes#glow()}).
 * Pendant le rendu d'un appareil ({@link #beginClip}), les faisceaux s'arrêtent sur le premier bloc plein rencontré
 * et laissent une tache de lumière à l'impact.
 */
public final class Fx {
    // ---------------------------------------------------------------- arrêt des faisceaux sur les blocs

    private static Level clipLevel;
    private static double baseX, baseY, baseZ;
    private static final Matrix4f BASE_INV = new Matrix4f();
    private static final Matrix4f TMP = new Matrix4f();
    private static final Vector3f V0 = new Vector3f(), V1 = new Vector3f();
    private static final BlockPos.MutableBlockPos CELL = new BlockPos.MutableBlockPos();
    /** Dernier rayon : touché ou non, et point d'impact en coordonnées locales. */
    public static boolean lastHit;

    /** À appeler au début du rendu d'un appareil : {@code base} = matrice de la pose à l'origine du bloc. */
    public static void beginClip(Level level, BlockPos pos, Matrix4f base) {
        clipLevel = level;
        baseX = pos.getX();
        baseY = pos.getY();
        baseZ = pos.getZ();
        BASE_INV.set(base).invert();
    }

    public static void endClip() {
        clipLevel = null;
    }

    /** Longueur libre d'un rayon (repère local de la pose courante), au plus {@code len}. */
    public static float clip(PoseStack pose, float ox, float oy, float oz, float dx, float dy, float dz, float len) {
        lastHit = false;
        if (clipLevel == null) return len;
        TMP.set(BASE_INV).mul(pose.last().pose());
        TMP.transformPosition(ox, oy, oz, V0);
        TMP.transformDirection(dx, dy, dz, V1);
        float l = V1.length();
        if (l < 1e-6f) return len;
        V1.div(l);
        double d = raycast(clipLevel, baseX + V0.x, baseY + V0.y, baseZ + V0.z, V1.x, V1.y, V1.z, len);
        lastHit = d < len;
        return (float) d;
    }

    /** Parcours de grille (DDA) : distance jusqu'au premier bloc opaque, en ignorant le bloc de départ. */
    private static double raycast(Level level, double x, double y, double z, double dx, double dy, double dz, double max) {
        int cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double tdx = Math.abs(1 / dx), tdy = Math.abs(1 / dy), tdz = Math.abs(1 / dz);
        double tx = dx > 0 ? (cx + 1 - x) * tdx : (x - cx) * tdx;
        double ty = dy > 0 ? (cy + 1 - y) * tdy : (y - cy) * tdy;
        double tz = dz > 0 ? (cz + 1 - z) * tdz : (z - cz) * tdz;
        if (Double.isNaN(tx)) tx = Double.MAX_VALUE;
        if (Double.isNaN(ty)) ty = Double.MAX_VALUE;
        if (Double.isNaN(tz)) tz = Double.MAX_VALUE;
        int sx0 = cx, sy0 = cy, sz0 = cz;
        for (int i = 0; i < 256; i++) {
            double t;
            if (tx < ty && tx < tz) {
                t = tx;
                cx += sx;
                tx += tdx;
            } else if (ty < tz) {
                t = ty;
                cy += sy;
                ty += tdy;
            } else {
                t = tz;
                cz += sz;
                tz += tdz;
            }
            if (t > max) return max;
            if (cx == sx0 && cy == sy0 && cz == sz0) continue;
            CELL.set(cx, cy, cz);
            BlockState st = level.getBlockState(CELL);
            if (!st.isAir() && st.canOcclude()) return t;
        }
        return max;
    }

    // ---------------------------------------------------------------- formes

    /** Cône/faisceau partant de (ox,oy,oz) dans la direction (dx,dy,dz). r0 → r1 de rayon, alpha a0 → 0. */
    public static void cone(VertexConsumer vc, PoseStack pose, float ox, float oy, float oz,
                            float dx, float dy, float dz, float len, float r0, float r1,
                            int rgb, float a0, int segments) {
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-5f || a0 <= 0.003f) return;
        float free = clip(pose, ox, oy, oz, dx, dy, dz, len);
        boolean hit = lastHit;
        float k = free / len;
        float rEnd = r0 + (r1 - r0) * k;
        float aEnd = hit ? a0 * (1 - k) * 0.9f : 0f;
        pose.pushPose();
        pose.translate(ox, oy, oz);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, dx / l, dy / l, dz / l));
        Matrix4f m = pose.last().pose();
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        for (int i = 0; i < segments; i++) {
            double t0 = Math.PI * 2 * i / segments, t1 = Math.PI * 2 * (i + 1) / segments;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            quad(vc, m, c0 * r0, 0, s0 * r0, c1 * r0, 0, s1 * r0, c1 * rEnd, free, s1 * rEnd, c0 * rEnd, free, s0 * rEnd,
                    r, g, b, a0, aEnd);
        }
        if (hit && aEnd > 0.01f) {
            // tache de lumière sur la surface touchée
            disc(vc, m, 0, free - 0.02f, 0, rEnd * 1.3f, r, g, b, Math.min(1f, aEnd * 1.6f), 0, 1, 0);
        }
        pose.popPose();
    }

    /** Rayon fin (laser) : un tube à 4 faces, arrêté par les blocs. Renvoie la longueur dessinée. */
    public static float ray(VertexConsumer vc, PoseStack pose, float ox, float oy, float oz,
                            float dx, float dy, float dz, float len, float width, int rgb, float a) {
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-5f || a <= 0.003f) return 0;
        float free = clip(pose, ox, oy, oz, dx, dy, dz, len);
        boolean hit = lastHit;
        pose.pushPose();
        pose.translate(ox, oy, oz);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, dx / l, dy / l, dz / l));
        Matrix4f m = pose.last().pose();
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float aEnd = hit ? a * 0.8f : 0f;
        for (int i = 0; i < 4; i++) {
            double t0 = Math.PI * 2 * i / 4, t1 = Math.PI * 2 * (i + 1) / 4;
            float c0 = (float) Math.cos(t0) * width, s0 = (float) Math.sin(t0) * width;
            float c1 = (float) Math.cos(t1) * width, s1 = (float) Math.sin(t1) * width;
            quad(vc, m, c0, 0, s0, c1, 0, s1, c1, free, s1, c0, free, s0, r, g, b, a, aEnd);
        }
        if (hit) disc(vc, m, 0, free - 0.01f, 0, width * 5, r, g, b, a, 0, 1, 0); // point d'impact
        pose.popPose();
        lastHit = hit;
        return free;
    }

    /** Trait lumineux entre deux points (repère local). */
    public static void line(VertexConsumer vc, PoseStack pose, float ax, float ay, float az, float bx, float by, float bz,
                            float width, int rgb, float a) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-4f) return;
        pose.pushPose();
        pose.translate(ax, ay, az);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, dx / l, dy / l, dz / l));
        Matrix4f m = pose.last().pose();
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        quad(vc, m, -width, 0, 0, width, 0, 0, width, l, 0, -width, l, 0, r, g, b, a, a);
        quad(vc, m, 0, 0, -width, 0, 0, width, 0, l, width, 0, l, -width, r, g, b, a, a);
        pose.popPose();
    }

    /**
     * Halo doux : trois disques croisés au dégradé radial (opaque au centre, transparent au bord),
     * qui donnent une lueur ronde et naturelle quel que soit l'angle de vue.
     */
    public static void glow(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float s, int rgb, float a) {
        if (a <= 0.003f) return;
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        a *= 0.6f;
        disc(vc, m, cx, cy, cz, s, r, g, b, a, 0, 0, 1);
        disc(vc, m, cx, cy, cz, s, r, g, b, a, 1, 0, 0);
        disc(vc, m, cx, cy, cz, s, r, g, b, a, 0, 1, 0);
    }

    /** Disque au dégradé radial (cœur plus dense), perpendiculaire à l'axe (nx, ny, nz) = X, Y ou Z. */
    public static void disc(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float s,
                            float r, float g, float b, float a, float nx, float ny, float nz) {
        int seg = 16;
        float mid = s * 0.35f, aMid = a * 0.35f;
        for (int i = 0; i < seg; i++) {
            double t0 = Math.PI * 2 * i / seg, t1 = Math.PI * 2 * (i + 1) / seg;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            float[] p0 = pt(c0 * mid, s0 * mid, nx, ny, nz), p1 = pt(c1 * mid, s1 * mid, nx, ny, nz);
            float[] q0 = pt(c0 * s, s0 * s, nx, ny, nz), q1 = pt(c1 * s, s1 * s, nx, ny, nz);
            // cœur : centre -> anneau intermédiaire
            quad(vc, m, cx, cy, cz, cx, cy, cz, cx + p1[0], cy + p1[1], cz + p1[2], cx + p0[0], cy + p0[1], cz + p0[2], r, g, b, a, aMid);
            // couronne : anneau intermédiaire -> bord transparent
            quad(vc, m, cx + p0[0], cy + p0[1], cz + p0[2], cx + p1[0], cy + p1[1], cz + p1[2],
                    cx + q1[0], cy + q1[1], cz + q1[2], cx + q0[0], cy + q0[1], cz + q0[2], r, g, b, aMid, 0f);
        }
    }

    private static float[] pt(float u, float v, float nx, float ny, float nz) {
        if (nx != 0) return new float[]{0, u, v};
        if (ny != 0) return new float[]{u, 0, v};
        return new float[]{u, v, 0};
    }

    /** Quadrilatère dessiné des deux côtés ; alpha aStart sur les sommets 0-1, aEnd sur 2-3. */
    public static void quad(VertexConsumer vc, Matrix4f m,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            float x2, float y2, float z2, float x3, float y3, float z3,
                            float r, float g, float b, float aStart, float aEnd) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, aStart).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, aStart).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, aEnd).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, aEnd).endVertex();

        vc.vertex(m, x3, y3, z3).color(r, g, b, aEnd).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, aEnd).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, aStart).endVertex();
        vc.vertex(m, x0, y0, z0).color(r, g, b, aStart).endVertex();
    }

    private Fx() {}
}
