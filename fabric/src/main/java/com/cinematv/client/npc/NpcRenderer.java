package com.cinematv.client.npc;

import com.cinematv.entity.ClubNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;

/** Personnel de la boîte : modèle de joueur (bras fins pour les danseuses) et pose de danse. */
public class NpcRenderer extends LivingEntityRenderer<ClubNpc, PlayerModel<ClubNpc>> {
    private final PlayerModel<ClubNpc> wide, slim;

    public NpcRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        wide = model;
        slim = new Model(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(ClubNpc e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        model = e.role() == ClubNpc.DANCER ? slim : wide;
        super.render(e, yaw, pt, ps, buf, light);
    }

    /** Taille et carrure choisies dans l'éditeur PersoManager. */
    @Override
    protected void scale(ClubNpc e, PoseStack ps, float pt) {
        var l = e.look();
        if (l == null) return;
        float h = l.contains("height") ? l.getFloat("height") : 1f, w = l.contains("width") ? l.getFloat("width") : 1f;
        ps.scale(w * h, h, w * h);
    }

    @Override
    protected void setupRotations(ClubNpc e, PoseStack ps, float bob, float yaw, float pt) {
        super.setupRotations(e, ps, bob, yaw, pt);
        NpcAnim.body(e, ps, pt);
    }

    @Override
    protected boolean shouldShowName(ClubNpc e) {
        return e.hasCustomName() && e.isCustomNameVisible() && super.shouldShowName(e);
    }

    @Override
    public ResourceLocation getTextureLocation(ClubNpc e) {
        ResourceLocation gen = com.cinematv.compat.Perso.skin(e, e.role() == ClubNpc.DANCER);
        return gen != null ? gen : NpcSkins.texture(e.role(), e.outfit());
    }

    private static class Model extends PlayerModel<ClubNpc> {
        Model(net.minecraft.client.model.geom.ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(ClubNpc e, float limb, float limbAmount, float age, float headYaw, float headPitch) {
            super.setupAnim(e, limb, limbAmount, age, headYaw, headPitch);
            NpcAnim.pose(e, this, age - e.tickCount);
            hat.copyFrom(head);
            jacket.copyFrom(body);
            leftSleeve.copyFrom(leftArm);
            rightSleeve.copyFrom(rightArm);
            leftPants.copyFrom(leftLeg);
            rightPants.copyFrom(rightLeg);
        }
    }
}
