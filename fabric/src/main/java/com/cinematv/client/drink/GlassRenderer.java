package com.cinematv.client.drink;

import com.cinematv.drink.GlassBlock;
import com.cinematv.drink.GlassBlockEntity;
import com.cinematv.drink.GlassContents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Dessine les verres (parois translucides) et leur boisson (couleur du mélange, hauteur selon les doses). */
public class GlassRenderer implements BlockEntityRenderer<GlassBlockEntity> {
    public GlassRenderer(BlockEntityRendererProvider.Context ctx) {}

    private static TextureAtlasSprite sprite(String id) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(new ResourceLocation(id));
    }

    @Override
    public void render(GlassBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        if (be.count() == 0) return;
        double dy = GlassBlock.drop(be.getLevel(), be.getBlockPos());
        ps.pushPose();
        ps.translate(0, dy, 0);
        for (int i = 0; i < GlassBlockEntity.MAX; i++) {
            if (be.get(i).isEmpty()) continue;
            double[] c = GlassBlockEntity.spot(i);
            if (be.isGlass(i)) {
                if (com.cinematv.drink.GlassItem.isFlute(be.get(i))) flute(ps, buf, (float) c[0], (float) c[1], be.glass(i), light);
                else glass(ps, buf, (float) c[0], (float) c[1], be.glass(i), light);
            }
            else standing(ps, buf, be.get(i), (float) c[0], 0, (float) c[1], 0.55f, light, be.getLevel());
        }
        ps.popPose();
    }

    /** Un verre : fond épais, parois translucides et boisson à la bonne hauteur. */
    public static void glass(PoseStack ps, MultiBufferSource buf, float cx, float cz, GlassContents g, int light) {
        VertexConsumer vc = buf.getBuffer(RenderType.translucent());
        TextureAtlasSprite white = sprite("minecraft:block/white_concrete");
        float r = 1.8f / 16, h = 5f / 16, base = 0.5f / 16;
        if (!g.empty()) {
            int col = g.color();
            float lh = base + (h - base - 0.6f / 16) * g.doses.size() / GlassContents.MAX;
            float rr = (col >> 16 & 0xFF) / 255f, gg = (col >> 8 & 0xFF) / 255f, bb = (col & 0xFF) / 255f;
            box(ps, vc, white, cx - r + 0.3f / 16, base, cz - r + 0.3f / 16, cx + r - 0.3f / 16, lh, cz + r - 0.3f / 16, rr, gg, bb, 0.85f, light);
        }
        box(ps, vc, white, cx - r, 0, cz - r, cx + r, base, cz + r, 0.85f, 0.92f, 1f, 0.45f, light);
        shell(ps, vc, white, cx - r, base, cz - r, cx + r, h, cz + r, 0.85f, 0.93f, 1f, 0.16f, light);
    }

    /** Flûte à champagne : pied, tige fine et calice étroit et haut. */
    public static void flute(PoseStack ps, MultiBufferSource buf, float cx, float cz, GlassContents g, int light) {
        VertexConsumer vc = buf.getBuffer(RenderType.translucent());
        TextureAtlasSprite white = sprite("minecraft:block/white_concrete");
        float p = 1f / 16, foot = 1.3f * p, stem = 0.25f * p, r = 0.9f * p, y0 = 2.2f * p, h = 6.5f * p;
        box(ps, vc, white, cx - foot, 0, cz - foot, cx + foot, 0.25f * p, cz + foot, 0.9f, 0.95f, 1f, 0.6f, light);
        box(ps, vc, white, cx - stem, 0.25f * p, cz - stem, cx + stem, y0, cz + stem, 0.9f, 0.95f, 1f, 0.6f, light);
        if (!g.empty()) {
            int col = g.color();
            float lh = y0 + 0.2f * p + (h - y0 - 0.8f * p) * g.doses.size() / GlassContents.MAX;
            box(ps, vc, white, cx - r + 0.2f * p, y0 + 0.2f * p, cz - r + 0.2f * p, cx + r - 0.2f * p, lh, cz + r - 0.2f * p,
                    (col >> 16 & 0xFF) / 255f, (col >> 8 & 0xFF) / 255f, (col & 0xFF) / 255f, 0.8f, light);
        }
        shell(ps, vc, white, cx - r, y0, cz - r, cx + r, h, cz + r, 0.85f, 0.93f, 1f, 0.16f, light);
    }

    /** Objet debout (bouteille) : son modèle 3D rond, posé par le bas. */
    public static void standing(PoseStack ps, MultiBufferSource buf, net.minecraft.world.item.ItemStack st, float x, float y, float z, float size, int light,
                                net.minecraft.world.level.Level level) {
        var ir = Minecraft.getInstance().getItemRenderer();
        ps.pushPose();
        ps.translate(x, y + size / 2, z);
        ps.scale(size * 1.6f, size * 1.6f, size * 1.6f);
        ir.renderStatic(st, net.minecraft.world.item.ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buf, level, 0);
        ps.popPose();
    }

    /** Parois seules (sans dessus), visibles de l'extérieur et de l'intérieur : vraiment transparent. */
    private static void shell(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                              float r, float g, float b, float a, int light) {
        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        float[][] w = {{x0, z0, x1, z0, 0, -1}, {x1, z1, x0, z1, 0, 1}, {x0, z1, x0, z0, -1, 0}, {x1, z0, x1, z1, 1, 0}};
        for (float[] q : w) {
            quad(vc, m, nm, s, q[0], y0, q[1], q[0], y1, q[1], q[2], y1, q[3], q[2], y0, q[3], q[4], 0, q[5], r, g, b, a, light, u0, u1, v0, v1);
            quad(vc, m, nm, s, q[2], y0, q[3], q[2], y1, q[3], q[0], y1, q[1], q[0], y0, q[1], -q[4], 0, -q[5], r, g, b, a, light, u0, u1, v0, v1);
        }
        // liseré du bord
        float t = 0.15f / 16;
        box(ps, vc, s, x0, y1 - t, z0, x1, y1, z0 + t, 1, 1, 1, 0.5f, light);
        box(ps, vc, s, x0, y1 - t, z1 - t, x1, y1, z1, 1, 1, 1, 0.5f, light);
        box(ps, vc, s, x0, y1 - t, z0, x0 + t, y1, z1, 1, 1, 1, 0.5f, light);
        box(ps, vc, s, x1 - t, y1 - t, z0, x1, y1, z1, 1, 1, 1, 0.5f, light);
    }

    private static void box(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                            float r, float g, float b, float a, int light) {
        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        // haut
        quad(vc, m, nm, s, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, r, g, b, a, light, u0, u1, v0, v1);
        // bas
        quad(vc, m, nm, s, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, r, g, b, a, light, u0, u1, v0, v1);
        // côtés
        quad(vc, m, nm, s, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1, r, g, b, a, light, u0, u1, v0, v1);
        quad(vc, m, nm, s, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, 0, 0, 1, r, g, b, a, light, u0, u1, v0, v1);
        quad(vc, m, nm, s, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0, r, g, b, a, light, u0, u1, v0, v1);
        quad(vc, m, nm, s, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0, r, g, b, a, light, u0, u1, v0, v1);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f nm, TextureAtlasSprite s,
                             float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, float r, float g, float b, float a, int light, float u0, float u1, float v0, float v1) {
        vc.vertex(m, ax, ay, az).color(r, g, b, a).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, nx, ny, nz).endVertex();
        vc.vertex(m, bx, by, bz).color(r, g, b, a).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, nx, ny, nz).endVertex();
        vc.vertex(m, cx, cy, cz).color(r, g, b, a).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, nx, ny, nz).endVertex();
        vc.vertex(m, dx, dy, dz).color(r, g, b, a).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, nx, ny, nz).endVertex();
    }
}
