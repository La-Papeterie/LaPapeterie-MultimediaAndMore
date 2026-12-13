package com.cinematv.client;

import com.cinematv.block.StageLightBlock;
import com.cinematv.block.StageLightBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

import java.util.Map;

/**
 * Faisceau lumineux du projecteur. Tout est calculé côté client à partir de l'analyse audio
 * de l'écran le plus proche (≤ 32 blocs) : aucun paquet réseau, aucune mise à jour d'éclairage.
 */
public class StageLightRenderer implements BlockEntityRenderer<StageLightBlockEntity> {
    private static final int SEGMENTS = 12;
    private static final double LINK_RANGE = 48;

    public StageLightRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(StageLightBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!state.getValue(StageLightBlock.POWERED)) return;
        long now = System.currentTimeMillis();
        float target = audioLevel(be, state, now);
        boolean fixed = state.getValue(StageLightBlock.MODE) == StageLightBlock.Mode.STATIC;
        BrowserManager.Entry linked = be.linkedScreen == null ? null : com.cinematv.client.audio.AudioPlanner.analysis(be.linkedScreen);
        if (!fixed && (linked == null || now - linked.lastAudioMs > 500)) {
            be.smoothed = 0;
            return; // pas de son : faisceau éteint
        }

        // Montée instantanée, descente douce (indépendante des FPS).
        float dt = be.lastFrameMs == 0 ? 0.016f : Math.min((now - be.lastFrameMs) / 1000f, 0.1f);
        be.lastFrameMs = now;
        boolean bassMode = state.getValue(StageLightBlock.MODE) == StageLightBlock.Mode.BASS;
        float decay = (float) Math.exp(-dt / (bassMode ? 0.09 : 0.12));
        be.smoothed = Math.max(target, be.smoothed * decay);
        float intensity = 0.03f + 0.97f * be.smoothed;

        int rgb = color(state.getValue(StageLightBlock.COLOR), now);
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;

        boolean hanging = state.getValue(StageLightBlock.HANGING);
        float y0 = hanging ? 0.25f - 0.002f : 0.75f + 0.002f;
        float dir = hanging ? -1 : 1;
        float len = StageLightBlockEntity.BEAM_LENGTH * (0.6f + 0.4f * intensity);
        float r0 = 0.14f, r1 = 0.6f + 1.4f * intensity;
        // le faisceau s'arrête sur le premier bloc plein
        Fx.beginClip(be.getLevel(), be.getBlockPos(), pose.last().pose());
        float free = Fx.clip(pose, 0.5f, y0, 0.5f, 0, dir, 0, len);
        boolean beamHit = Fx.lastHit;
        Fx.endClip();
        r1 = r0 + (r1 - r0) * free / len;
        len = free;

        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());

        // Lentille qui s'illumine
        float s = 0.18f;
        Fx.disc(vc, m, 0.5f, y0, 0.5f, s, r, g, b, intensity, 0, 1, 0);

        // Cône du faisceau (alpha qui s'estompe vers le bout)
        float a0 = 0.5f * intensity;
        for (int i = 0; i < SEGMENTS; i++) {
            double t0 = Math.PI * 2 * i / SEGMENTS, t1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            float yb = y0, yt = y0 + dir * len;
            quad(vc, m,
                    0.5f + c0 * r0, yb, 0.5f + s0 * r0,
                    0.5f + c1 * r0, yb, 0.5f + s1 * r0,
                    0.5f + c1 * r1, yt, 0.5f + s1 * r1,
                    0.5f + c0 * r1, yt, 0.5f + s0 * r1,
                    r, g, b, a0, beamHit ? a0 * 0.4f : 0f);
        }
        if (beamHit) Fx.disc(vc, m, 0.5f, y0 + dir * (len - 0.02f), 0.5f, r1 * 1.3f, r, g, b, a0 * 0.7f, 0, 1, 0);
    }

    /** Valeur 0..1 selon le mode, ou 0 si aucun écran ne joue à proximité. */
    private static float audioLevel(StageLightBlockEntity be, BlockState state, long now) {
        if (state.getValue(StageLightBlock.MODE) == StageLightBlock.Mode.STATIC) return 1f;
        var level = be.getLevel();
        if (level == null) return 0;
        long gameTime = level.getGameTime();
        if (gameTime >= be.nextLinkCheck) {
            be.nextLinkCheck = gameTime + 40;
            be.linkedScreen = nearestScreen(be.getBlockPos());
        }
        if (be.linkedScreen == null) return 0;
        BrowserManager.Entry e = com.cinematv.client.audio.AudioPlanner.analysis(be.linkedScreen);
        if (e == null || now - e.lastAudioMs > 500) return 0;
        if (e.calm && state.getValue(StageLightBlock.MODE) != StageLightBlock.Mode.VOICE) return 0;
        if (state.getValue(StageLightBlock.MODE) == StageLightBlock.Mode.VOICE) return e.voice;
        if (state.getValue(StageLightBlock.MODE) == StageLightBlock.Mode.BASS) {
            return e.bass;
        }
        return now - e.lastBeatMs < 60 ? 1f : 0f; // flash, puis la décroissance du rendu fait le fondu
    }

    private static BlockPos nearestScreen(BlockPos from) {
        BlockPos best = null;
        double bestD = LINK_RANGE * LINK_RANGE;
        for (BlockPos p : com.cinematv.client.audio.AudioPlanner.activeSources()) {
            double d = p.distSqr(from);
            if (d <= bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private static int color(int id, long now) {
        if (id == StageLightBlock.RAINBOW) {
            return Mth.hsvToRgb((now % 6000) / 6000f, 1f, 1f);
        }
        return DyeColor.byId(id).getFireworkColor();
    }

    /** Quadrilatère dessiné des deux côtés (le faisceau se voit de partout). */
    private static void quad(VertexConsumer vc, Matrix4f m,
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

    @Override
    public boolean shouldRenderOffScreen(StageLightBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
