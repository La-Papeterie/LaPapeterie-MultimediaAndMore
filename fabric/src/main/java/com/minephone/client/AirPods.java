package com.minephone.client;

import com.minephone.MinePhone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AirPods : mis automatiquement quand le téléphone joue du son (musique, vidéo, appel) sans enceinte Bluetooth.
 * L'état est envoyé au serveur pour que tout le monde les voie.
 */
public final class AirPods {
    private static final Set<UUID> WEARING = ConcurrentHashMap.newKeySet();
    private static boolean sent;
    private static int ticks;

    private AirPods() {}

    /** AirPods connectés en Bluetooth : le son du téléphone n'est entendu que par le joueur. */
    public static boolean listening() {
        return ClientBt.airpods;
    }

    /** Ancien comportement (AirPods mis automatiquement), gardé pour référence. */
    static boolean playing() {
        if (ClientBt.connected != null) return false;
        if (ClientPhone.callState.equals("active")) return true;
        for (var e : BackgroundMedia.all().values()) if (!e.paused) return true;
        if (Minecraft.getInstance().screen instanceof com.minephone.client.gui.PhoneScreen
                && com.minephone.client.gui.apps.BrowserApp.currentBrowser() != null) return true;
        return VideoCache.isPlaying();
    }

    public static void tick() {
        if (++ticks % 10 != 0 || Minecraft.getInstance().player == null) return;
        boolean on = listening();
        if (on == sent) return;
        sent = on;
        CompoundTag t = ClientPhone.action("airpods");
        t.putBoolean("on", on);
        com.minephone.network.Net.toServer(t);
    }

    public static void handle(CompoundTag t) {
        if (t.contains("all")) {
            WEARING.clear();
            for (Tag x : t.getList("all", Tag.TAG_STRING)) WEARING.add(UUID.fromString(x.getAsString()));
            return;
        }
        if (t.getBoolean("on")) WEARING.add(t.getUUID("p"));
        else WEARING.remove(t.getUUID("p"));
    }

    public static void reset() {
        WEARING.clear();
        sent = false;
    }

    private static final net.minecraft.resources.ResourceLocation TEX = new net.minecraft.resources.ResourceLocation(MinePhone.MODID, "textures/entity/airpods_worn.png");

    /** Pavé en pixels (1/16) : coordonnées de la tête, y vers le bas. */
    private static void box(PoseStack ps, com.mojang.blaze3d.vertex.VertexConsumer vc, int light,
                            float x0, float y0, float z0, float x1, float y1, float z1, int cu, int cv) {
        var m = ps.last().pose();
        var n = ps.last().normal();
        float s = 1 / 16f;
        x0 *= s; y0 *= s; z0 *= s; x1 *= s; y1 *= s; z1 *= s;
        float[][] f = {
                {x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0, 0, -1},
                {x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0, 0, 1},
                {x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1, 0, 0},
                {x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1, 0, 0},
                {x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0},
                {x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0}};
        int fi = 0;
        for (float[] q : f) {
            float u0 = (cu + fi % 4) * 0.25f + 0.004f, v0 = (cv + fi / 4) * 0.25f + 0.004f, u1 = u0 + 0.25f - 0.008f, v1 = v0 + 0.25f - 0.008f;
            float[] us = {u0, u1, u1, u0}, vs = {v0, v0, v1, v1};
            fi++;
            for (int i = 0; i < 4; i++)
                vc.vertex(m, q[i * 3], q[i * 3 + 1], q[i * 3 + 2]).color(255, 255, 255, 255).uv(us[i], vs[i])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, q[12], q[13], q[14]).endVertex();
        }
    }

    /** Couche de rendu : les écouteurs sur la tête du joueur. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float limb, float limbAmt,
                           float pt, float age, float yaw, float pitch) {
            if (p.isInvisible() || !(WEARING.contains(p.getUUID()) || ClientBt.trinketAirPods(p))) return;
            ps.pushPose();
            getParentModel().getHead().translateAndRotate(ps);
            // Taille réelle : petit embout dans l'oreille et courte tige, collés à la tête (ou à la couche externe
            // du skin si elle est affichée), en unités de pixel de la tête (1/16 bloc).
            var vc = buf.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(TEX));
            float skin = p.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.HAT) ? 4.5f : 4f;
            for (float side : new float[]{-1, 1}) {
                float a = side * 3.95f, b = side * (skin + 0.3f), c = side * skin, d = side * (skin + 0.25f);
                box(ps, vc, light, Math.min(a, b), -4.1f, -0.45f, Math.max(a, b), -3.2f, 0.45f, 0, 0);
                box(ps, vc, light, Math.min(c, d), -3.3f, -0.55f, Math.max(c, d), -1.8f, -0.15f, 0, 2);
            }
            ps.popPose();
        }
    }

    public static void init() {
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, r, helper, ctx) -> {
            if (r instanceof PlayerRenderer pr) helper.register(new Layer(pr));
        });
    }
}
