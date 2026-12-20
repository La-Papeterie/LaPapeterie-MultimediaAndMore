package com.minephone.client;

import com.minephone.block.PrinterBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Feuille qui sort de la fente pendant l'impression, ligne après ligne, puis glisse sur le bac. */
public class PrinterRenderer implements BlockEntityRenderer<PrinterBlock.Entity> {
    private static final ResourceLocation PAPER = new ResourceLocation(com.minephone.MinePhone.MODID, "textures/block/printer_paper.png");

    public PrinterRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(PrinterBlock.Entity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) return;
        screen(be, pt, pose, buf);
        if (be.jobStart == 0) return;
        float t = (be.getLevel().getGameTime() - be.jobStart + pt) / PrinterBlock.Entity.JOB_TICKS;
        if (t < 0.1f || t > 1.05f) return;
        float out = Math.min(1f, (t - 0.1f) / 0.85f); // part de la feuille sortie
        out = (float) Math.floor(out * 24) / 24f + (out * 24 % 1) * 0.3f / 24f; // avance par à-coups, comme une vraie tête d'impression
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - be.getBlockState().getValue(PrinterBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(PAPER));
        float x0 = 2.6f / 16, x1 = 11.4f / 16, len = 6f / 16 * out;
        float zs = 3.84f / 16, ys = 1.6f / 16; // fente de sortie, au-dessus du bac
        float ze = zs - len, ye = ys - Math.min(len, 3.5f / 16) * 0.15f; // la feuille se pose sur le bac en sortant
        float v = 1 - out; // on voit le haut de la page en premier
        int c = be.jobPhoto ? 0xFFF4F0FF : 0xFFFFFFFF;
        quad(vc, m, n, x0, x1, ys, zs, ye, ze, v, light, c);
        pose.popPose();
    }

    private static final ResourceLocation WHITE = new ResourceLocation("minecraft", "textures/block/white_concrete.png");

    /** Écran tactile de façade : état, page en cours, barre de progression, compteur de pages. */
    private void screen(PrinterBlock.Entity be, float pt, PoseStack pose, MultiBufferSource buf) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - be.getBlockState().getValue(PrinterBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        // dalle de l'écran (dans le contour noir du modèle), éclairée
        float sx0 = 3.95f / 16, sx1 = 9.05f / 16, sy0 = 2.75f / 16, sy1 = 5.25f / 16, z = 3.39f / 16;
        boolean busy = be.jobStart != 0;
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        VertexConsumer vc = buf.getBuffer(RenderType.entitySolid(WHITE));
        int full = 0xF000F0;
        face(vc, m, n, sx0, sy0, sx1, sy1, z, busy ? 0xFFE8F2FF : 0xFFF2F4F7, full);
        face(vc, m, n, sx0, sy1 - 0.45f / 16, sx1, sy1, z - 0.0005f, 0xFF2F6FD6, full); // bandeau du haut
        if (busy) {
            float t = Math.min(1f, (be.getLevel().getGameTime() - be.jobStart + pt) / PrinterBlock.Entity.JOB_TICKS);
            face(vc, m, n, sx0 + 0.3f / 16, sy0 + 0.35f / 16, sx1 - 0.3f / 16, sy0 + 0.6f / 16, z - 0.0005f, 0xFFC9D3E0, full);
            face(vc, m, n, sx0 + 0.3f / 16, sy0 + 0.35f / 16, sx0 + 0.3f / 16 + (sx1 - sx0 - 0.6f / 16) * t, sy0 + 0.6f / 16, z - 0.001f, 0xFF2F6FD6, full);
        }
        // texte : à l'endroit vu de face (le repère du texte va vers +x, +y vers le bas)
        var font = net.minecraft.client.Minecraft.getInstance().font;
        pose.translate(sx1, sy1, z - 0.002f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        float k = 1 / 16f / 16f * 0.55f; // ~1/16 de bloc pour 16 px de texte
        pose.scale(k, -k, k);
        m = pose.last().pose();
        int wpx = (int) ((sx1 - sx0) / k);
        String head = busy ? "Impression" : "Prête";
        String l1 = busy ? (be.jobPhoto ? "Photo" : "Document") + "  1/" + Math.max(1, be.queued) : (be.queued > 0 ? be.queued + " en attente" : "En attente");
        String l2 = be.printed + " pages imprimées";
        drawText(font, buf, m, head, 6, 2, 0xFFFFFFFF);
        drawText(font, buf, m, font.plainSubstrByWidth(l1, wpx - 10), 6, 16, 0xFF1B2433);
        if (!busy) drawText(font, buf, m, font.plainSubstrByWidth(l2, wpx - 10), 6, 28, 0xFF5B6575);
        pose.popPose();
    }

    private static void drawText(net.minecraft.client.gui.Font font, MultiBufferSource buf, Matrix4f m, String s, float x, float y, int c) {
        font.drawInBatch(s, x, y, c, false, m, buf, net.minecraft.client.gui.Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
    }

    /** Rectangle coloré tourné vers l'avant de l'imprimante (-Z). */
    private static void face(VertexConsumer vc, Matrix4f m, Matrix3f n, float x0, float y0, float x1, float y1, float z, int c, int light) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        vc.vertex(m, x0, y0, z).color(r, g, b, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x0, y1, z).color(r, g, b, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x1, y1, z).color(r, g, b, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x1, y0, z).color(r, g, b, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, float x0, float x1, float y0, float z0, float y1, float z1, float v, int light, int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        vertex(vc, m, n, x0, y0, z0, 0, v, light, r, g, b);
        vertex(vc, m, n, x1, y0, z0, 1, v, light, r, g, b);
        vertex(vc, m, n, x1, y1, z1, 1, 1, light, r, g, b);
        vertex(vc, m, n, x0, y1, z1, 0, 1, light, r, g, b);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light, int r, int g, int b) {
        vc.vertex(m, x, y, z).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
    }
}
