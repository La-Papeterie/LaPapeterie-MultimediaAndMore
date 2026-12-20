package com.minephone.client;

import com.minephone.block.PhotoFrameBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Cadre : baguette de bois foncé, passe-partout blanc, et la photo (ou la vidéo) ajustée sans déformation. */
public class PhotoFrameRenderer implements BlockEntityRenderer<PhotoFrameBlock.Entity> {
    private static final ResourceLocation WOOD = new ResourceLocation("minecraft", "textures/block/dark_oak_planks.png");
    private static final ResourceLocation MAT = new ResourceLocation("minecraft", "textures/block/white_concrete.png");

    // shortcut: un seul lecteur vidéo dans VideoCache, donc seul le cadre vidéo le plus proche bouge (les autres montrent la miniature) ; à revoir si on veut plusieurs vidéos animées
    private static BlockPos activeVideo;
    private static double activeDist = Double.MAX_VALUE;

    public PhotoFrameRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(PhotoFrameBlock.Entity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        float w = be.width, h = be.height;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(PhotoFrameBlock.FACING).toYRot()));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float front = -0.5f + 1 / 16f, x0 = -w / 2; // même repère que les écrans CinemaTV
        // baguette (tout le cadre) puis passe-partout un peu en avant
        quad(buf.getBuffer(RenderType.entitySolid(WOOD)), m, n, x0, 0, x0 + w, h, front + 0.002f, 0, 0, w, h, light);
        float b = Math.min(w, h) * 0.06f + 0.03f;
        quad(buf.getBuffer(RenderType.entitySolid(MAT)), m, n, x0 + b, b, x0 + w - b, h - b, front + 0.005f, 0, 0, 1, 1, light);
        long pid = be.pid();
        PhotoCache.Photo p = pid == 0 ? null : image(be, pid);
        if (p != null && p.w() > 0 && p.h() > 0) {
            float aw = w - 2 * b - 0.08f, ah = h - 2 * b - 0.08f, s = Math.min(aw / p.w(), ah / p.h());
            float iw = p.w() * s, ih = p.h() * s, ix = -iw / 2, iy = (h - ih) / 2;
            quad(buf.getBuffer(RenderType.entitySolid(p.tex())), m, n, ix, iy, ix + iw, iy + ih, front + 0.008f, 0, 0, 1, 1, light);
        }
        // dos en bois pour les grands cadres vus de côté
        VertexConsumer vc = buf.getBuffer(RenderType.entitySolid(WOOD));
        float z = -0.5f - 0.002f;
        vertex(vc, m, n, x0, h, z, 0, 0, light, -1);
        vertex(vc, m, n, x0 + w, h, z, w, 0, light, -1);
        vertex(vc, m, n, x0 + w, 0, z, w, h, light, -1);
        vertex(vc, m, n, x0, 0, z, 0, h, light, -1);
        pose.popPose();
    }

    private static PhotoCache.Photo image(PhotoFrameBlock.Entity be, long pid) {
        if (!VideoCache.isVideo(pid)) return be.photo.hasTag() ? PhotoCache.print(be.photo.getTag()) : PhotoCache.get(pid);
        var mc = Minecraft.getInstance();
        double d = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(be.getBlockPos().getCenter());
        boolean mine = be.getBlockPos().equals(activeVideo);
        if (mine) activeDist = d;
        else if (d < 144 && (activeVideo == null || d < activeDist - 1)) {
            activeVideo = be.getBlockPos();
            activeDist = d;
            mine = true;
        }
        if (mine && d > 196) activeVideo = null; // trop loin : on laisse la place
        if (mine && mc.screen == null) return VideoCache.frame(pid); // muette, en boucle
        return PhotoCache.thumb(pid);
    }

    /** Face avant (vers +Z, comme l'image des écrans), u/v de (u0,v0) à (u1,v1). */
    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, float x0, float y0, float x1, float y1, float z,
                             float u0, float v0, float u1, float v1, int light) {
        vertex(vc, m, n, x0, y0, z, u0, v1, light, 1);
        vertex(vc, m, n, x1, y0, z, u1, v1, light, 1);
        vertex(vc, m, n, x1, y1, z, u1, v0, light, 1);
        vertex(vc, m, n, x0, y1, z, u0, v0, light, 1);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, nz).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(PhotoFrameBlock.Entity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
