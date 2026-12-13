package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlock;
import com.cinematv.block.VideoScreenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Image de la platine VIDÉO (C) de la table DJ liée, à la taille choisie. */
public class VideoScreenRenderer implements BlockEntityRenderer<VideoScreenBlockEntity> {
    private static final ResourceLocation OFF = new ResourceLocation("minecraft", "textures/block/black_concrete.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final double AUTO_RANGE = 48;

    public VideoScreenRenderer(BlockEntityRendererProvider.Context ctx) {}

    /** Table source : celle choisie, sinon la plus proche (recherchée toutes les 2 s). */
    static ClubDeviceBlockEntity booth(VideoScreenBlockEntity be) {
        var level = be.getLevel();
        if (level == null) return null;
        BlockPos p = be.booth;
        if (p == null) {
            long t = level.getGameTime();
            if (t >= be.nextAutoCheck) {
                be.nextAutoCheck = t + 40;
                double best = AUTO_RANGE * AUTO_RANGE;
                be.autoBooth = null;
                for (BlockPos d : ClubDeviceBlockEntity.CLIENT_DJ) {
                    double dist = d.distSqr(be.getBlockPos());
                    if (dist < best) {
                        best = dist;
                        be.autoBooth = d;
                    }
                }
            }
            p = be.autoBooth;
        }
        if (p == null) return null;
        return level.getBlockEntity(p) instanceof ClubDeviceBlockEntity dj && dj.kind() == ClubDeviceBlock.Kind.DJ_BOOTH ? dj : null;
    }

    @Override
    public void render(VideoScreenBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Direction facing = be.getBlockState().getValue(ScreenBlock.FACING);
        float w = be.width, h = be.height;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        ClubDeviceBlockEntity dj = booth(be);
        ResourceLocation tex = dj == null ? null : ScreenRenderer.texture(dj.decks[dj.screenDeck]);
        float front = -0.5f + 2 / 16f + 0.003f, back = -0.5f - 0.003f;
        float x0 = -w / 2, x1 = w / 2;
        VertexConsumer vc = buffers.getBuffer(RenderType.entitySolid(tex != null ? tex : OFF));
        int l = tex != null ? FULL_BRIGHT : light;
        vertex(vc, m, n, x0, 0, front, 0, 1, l, 1);
        vertex(vc, m, n, x1, 0, front, 1, 1, l, 1);
        vertex(vc, m, n, x1, h, front, 1, 0, l, 1);
        vertex(vc, m, n, x0, h, front, 0, 0, l, 1);
        VertexConsumer bc = buffers.getBuffer(RenderType.entitySolid(OFF));
        vertex(bc, m, n, x0, h, back, 0, 0, light, -1);
        vertex(bc, m, n, x1, h, back, 1, 0, light, -1);
        vertex(bc, m, n, x1, 0, back, 1, 1, light, -1);
        vertex(bc, m, n, x0, 0, back, 0, 1, light, -1);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z,
                               float u, float v, int light, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, nz).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(VideoScreenBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
