package com.cinematv.client;

import com.cinematv.block.ScreenBlock;
import com.cinematv.block.ScreenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Dessine l'image (navigateur ou écran noir) devant la dalle, à la taille choisie. */
public class ScreenRenderer implements BlockEntityRenderer<ScreenBlockEntity> {
    private static final ResourceLocation OFF = new ResourceLocation("minecraft", "textures/block/black_concrete.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    public ScreenRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(ScreenBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Direction facing = be.getBlockState().getValue(ScreenBlock.FACING);
        float w = be.getWidth();
        float h = be.getHeight();

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        // Repère local : l'image regarde vers +Z.
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        // Le contrôleur affiche son navigateur ; les autres, l'image diffusée.
        ResourceLocation tex = null;
        if (be.isPowered()) {
            if (!be.hasSource()) {
                tex = texture(be);
            } else if (be.getLevel() != null
                    && be.getLevel().getBlockEntity(be.sourceBooth) instanceof com.cinematv.block.ClubDeviceBlockEntity dj
                    && dj.kind() == com.cinematv.block.ClubDeviceBlock.Kind.DJ_BOOTH) {
                tex = texture(dj.decks[2]); // fenêtre VIDÉO (C) de la table
            }
        }
        float front = -0.5f + 2 / 16f + 0.003f, y0 = 0;
        com.cinematv.block.TvBlock tvb = be.getBlockState().getBlock() instanceof com.cinematv.block.TvBlock t ? t : null;
        if (tvb != null) { // vraie télé : image calée dans la dalle du modèle 3D
            w = tvb.screenW();
            h = tvb.screenH();
            y0 = tvb.screenY0();
            front = tvb.frontZ();
        }
        float x0 = -w / 2, x1 = w / 2;

        // Face avant
        VertexConsumer vc = buffers.getBuffer(RenderType.entitySolid(tex != null ? tex : OFF));
        int l = tex != null ? FULL_BRIGHT : light;
        vertex(vc, m, n, x0, y0, front, 0, 1, l, 1);
        vertex(vc, m, n, x1, y0, front, 1, 1, l, 1);
        vertex(vc, m, n, x1, y0 + h, front, 1, 0, l, 1);
        vertex(vc, m, n, x0, y0 + h, front, 0, 0, l, 1);
        if (tvb != null) { pose.popPose(); return; } // le modèle a son propre dos

        // Dos noir (pour les grands écrans vus de derrière)
        float back = -0.5f - 0.003f;
        VertexConsumer bc = buffers.getBuffer(RenderType.entitySolid(OFF));
        vertex(bc, m, n, x0, h, back, 0, 0, light, -1);
        vertex(bc, m, n, x1, h, back, 1, 0, light, -1);
        vertex(bc, m, n, x1, 0, back, 1, 1, light, -1);
        vertex(bc, m, n, x0, 0, back, 0, 1, light, -1);

        pose.popPose();
    }

    static ResourceLocation texture(com.cinematv.block.BrowserHost h) {
        BrowserManager.Entry e = BrowserManager.get().request(h);
        if (e != null) return e.texture;
        return BroadcastManager.get().getTexture(h.hostPos(), h.slot());
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z,
                               float u, float v, int light, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, nz).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(ScreenBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
