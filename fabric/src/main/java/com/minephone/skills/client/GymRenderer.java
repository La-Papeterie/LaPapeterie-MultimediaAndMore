package com.minephone.skills.client;

import com.minephone.skills.GymBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Parties animées : bande du tapis qui défile, sac de frappe qui se balance quand on le frappe. */
public class GymRenderer implements BlockEntityRenderer<GymBlock.Entity> {
    private static final ResourceLocation BELT = new ResourceLocation("multimedia", "textures/block/gym_belt.png"),
            BAG = new ResourceLocation("multimedia", "textures/block/gym_bag.png"),
            CHROME = new ResourceLocation("multimedia", "textures/block/gym_chrome.png"),
            PLASTIC = new ResourceLocation("multimedia", "textures/block/gym_plastic.png"),
            KNURL = new ResourceLocation("multimedia", "textures/block/gym_rubber.png"),
            ALU = new ResourceLocation("multimedia", "textures/block/gym_alu.png"),
            PLATE = new ResourceLocation("multimedia", "textures/block/gym_plate.png");

    public GymRenderer(BlockEntityRendererProvider.Context c) {}

    @Override
    public void render(GymBlock.Entity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (!(be.getBlockState().getBlock() instanceof GymBlock gb) || be.getLevel() == null) return;
        ClientSkills.Gym g = ClientSkills.at(be.getBlockPos());
        boolean used = g != null;
        float time = be.getLevel().getGameTime() + pt;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - be.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        if (gb.type.equals("treadmill")) {
            // vitesse de la bande = vitesse choisie par le joueur
            float sp = used ? g.shown : 0;
            float scroll = 0;
            if (used) { // défilement accumulé : la vitesse change sans à-coup
                float dt = time - g.beltT;
                if (dt < 0 || dt > 5) dt = 0;
                g.beltT = time;
                g.belt = (g.belt + dt * 0.12f * sp) % 1f;
                scroll = -g.belt; // la bande file vers l'arrière, sous les pieds
            }
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(BELT));
            Matrix4f m = pose.last().pose();
            Matrix3f n = pose.last().normal();
            float y = 4.3f / 16, x0 = 2.95f / 16, x1 = 13.05f / 16, z0 = -5.2f / 16, z1 = 21.2f / 16;
            v(vc, m, n, x0, y, z1, 0, scroll + 2, light, 0, 1, 0);
            v(vc, m, n, x1, y, z1, 1, scroll + 2, light, 0, 1, 0);
            v(vc, m, n, x1, y, z0, 1, scroll, light, 0, 1, 0);
            v(vc, m, n, x0, y, z0, 0, scroll, light, 0, 1, 0);
        } else if (gb.type.equals("bag")) {
            // chaque coup pousse le sac loin du joueur et le fait pivoter du côté du poing, puis oscillation amortie
            float swing = Mth.sin(time * 0.05f) * 0.6f, roll = 0;
            if (used && g.punchAt > 0) {
                float dt = (System.currentTimeMillis() - g.punchAt) / 50f - 1.6f;
                if (dt > 0 && dt < 90) {
                    float a = (float) Math.exp(-dt * 0.06f) * Mth.sin(dt * 0.3f);
                    swing -= 13f * a;
                    roll = (g.punchLeft ? -7f : 7f) * a;
                }
            }
            float pivot = 30f / 16;
            pose.translate(0.5, pivot, 0.5);
            pose.mulPose(Axis.XP.rotationDegrees(swing));
            pose.mulPose(Axis.ZP.rotationDegrees(roll));
            pose.translate(-0.5, -pivot, -0.5);
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(BAG));
            box(vc, pose, 4.5f, 11f, 4.5f, 11.5f, 27f, 11.5f, light); // sac, à hauteur de poitrine
            VertexConsumer pc = buf.getBuffer(RenderType.entityCutout(PLASTIC));
            bar(pc, pose, 4.3f, 26.6f, 4.3f, 11.7f, 27.6f, 11.7f, light); // capuchon du haut
            bar(pc, pose, 4.3f, 10.6f, 4.3f, 11.7f, 11.3f, 11.7f, light); // fond renforcé
            VertexConsumer ch = buf.getBuffer(RenderType.entityCutout(CHROME));
            bar(ch, pose, 7.3f, 28.6f, 7.3f, 8.7f, 29.2f, 8.7f, light); // anneau
            bar(ch, pose, 7.75f, 29.2f, 7.75f, 8.25f, 30f, 8.25f, light); // émerillon
            for (int i = 0; i < 4; i++) // 4 chaînes de l'anneau aux coins du sac
                segment(ch, pose, 8, 28.6f, 8, i < 2 ? 5f : 11f, 27.6f, i % 2 == 0 ? 5f : 11f, 0.25f, light);
        } else if (gb.type.equals("bench")) {
            // barre olympique chargée : sur les crochets au repos, dans les mains pendant la séance
            ClientSkills.Ended end = ClientSkills.endedAt(be.getBlockPos());
            float lift = 0, ext = 1; // lift 0 = crochets, 1 = au-dessus des épaules
            if (used) {
                float s = (System.currentTimeMillis() - g.since) / (float) GymInput.BENCH_SETUP;
                lift = GymAnim.ease((s - 0.62f) / 0.38f);
                ext = s < 1 ? 1 : GymAnim.ease(g.shown);
            } else if (end != null) lift = 1 - GymAnim.ease((System.currentTimeMillis() - end.at()) / 500f);
            // crochets : y 22.6, z 8 ; bras tendus : y 23, z 6 ; poitrine : y 14.5, z 6.5
            // crochets : y 22.6, z 9 ; bras tendus au-dessus des épaules : y 23.4, z 8 ; sur la poitrine : y 15.2
            float arc = Mth.sin(lift * Mth.PI) * 0.8f; // on soulève la barre au-dessus des crochets avant de la ramener
            float by = Mth.lerp(lift, 22.6f, Mth.lerp(ext, 15.2f, 23.4f)) + arc, bz = Mth.lerp(lift, 9f, 8f);
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(CHROME));
            float r = 0.45f;
            bar(vc, pose, -2f, by - r, bz - r, 18f, by + r, bz + r, light); // barre
            bar(vc, pose, -7f, by - 0.7f, bz - 0.7f, -2f, by + 0.7f, bz + 0.7f, light); // manchons
            bar(vc, pose, 18f, by - 0.7f, bz - 0.7f, 23f, by + 0.7f, bz + 0.7f, light);
            bar(vc, pose, -2.6f, by - 1f, bz - 1f, -2f, by + 1f, bz + 1f, light); // butées
            bar(vc, pose, 18f, by - 1f, bz - 1f, 18.6f, by + 1f, bz + 1f, light);
            VertexConsumer kn = buf.getBuffer(RenderType.entityCutout(KNURL));
            for (float x : new float[]{1.5f, 11f}) bar(kn, pose, x, by - r - 0.02f, bz - r - 0.02f, x + 3.5f, by + r + 0.02f, bz + r + 0.02f, light); // moletage
            VertexConsumer al = buf.getBuffer(RenderType.entityCutout(ALU));
            for (float x : new float[]{-6.6f, 21.6f}) bar(al, pose, x, by - 1.1f, bz - 1.1f, x + 0.8f, by + 1.1f, bz + 1.1f, light); // colliers
            VertexConsumer pl = buf.getBuffer(RenderType.entityCutout(PLATE));
            for (float x : new float[]{-4.4f, 18.6f}) bar(pl, pose, x, by - 4.8f, bz - 4.8f, x + 1.8f, by + 4.8f, bz + 4.8f, light); // 20 kg
            for (float x : new float[]{-5.7f, 20.4f}) bar(pl, pose, x, by - 3.4f, bz - 3.4f, x + 1.3f, by + 3.4f, bz + 3.4f, light); // 10 kg
        }
        pose.popPose();
    }

    private static void box(VertexConsumer vc, PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        float vh = Math.min(1, (y1 - y0) / 16); // texture : un tour du sac sur la largeur, la hauteur en V
        // nord, sud, ouest, est, dessus, dessous
        q(vc, m, n, d, b, c, a, b, c, a, e, c, d, e, c, 0, 0.25f, vh, light, 0, 0, -1);
        q(vc, m, n, a, b, f, d, b, f, d, e, f, a, e, f, 0.25f, 0.5f, vh, light, 0, 0, 1);
        q(vc, m, n, a, b, c, a, b, f, a, e, f, a, e, c, 0.5f, 0.75f, vh, light, -1, 0, 0);
        q(vc, m, n, d, b, f, d, b, c, d, e, c, d, e, f, 0.75f, 1f, vh, light, 1, 0, 0);
        q(vc, m, n, a, e, f, d, e, f, d, e, c, a, e, c, 0, 0.25f, 0.25f, light, 0, 1, 0);
        q(vc, m, n, a, b, c, d, b, c, d, b, f, a, b, f, 0, 0.25f, 0.25f, light, 0, -1, 0);
    }

    /** Pavé texturé plein (texture entière sur chaque face). */
    private static void bar(VertexConsumer vc, PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        q(vc, m, n, d, b, c, a, b, c, a, e, c, d, e, c, 0, 1, 1, light, 0, 0, -1);
        q(vc, m, n, a, b, f, d, b, f, d, e, f, a, e, f, 0, 1, 1, light, 0, 0, 1);
        q(vc, m, n, a, b, c, a, b, f, a, e, f, a, e, c, 0, 1, 1, light, -1, 0, 0);
        q(vc, m, n, d, b, f, d, b, c, d, e, c, d, e, f, 0, 1, 1, light, 1, 0, 0);
        q(vc, m, n, a, e, f, d, e, f, d, e, c, a, e, c, 0, 1, 1, light, 0, 1, 0);
        q(vc, m, n, a, b, c, d, b, c, d, b, f, a, b, f, 0, 1, 1, light, 0, -1, 0);
    }

    /** Tige fine d'un point à un autre (chaînes du sac). */
    private static void segment(VertexConsumer vc, PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, float t, int light) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        pose.pushPose();
        pose.translate(x0 / 16, y0 / 16, z0 / 16);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0, 1, 0, dx, dy, dz));
        bar(vc, pose, -t, 0, -t, t, len, t, light);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(GymBlock.Entity be) {
        return true;
    }

    private static void q(VertexConsumer vc, Matrix4f m, Matrix3f n, float x1, float y1, float z1, float x2, float y2, float z2,
                          float x3, float y3, float z3, float x4, float y4, float z4, float u0, float u1, float vh, int light, float nx, float ny, float nz) {
        v(vc, m, n, x1, y1, z1, u0, vh, light, nx, ny, nz);
        v(vc, m, n, x2, y2, z2, u1, vh, light, nx, ny, nz);
        v(vc, m, n, x3, y3, z3, u1, 0, light, nx, ny, nz);
        v(vc, m, n, x4, y4, z4, u0, 0, light, nx, ny, nz);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
