package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.StageLightBlock;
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
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Rendu de tous les appareils de club. Tout est calculé côté client à partir de l'analyse audio :
 * aucun paquet réseau, aucune mise à jour d'éclairage du monde.
 */
public class ClubDeviceRenderer implements BlockEntityRenderer<ClubDeviceBlockEntity> {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final ResourceLocation MIRROR = new ResourceLocation("minecraft", "textures/block/iron_block.png");
    private static final ResourceLocation CONE = new ResourceLocation("multimedia", "textures/block/speaker_cone.png");
    private static final ResourceLocation TWEETER = new ResourceLocation("multimedia", "textures/block/speaker_tweeter.png");
    private static final ResourceLocation VINYL = new ResourceLocation("minecraft", "textures/item/music_disc_13.png");
    private static final ResourceLocation GRILLE = new ResourceLocation("multimedia", "textures/block/metal_grille.png");
    private static final ResourceLocation CABINET = new ResourceLocation("multimedia", "textures/block/cabinet.png");
    private static final ResourceLocation RIGGING = new ResourceLocation("multimedia", "textures/block/device_metal.png");

    /** Inclinaison cumulée (degrés) de chaque module du line array : courbe en J. */
    private static final float[] ARRAY_TILT = {2, 6, 13, 24};

    /** Directions fixes des rayons de la boule à facettes (spirale régulière, surtout vers le bas). */
    private static final float[][] BALL_RAYS = new float[28][];

    static {
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < BALL_RAYS.length; i++) {
            double y = -0.15 - 0.8 * i / (BALL_RAYS.length - 1);
            double r = Math.sqrt(1 - y * y);
            double th = golden * i;
            BALL_RAYS[i] = new float[]{(float) (Math.cos(th) * r), (float) y, (float) (Math.sin(th) * r)};
        }
    }

    public ClubDeviceRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(ClubDeviceBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        shelfItems(be, pose, buffers, light);
        Fx.beginClip(be.getLevel(), be.getBlockPos(), pose.last().pose());
        try {
            renderDevice(be, pose, buffers, light);
        } finally {
            Fx.endClip();
        }
    }

    /** Bouteilles et verres rangés sur les étagères du bar (5 en haut, 5 en bas). */
    private static void shelfItems(ClubDeviceBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockState st = be.getBlockState();
        if (!(st.getBlock() instanceof ClubDeviceBlock b)
                || (b.kind != ClubDeviceBlock.Kind.BAR_SHELF && b.kind != ClubDeviceBlock.Kind.GLASS_SHELF)) return;
        float px = 1 / 16f;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - st.getValue(ClubDeviceBlock.FACING).toYRot()));
        for (int i = 0; i < 10; i++) {
            var it = be.shelf[i];
            if (it.isEmpty()) continue;
            float x = com.cinematv.drink.Shelf.COLS[i % 5] * px - 0.5f, y = com.cinematv.drink.Shelf.ROWS[i / 5] * px,
                    z = com.cinematv.drink.Shelf.DEPTH * px - 0.5f;
            if (it.getItem() instanceof com.cinematv.drink.GlassItem)
            {
                pose.pushPose();
                pose.translate(0, y, 0);
                if (com.cinematv.drink.GlassItem.isFlute(it)) com.cinematv.client.drink.GlassRenderer.flute(pose, buffers, x, z, com.cinematv.drink.GlassItem.contents(it), light);
                else com.cinematv.client.drink.GlassRenderer.glass(pose, buffers, x, z, com.cinematv.drink.GlassItem.contents(it), light);
                pose.popPose();
            }
            else com.cinematv.client.drink.GlassRenderer.standing(pose, buffers, it, x, y, z, 0.42f, light, be.getLevel());
        }
        pose.popPose();
    }

    private void renderDevice(ClubDeviceBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockState st = be.getBlockState();
        if (!(st.getBlock() instanceof ClubDeviceBlock block)) return;
        long now = System.currentTimeMillis();
        StageLightBlock.Mode mode = st.getValue(ClubDeviceBlock.MODE);
        boolean on = st.getValue(ClubDeviceBlock.POWERED);
        BrowserManager.Entry e = on ? AudioLink.forMode(be, mode) : null;
        mode = AudioLink.effective(mode); // Voix = comme Basses, sur la voix
        if (!on && !block.kind.isSpeaker() && block.kind != ClubDeviceBlock.Kind.DJ_BOOTH
                && block.kind != ClubDeviceBlock.Kind.MOVING_HEAD && block.kind != ClubDeviceBlock.Kind.CAMERA) return;
        int colorId = st.getValue(ClubDeviceBlock.COLOR);
        boolean hanging = st.getValue(ClubDeviceBlock.HANGING);

        // Zone de diffusion d'une enceinte : pendant son réglage, ou quand on tient l'outil son
        if (block.kind.isSpeaker() && SoundZones.visible(be.getBlockPos())) {
            soundZone(buffers.getBuffer(ModRenderTypes.glow()), pose.last().pose(), be);
        }

        switch (block.kind) {
            case MOVING_HEAD -> movingHead(be, e, mode, colorId, hanging, now, pose, buffers, light);
            case LASER -> laser(be, e, mode, colorId, hanging, st.getValue(ClubDeviceBlock.FACING), now, pose, buffers);
            case STROBE -> strobe(be, e, mode, colorId, hanging, now, pose, buffers);
            case DISCO_BALL -> discoBall(be, e, mode, colorId, now, pose, buffers, light);
            case LED_FLOOR -> ledFloor(be, e, mode, colorId, now, pose, buffers);
            case SPEAKER -> speaker(be, e, mode, colorId, st.getValue(ClubDeviceBlock.FACING), now, pose, buffers, light);
            case LINE_ARRAY, STAGE_MONITOR -> {
                if (block.kind == ClubDeviceBlock.Kind.LINE_ARRAY) {
                    lineArray(st.getValue(ClubDeviceBlock.FACING), pose, buffers, light);
                }
            }
            case DJ_BOOTH -> djBooth(be, e, colorId, st.getValue(ClubDeviceBlock.FACING), now, pose, buffers, light);
            case MONITOR -> monitorScreen(be, on, st.getValue(ClubDeviceBlock.FACING), pose, buffers);
            case CAMERA -> camera(be, on, st.getValue(ClubDeviceBlock.FACING), hanging, now, pose, buffers, light);
            case BAR_COUNTER, BAR_SHELF, GLASS_SHELF, NEON_SIGN, NEON_LOGO, NEON_TUBE -> {
                barLights(be, block.kind, e, mode, colorId, st.getValue(ClubDeviceBlock.FACING), now, pose, buffers);
                // Lumière colorée projetée autour des néons d'éclairage (mode Fixe uniquement, pour les performances)
                if (block.kind == ClubDeviceBlock.Kind.NEON_TUBE && mode == StageLightBlock.Mode.STATIC) {
                    neonGlow(be, colorId, hanging, st.getValue(ClubDeviceBlock.FACING), now, pose, buffers);
                }
            }
            case FLAME_MACHINE -> ClubFxRenderer.flame(be, now, pose, buffers);
            case UV_CANNON -> ClubFxRenderer.uvCannon(be, e, mode, hanging, st.getValue(ClubDeviceBlock.FACING), now, pose, buffers);
            case DERBY_LIGHT -> ClubFxRenderer.derby(be, e, mode, hanging, now, pose, buffers);
            case CEILING_LASER -> ClubFxRenderer.ceilingLaser(be, e, mode, colorId, hanging, now, pose, buffers);
            default -> {}
        }
    }

    // ---------------------------------------------------------------- Synchro

    /** 0 si l'appareil est synchronisé ; sinon une valeur propre à sa position (même tempo, mouvements décalés). */
    private static int offset(ClubDeviceBlockEntity be) {
        if (be.getBlockState().getValue(ClubDeviceBlock.SYNC)) return 0;
        long h = be.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        return (int) (h >>> 40) & 0xFFFFFF;
    }

    // ---------------------------------------------------------------- Lyre (moving head)

    private static final int HEAD_PROGRAMS = 9;

    private void movingHead(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                            boolean hanging, long now, PoseStack pose, MultiBufferSource buffers, int light) {
        float dt = AudioLink.frameDt(be, now);
        float i = AudioLink.smooth(be, AudioLink.target(e, mode, now), now, mode == StageLightBlock.Mode.BASS ? 0.1 : 0.25);
        float up = hanging ? -1 : 1;
        float tx = 0, ty = up, tz = 0; // au repos : tête droite
        int beats = 0, off = offset(be);
        if (e == null) {
            be.smoothed = 0;
        } else {
            beats = e.beats;
            double t = now / 1000.0 + (off % 997) * 0.37;
            // Un programme différent toutes les 16 mesures ; décalé par appareil si non synchronisé.
            int program = (beats / 16 + off % HEAD_PROGRAMS) % HEAD_PROGRAMS;
            double pan, tilt; // tilt = angle depuis la verticale, en degrés
            switch (program) {
                case 0 -> { pan = t * 1.2; tilt = 35; }                                                         // cercle
                case 1 -> { pan = Math.sin(t * 0.9) * Math.toRadians(70); tilt = 35 + 20 * Math.sin(t * 1.8); } // huit
                case 2 -> { pan = Math.sin(t * 0.6) * Math.toRadians(90); tilt = 50; }                          // balayage
                case 3 -> { pan = (beats % 4) * Math.PI / 2; tilt = 15 + 40 * Math.abs(Math.sin(t * 1.5)); }    // vague
                case 4 -> { pan = beats * Math.toRadians(67); tilt = 20 + (beats * 37 % 40); }                   // saut à chaque temps
                case 5 -> { pan = t * 2.5; tilt = 30 + 25 * Math.sin(t * 3.1); }                                // ballyhoo
                case 6 -> { pan = t * 1.5; tilt = 10 + 45 * (0.5 + 0.5 * Math.sin(t * 0.4)); }                 // spirale
                case 7 -> { pan = (beats % 2 == 0 ? 1 : -1) * Math.toRadians(50); tilt = 40; }                  // pendule sur le temps
                default -> { pan = t * 0.8; tilt = 30 + 20 * Math.sin(t * 3); }                                 // fleur
            }
            if (off != 0) pan += Math.toRadians(off % 360);
            double tr = Math.toRadians(tilt);
            tx = (float) (Math.sin(tr) * Math.cos(pan));
            ty = (float) Math.cos(tr) * up;
            tz = (float) (Math.sin(tr) * Math.sin(pan));
        }
        // Transition douce vers la direction visée (pas de saut entre deux programmes)
        float k = Math.min(1f, dt * 6f);
        if (be.dirX == 0 && be.dirY == 0 && be.dirZ == 0) { be.dirX = tx; be.dirY = ty; be.dirZ = tz; }
        be.dirX += (tx - be.dirX) * k;
        be.dirY += (ty - be.dirY) * k;
        be.dirZ += (tz - be.dirZ) * k;
        float len = (float) Math.sqrt(be.dirX * be.dirX + be.dirY * be.dirY + be.dirZ * be.dirZ);
        float nx = be.dirX / len, ny = be.dirY / len, nz = be.dirZ / len;

        float pivotY = hanging ? 0.42f : 0.58f;
        drawMovingHead(pose, buffers, light, hanging, pivotY, nx, ny, nz);
        if (e == null) return; // pas de son ou éteint : tête visible, faisceau éteint

        int rgb = AudioLink.color(colorId, now, beats * 0.13f + (off % 100) / 100f);
        float a = 0.08f + 0.92f * i;
        float ox = 0.5f + nx * 0.215f, oy = pivotY + ny * 0.215f, oz = 0.5f + nz * 0.215f;
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Fx.glow(vc, pose.last().pose(), ox, oy, oz, 0.1f, rgb, a);
        Fx.cone(vc, pose, ox, oy, oz, nx, ny, nz, 18, 0.1f, 0.9f, rgb, 0.55f * a, 12);
        // lentille allumée
        pose.pushPose();
        pose.translate(0.5, pivotY, 0.5);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0, 1, 0, nx, ny, nz));
        Matrix4f m = pose.last().pose();
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        for (int q = 0; q < 16; q++) {
            double a0 = Math.PI * 2 * q / 16, a1 = Math.PI * 2 * (q + 1) / 16;
            float lr = 0.13f, y = 0.204f;
            Fx.quad(vc, m, 0, y, 0, 0, y, 0, (float) Math.cos(a1) * lr, y, (float) Math.sin(a1) * lr,
                    (float) Math.cos(a0) * lr, y, (float) Math.sin(a0) * lr, r, g, b, Math.min(1f, a * 1.2f), 0.6f * a);
        }
        pose.popPose();
    }

    /**
     * Lyre : bras en U qui pivote (pan) et tête qui bascule (tilt) pour viser la direction n.
     * Le socle fixe est dans le modèle du bloc.
     */
    private static void drawMovingHead(PoseStack pose, MultiBufferSource buffers, int light, boolean hanging,
                                       float pivotY, float nx, float ny, float nz) {
        VertexConsumer cab = buffers.getBuffer(RenderType.entitySolid(CABINET));
        VertexConsumer rig = buffers.getBuffer(RenderType.entitySolid(RIGGING));
        float hx = nx, hz = nz;
        if (hx * hx + hz * hz < 1e-4f) { hx = 0; hz = 1; }
        // Bras (tourne autour de l'axe vertical)
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0, 0, 1, hx, 0, hz));
        float baseY = hanging ? 0.75f : 0.25f, s = hanging ? -1 : 1;
        float plateA = baseY, plateB = baseY + s * 0.05f;
        box(pose, rig, rig, -0.16f, Math.min(plateA, plateB), -0.16f, 0.16f, Math.max(plateA, plateB), 0.16f, light); // plateau tournant
        float armA = baseY + s * 0.03f, armB = pivotY + s * 0.07f;
        float lo = Math.min(armA, armB), hi = Math.max(armA, armB);
        box(pose, cab, cab, -0.31f, lo, -0.07f, -0.24f, hi, 0.07f, light);   // bras gauche
        box(pose, cab, cab, 0.24f, lo, -0.07f, 0.31f, hi, 0.07f, light);     // bras droit
        float yokeA = baseY + s * 0.03f, yokeB = baseY + s * 0.09f;
        box(pose, cab, cab, -0.31f, Math.min(yokeA, yokeB), -0.07f, 0.31f, Math.max(yokeA, yokeB), 0.07f, light); // traverse du U
        pose.popPose();
        // Tête (bascule vers la direction visée)
        pose.pushPose();
        pose.translate(0.5, pivotY, 0.5);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0, 1, 0, nx, ny, nz));
        box(pose, cab, cab, -0.2f, -0.17f, -0.17f, 0.2f, 0.17f, 0.17f, light);   // corps de la tête
        box(pose, cab, cab, -0.16f, 0.17f, -0.16f, 0.16f, 0.2f, 0.16f, light);   // collerette de la lentille
        box(pose, rig, rig, -0.24f, -0.04f, -0.04f, -0.2f, 0.04f, 0.04f, light); // axes de rotation
        box(pose, rig, rig, 0.2f, -0.04f, -0.04f, 0.24f, 0.04f, 0.04f, light);
        pose.popPose();
    }

    // ---------------------------------------------------------------- Laser

    private void laser(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                       boolean hanging, Direction facing, long now, PoseStack pose, MultiBufferSource buffers) {
        if (ClubFxRenderer.programmed(be, e, mode, colorId, hanging, facing, now, pose, buffers, false)) return;
        float i = AudioLink.smooth(be, AudioLink.target(e, mode, now), now, mode == StageLightBlock.Mode.BASS ? 0.08 : 0.18);
        if (e == null || i < 0.01f) return; // pas de son : laser éteint
        int off = offset(be);
        int beats = e.beats;
        double t = now + (off % 997) * 370.0;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        float oy = hanging ? 1 - 3 / 16f : 3 / 16f;
        int pattern = (beats / 8 + off % 7) % 7; // change de motif toutes les 8 mesures
        int n = 9;
        double sweep = Math.sin(t / 700.0) * Math.toRadians(25);
        double pitch = Math.toRadians(hanging ? -12 : 6) + Math.sin(t / 1300.0) * Math.toRadians(8);
        for (int k = 0; k < n; k++) {
            double f = (k - (n - 1) / 2.0) / ((n - 1) / 2.0); // -1..1
            double yaw, p = pitch;
            float am = 1f; // intensité propre à ce rayon
            switch (pattern) {
                case 0 -> yaw = f * Math.toRadians(35) + sweep;                                                 // éventail
                case 1 -> { yaw = Math.sin(t / 400.0 + k) * Math.toRadians(40); p += f * Math.toRadians(10); } // ballet
                case 2 -> { double a = k * Math.PI * 2 / n + t / 900.0;                                       // tunnel
                    yaw = Math.cos(a) * Math.toRadians(14); p += Math.sin(a) * Math.toRadians(14); }
                case 3 -> { yaw = f * Math.toRadians(30) * Math.sin(t / 500.0);                                // ciseaux
                    p += Math.cos(t / 500.0 + f * 2) * Math.toRadians(10); }
                case 4 -> { double a = k * Math.PI * 2 / n + t / 300.0;                                       // étoile
                    double rad = Math.toRadians(10 + 22 * Math.abs(Math.sin(t / 600.0)));
                    yaw = Math.cos(a) * rad; p += Math.sin(a) * rad; }
                case 5 -> { yaw = f * Math.toRadians(35);                                                      // vague
                    p += Math.sin(t / 250.0 + f * 3) * Math.toRadians(12); }
                default -> { yaw = f * Math.toRadians(35) + sweep * 0.5;                                       // chenillard
                    am = k == (int) (t / 90.0) % n ? 1f : 0.12f; }
            }
            float dx = (float) (Math.sin(yaw) * Math.cos(p));
            float dy = (float) Math.sin(p);
            float dz = (float) (Math.cos(yaw) * Math.cos(p));
            int rgb = AudioLink.color(colorId, now, (float) k / n + beats * 0.07f);
            Fx.ray(vc, pose, 0, oy, 5 / 16f, dx, dy, dz, 28, 0.012f, rgb, 0.85f * i * am);
        }
        Fx.glow(vc, pose.last().pose(), 0, oy, 5 / 16f, 0.06f, AudioLink.color(colorId, now, 0), i);
        pose.popPose();
    }

    // ---------------------------------------------------------------- Stroboscope

    private void strobe(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                        boolean hanging, long now, PoseStack pose, MultiBufferSource buffers) {
        float target;
        if (DjFx.strobeOn(be.getBlockPos())) {
            target = (now / 45) % 2 == 0 ? 1f : 0f; // strobo allumé depuis la table DJ (jusqu'au prochain clic)
            be.smoothed = 0;
        } else if (e == null) {
            target = 0;
        } else if (AudioLink.fast(e) && now - e.lastBeatMs < e.beatIntervalMs * 1.3f
                && (mode != StageLightBlock.Mode.BASS || e.bass > 0.5f)) {
            target = (now / 35) % 2 == 0 ? 1f : 0f; // rythme très rapide : le strobo crépite
            be.smoothed = 0;
        } else if (mode == StageLightBlock.Mode.BASS) {
            target = e.bass > 0.8f ? 1f : 0f;
        } else {
            // Non synchronisé : les strobos se répondent (un temps sur deux selon l'appareil).
            int off = offset(be);
            boolean mine = off == 0 || ((e.beats + off) & 1) == 0;
            target = mine ? AudioLink.target(e, mode, now) : 0f;
        }
        float i = AudioLink.smooth(be, target, now, 0.035);
        if (i < 0.01f) return;
        int rgb = AudioLink.color(colorId, now, 0);
        float cy = hanging ? 12 / 16f : 4 / 16f;
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        Fx.glow(vc, m, 0.5f, cy, 0.5f, 0.55f, rgb, i);
        Fx.glow(vc, m, 0.5f, cy, 0.5f, 2.2f, rgb, 0.25f * i);
    }

    // ---------------------------------------------------------------- Boule à facettes

    private void discoBall(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                           long now, PoseStack pose, MultiBufferSource buffers, int light) {
        float dt = AudioLink.frameDt(be, now);
        float i = AudioLink.smooth(be, AudioLink.target(e, mode, now), now, mode == StageLightBlock.Mode.BASS ? 0.12 : 0.3);
        be.spin += dt * (e != null ? 0.6f + 0.6f * i : 0.25f);
        float cy = 0.42f, radius = 0.3f;

        // La boule (facettes texturées), qui tourne
        pose.pushPose();
        pose.translate(0.5, cy, 0.5);
        pose.mulPose(Axis.YP.rotation(be.spin));
        VertexConsumer solid = buffers.getBuffer(RenderType.entitySolid(MIRROR));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int lat = 6, lon = 12;
        int ballLight = e != null ? FULL_BRIGHT : light;
        for (int a = 0; a < lat; a++) {
            double t0 = Math.PI * a / lat - Math.PI / 2, t1 = Math.PI * (a + 1) / lat - Math.PI / 2;
            for (int b = 0; b < lon; b++) {
                double p0 = Math.PI * 2 * b / lon, p1 = Math.PI * 2 * (b + 1) / lon;
                float[] v0 = sph(t0, p0, radius), v1 = sph(t0, p1, radius), v2 = sph(t1, p1, radius), v3 = sph(t1, p0, radius);
                float[] nm = sph((t0 + t1) / 2, (p0 + p1) / 2, 1);
                // u/v décalés par facette : chaque carreau a un reflet différent
                float u = (a * 3 + b * 5) % 4 / 4f, v = (a * 5 + b * 3) % 4 / 4f;
                solidVertex(solid, m, n, v0, nm, u, v, ballLight);
                solidVertex(solid, m, n, v3, nm, u, v + 0.25f, ballLight);
                solidVertex(solid, m, n, v2, nm, u + 0.25f, v + 0.25f, ballLight);
                solidVertex(solid, m, n, v1, nm, u + 0.25f, v, ballLight);
            }
        }

        // Les rayons reflétés
        if (e != null) {
            VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
            for (int k = 0; k < BALL_RAYS.length; k++) {
                float[] d = BALL_RAYS[k];
                int rgb = colorId == StageLightBlock.RAINBOW ? AudioLink.color(colorId, now, k / (float) BALL_RAYS.length)
                        : AudioLink.color(colorId, now, 0);
                float flick = 0.6f + 0.4f * (float) Math.sin(now / 150.0 + k * 1.7);
                Fx.ray(vc, pose, d[0] * radius, d[1] * radius, d[2] * radius, d[0], d[1], d[2], 10, 0.02f, rgb,
                        (0.12f + 0.4f * i) * flick);
            }
        }
        pose.popPose();
    }

    private static float[] sph(double lat, double lon, float r) {
        return new float[]{(float) (Math.cos(lat) * Math.cos(lon) * r), (float) (Math.sin(lat) * r),
                (float) (Math.cos(lat) * Math.sin(lon) * r)};
    }

    private static void solidVertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float[] p, float[] nm,
                                    float u, float v, int light) {
        vc.vertex(m, p[0], p[1], p[2]).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nm[0], nm[1], nm[2]).endVertex();
    }

    // ---------------------------------------------------------------- Dalle LED

    private void ledFloor(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                          long now, PoseStack pose, MultiBufferSource buffers) {
        var p = be.getBlockPos();
        int beats = e != null ? e.beats : 0;
        float level;
        if (e == null) {
            return; // pas de son : dalle éteinte
        } else if (mode == StageLightBlock.Mode.BASS) {
            // Vague qui traverse la piste, amplifiée par les basses
            float wave = 0.5f + 0.5f * (float) Math.sin(now / 250.0 - (p.getX() + p.getZ()) * 0.8);
            level = AudioLink.smooth(be, e.bass, now, 0.1) * (0.35f + 0.65f * wave);
        } else {
            // Damier qui s'inverse à chaque temps
            boolean on = ((p.getX() + p.getZ() + beats) & 1) == 0;
            level = on ? 0.25f + 0.75f * AudioLink.smooth(be, AudioLink.target(e, mode, now), now, 0.3) : 0.08f;
        }
        int rgb = colorId == StageLightBlock.RAINBOW
                ? AudioLink.color(colorId, now, ((p.getX() * 7 + p.getZ() * 3 + beats) % 12) / 12f)
                : AudioLink.color(colorId, now, 0);
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float y = 1.002f, in = 0.06f;
        // lueur centrée qui s'éteint vers les bords (pas d'aplat)
        float c = 0.45f * level, h = 0.5f;
        Fx.quad(vc, m, in, y, in, 1 - in, y, in, h, y, h, h, y, h, r, g, b, 0f, c);
        Fx.quad(vc, m, 1 - in, y, in, 1 - in, y, 1 - in, h, y, h, h, y, h, r, g, b, 0f, c);
        Fx.quad(vc, m, 1 - in, y, 1 - in, in, y, 1 - in, h, y, h, h, y, h, r, g, b, 0f, c);
        Fx.quad(vc, m, in, y, 1 - in, in, y, in, h, y, h, h, y, h, r, g, b, 0f, c);
    }

    // ---------------------------------------------------------------- Enceinte

    private void speaker(ClubDeviceBlockEntity be, BrowserManager.Entry e, StageLightBlock.Mode mode, int colorId,
                         Direction facing, long now, PoseStack pose, MultiBufferSource buffers, int light) {
        float bass = AudioLink.smooth(be, e != null ? e.bass : 0, now, 0.06);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        VertexConsumer vc = buffers.getBuffer(RenderType.entitySolid(CONE));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float front = 6 / 16f + 0.004f;
        float wy = 0.4f, wr = 0.26f, ty = 0.82f, tr = 0.085f;
        disc(vc, m, n, 0, wy, front + 0.010f + bass * 0.025f, wr, 24, light); // boomer qui pousse sur les basses (toujours devant la façade)
        disc(buffers.getBuffer(RenderType.entitySolid(TWEETER)), m, n, 0, ty, front + 0.010f, tr, 16, light); // tweeter (texture à part)


        // Anneaux LED autour des haut-parleurs
        if (e != null) {
            VertexConsumer glow = buffers.getBuffer(ModRenderTypes.glow());
            int beats = e.beats;
            float beatFlash = (float) Math.exp(-(now - e.lastBeatMs) / 200.0);
            ledRing(glow, m, wy, wr + 0.015f, wr + 0.055f, front + 0.003f, 28, colorId, mode, bass, beatFlash, beats, now, 0f);
            ledRing(glow, m, ty, tr + 0.012f, tr + 0.035f, front + 0.003f, 16, colorId, mode, bass, beatFlash, beats, now, 0.5f);
        }
        pose.popPose();
    }

    /**
     * Anneau de LED. Mode Basses : tout l'anneau s'allume avec les basses.
     * Mode Rythme : une "comète" fait le tour et l'anneau flashe sur chaque temps.
     */
    private static void ledRing(VertexConsumer vc, Matrix4f m, float cy, float r0, float r1, float z, int seg,
                                int colorId, StageLightBlock.Mode mode, float bass, float beatFlash, int beats,
                                long now, float hueOffset) {
        double head = (now / 600.0 + beats * 0.25) % 1.0; // position de la comète (0..1)
        for (int k = 0; k < seg; k++) {
            double a0 = Math.PI * 2 * k / seg + 0.02, a1 = Math.PI * 2 * (k + 1) / seg - 0.02; // petits espaces = LED séparées
            float level;
            if (mode != StageLightBlock.Mode.BEAT) {
                level = 0.12f + 0.88f * bass;
            } else {
                double d = ((double) k / seg - head + 1) % 1.0; // distance derrière la comète
                level = Math.max(0.15f + 0.85f * beatFlash * 0.6f, (float) Math.max(0, 1 - d * 4));
            }
            int rgb = AudioLink.color(colorId, now, colorId == StageLightBlock.RAINBOW ? (float) k / seg + hueOffset : 0);
            float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            Fx.quad(vc, m, c0 * r0, cy + s0 * r0, z, c1 * r0, cy + s1 * r0, z,
                    c1 * r1, cy + s1 * r1, z, c0 * r1, cy + s0 * r1, z, r, g, b, 0.6f * level, 0.6f * level);
        }
    }

    /**
     * Zone de diffusion d'une enceinte (boîte alignée sur le monde, relative au bloc) : sol coloré, arêtes
     * verticales jusqu'à la hauteur de la zone, et cadre pâle à la limite du fondu.
     */
    private static void soundZone(VertexConsumer vc, Matrix4f m, ClubDeviceBlockEntity be) {
        float x0 = -be.zWest, x1 = 1 + be.zEast, z0 = -be.zNorth, z1 = 1 + be.zSouth;
        float yb = -be.zDown + 0.03f, yt = 1 + be.zUp;
        float y = 0.03f;
        // sol de la zone
        Fx.quad(vc, m, x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1, 0.2f, 0.75f, 1f, 0.16f, 0.16f);
        rectOutline(vc, m, x0, z0, x1, z1, y + 0.01f, 0.09f, 0.3f, 0.9f, 1f, 0.9f);
        rectOutline(vc, m, x0, z0, x1, z1, yt, 0.06f, 0.3f, 0.9f, 1f, 0.6f);
        if (be.zDown > 0) rectOutline(vc, m, x0, z0, x1, z1, yb, 0.06f, 0.3f, 0.9f, 1f, 0.5f);
        // arêtes verticales
        float[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
        for (float[] c : corners) {
            float w = 0.05f;
            Fx.quad(vc, m, c[0] - w, yb, c[1], c[0] + w, yb, c[1], c[0] + w, yt, c[1], c[0] - w, yt, c[1], 0.3f, 0.9f, 1f, 0.7f, 0.25f);
            Fx.quad(vc, m, c[0], yb, c[1] - w, c[0], yb, c[1] + w, c[0], yt, c[1] + w, c[0], yt, c[1] - w, 0.3f, 0.9f, 1f, 0.7f, 0.25f);
        }
        // fondu : bande dégradée autour du sol
        float f = be.fadeDist;
        if (f > 0) {
            float fa = 0.16f;
            Fx.quad(vc, m, x0, y, z0, x1, y, z0, x1 + f, y, z0 - f, x0 - f, y, z0 - f, 0.2f, 0.75f, 1f, fa, 0f);
            Fx.quad(vc, m, x1, y, z1, x0, y, z1, x0 - f, y, z1 + f, x1 + f, y, z1 + f, 0.2f, 0.75f, 1f, fa, 0f);
            Fx.quad(vc, m, x0, y, z1, x0, y, z0, x0 - f, y, z0 - f, x0 - f, y, z1 + f, 0.2f, 0.75f, 1f, fa, 0f);
            Fx.quad(vc, m, x1, y, z0, x1, y, z1, x1 + f, y, z1 + f, x1 + f, y, z0 - f, 0.2f, 0.75f, 1f, fa, 0f);
            rectOutline(vc, m, x0 - f, z0 - f, x1 + f, z1 + f, y + 0.01f, 0.05f, 0.3f, 0.9f, 1f, 0.3f);
        }
    }

    private static void rectOutline(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float y,
                                    float w, float r, float g, float b, float a) {
        Fx.quad(vc, m, x0 - w, y, z0 - w, x1 + w, y, z0 - w, x1 + w, y, z0 + w, x0 - w, y, z0 + w, r, g, b, a, a);
        Fx.quad(vc, m, x0 - w, y, z1 - w, x1 + w, y, z1 - w, x1 + w, y, z1 + w, x0 - w, y, z1 + w, r, g, b, a, a);
        Fx.quad(vc, m, x0 - w, y, z0 + w, x0 + w, y, z0 + w, x0 + w, y, z1 - w, x0 - w, y, z1 - w, r, g, b, a, a);
        Fx.quad(vc, m, x1 - w, y, z0 + w, x1 + w, y, z0 + w, x1 + w, y, z1 - w, x1 - w, y, z1 - w, r, g, b, a, a);
    }

    /**
     * Colonne de 4 modules suspendue sous le cadre d'accroche (le bloc lui-même).
     * Chaque module pivote sur le bord avant-bas du précédent : la courbe en J se forme vers l'arrière.
     */
    private static void lineArray(Direction facing, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer grille = buffers.getBuffer(RenderType.entitySolid(GRILLE));
        VertexConsumer cab = buffers.getBuffer(RenderType.entitySolid(CABINET));
        VertexConsumer rig = buffers.getBuffer(RenderType.entitySolid(RIGGING));
        float hw = 7 / 16f, h = 0.3f, depth = 0.72f;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0, 14 / 16f, 6 / 16f); // charnière : avant du cadre d'accroche
        float prev = 0;
        for (int i = 0; i < ARRAY_TILT.length; i++) {
            float tilt = ARRAY_TILT[i];
            pose.mulPose(Axis.XP.rotationDegrees(tilt - prev));
            prev = tilt;
            // caisson (grille en façade)
            box(pose, grille, cab, -hw, -h, -depth, hw, -0.01f, 0, light);
            // Plaques d'accroche latérales : décollées du caisson et décalées d'un module à l'autre,
            // sinon leurs faces se superposent et clignotent (z-fighting).
            float gap = 0.004f + (i % 2) * 0.006f, t = 0.035f;
            box(pose, rig, rig, -hw - gap - t, -h - 0.03f, -depth + 0.05f, -hw - gap, 0.03f, -depth + 0.25f, light);
            box(pose, rig, rig, hw + gap, -h - 0.03f, -depth + 0.05f, hw + gap + t, 0.03f, -depth + 0.25f, light);
            pose.translate(0, -h, 0); // charnière suivante : bord avant-bas
        }
        pose.popPose();
    }

    /** Pavé texturé : face avant (+Z) avec {@code front}, les autres avec {@code side}. */
    private static void box(PoseStack pose, VertexConsumer front, VertexConsumer side,
                            float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        face(front, m, n, light, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);   // avant
        face(side, m, n, light, 0, 0, -1, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);   // arrière
        face(side, m, n, light, 1, 0, 0, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);    // droite
        face(side, m, n, light, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);   // gauche
        face(side, m, n, light, 0, 1, 0, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);    // dessus
        face(side, m, n, light, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);   // dessous
    }

    /** Une face (sommets dans l'ordre bas-gauche, bas-droite, haut-droite, haut-gauche). */
    private static void face(VertexConsumer vc, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vc.vertex(m, ax, ay, az).color(255, 255, 255, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, bx, by, bz).color(255, 255, 255, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, cx, cy, cz).color(255, 255, 255, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, dx, dy, dz).color(255, 255, 255, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /** Numéro de caméra (CAM n) par moniteur, recalculé toutes les 2 s. */
    private static final java.util.Map<BlockPos, Integer> CAM_NUMBERS = new java.util.HashMap<>();
    private static long camNumbersAt;

    private static int cameraNumber(BlockPos monitor, BlockPos cam) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (now - camNumbersAt > 2000) {
            CAM_NUMBERS.clear();
            camNumbersAt = now;
        }
        return CAM_NUMBERS.computeIfAbsent(monitor, m -> {
            var list = com.cinematv.client.gui.MonitorScreen.cameras(mc.level, m);
            return list.indexOf(cam) + 1;
        });
    }

    /**
     * Écran du moniteur : interface de surveillance (CAM n, REC clignotant, position et support de la caméra,
     * heure qui défile, balayage). Visible à moins de 16 blocs.
     */
    private static void monitorScreen(ClubDeviceBlockEntity be, boolean on, Direction facing,
                                      PoseStack pose, MultiBufferSource buffers) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!on || mc.player == null || mc.level == null
                || mc.player.distanceToSqr(be.getBlockPos().getCenter()) > 16 * 16) return;
        long now = System.currentTimeMillis();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        float z = 1 / 16f + 0.003f, x0 = -6.5f / 16, x1 = 6.5f / 16, y0 = 4.5f / 16, y1 = 12.5f / 16;

        // Fond : écran sombre + ligne de balayage qui descend
        VertexConsumer glow = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        float scan = y1 - (now % 2500) / 2500f * (y1 - y0);
        Fx.quad(glow, m, x0, scan - 0.012f, z, x1, scan - 0.012f, z, x1, scan, z, x0, scan, z, 0.3f, 1f, 0.5f, 0.0f, 0.18f);
        for (float y = y0 + 0.02f; y < y1; y += 0.03f) {    // fines lignes d'écran
            Fx.quad(glow, m, x0, y, z, x1, y, z, x1, y + 0.003f, z, x0, y + 0.003f, z, 0.2f, 0.8f, 0.4f, 0.05f, 0.05f);
        }

        // Textes
        String big, line2, line3 = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
        int bigColor = 0xFFFFFFFF;
        boolean rec = false;
        BlockPos cam = be.linkedCamera;
        var camState = cam == null ? null : mc.level.getBlockState(cam);
        if (cam == null) {
            big = "AUCUNE CAMÉRA";
            line2 = "Clic droit : choisir";
            bigColor = 0xFFAAAAAA;
        } else if (!(camState.getBlock() instanceof ClubDeviceBlock cb && cb.kind == ClubDeviceBlock.Kind.CAMERA)) {
            big = "PAS DE SIGNAL";
            line2 = "Caméra introuvable";
            bigColor = 0xFFE53935;
        } else if (!camState.getValue(ClubDeviceBlock.POWERED)) {
            int n = cameraNumber(be.getBlockPos(), cam);
            big = "CAM " + (n > 0 ? n : "?");
            line2 = "CAMÉRA ÉTEINTE";
            bigColor = 0xFF777777;
        } else {
            int n = cameraNumber(be.getBlockPos(), cam);
            big = "CAM " + (n > 0 ? n : "?");
            String support = camState.getValue(ClubDeviceBlock.WALL) ? "MUR"
                    : camState.getValue(ClubDeviceBlock.HANGING) ? "PLAFOND" : "SOL";
            String custom = mc.level.getBlockEntity(cam) instanceof com.cinematv.block.NamedDevice d ? d.getDeviceName() : "";
            line2 = custom.isEmpty() ? support + "  " + cam.getX() + " " + cam.getY() + " " + cam.getZ() : custom.toUpperCase();
            rec = true;
        }
        var font = mc.font;
        Matrix4f tm;
        // titre centré, grand
        pose.pushPose();
        pose.translate(0, 9.6f / 16, z + 0.001f);
        pose.scale(-0.0105f, -0.0105f, 0.0105f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        tm = pose.last().pose();
        font.drawInBatch(big, -font.width(big) / 2f, -4, bigColor, false, tm, buffers,
                net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        pose.popPose();
        // petites lignes
        pose.pushPose();
        pose.translate(0, 0, z + 0.001f);
        pose.scale(-0.0045f, -0.0045f, 0.0045f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        tm = pose.last().pose();
        float s = 0.0045f;
        float left = x0 / s + 4, right = x1 / s - 4, top = -y1 / s + 4, bottom = -y0 / s - 12;
        font.drawInBatch(line2, -font.width(line2) / 2f, -7.2f / 16 / s, 0xFFB0FFC8, false, tm, buffers,
                net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        font.drawInBatch(line3, right - font.width(line3), bottom, 0xFFB0FFC8, false, tm, buffers,
                net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        if (rec) {
            boolean blink = (now / 600) % 2 == 0;
            font.drawInBatch((blink ? "● " : "  ") + "REC", left, top, 0xFFE53935, false, tm, buffers,
                    net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        }
        font.drawInBatch("CINEMATV · SÉCURITÉ", left, bottom, 0xFF5E8C6A, false, tm, buffers,
                net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        pose.popPose();
        pose.popPose();
    }

    /** Caméra : corps orientable (lacet / tangage) sur son support, voyant REC rouge. */
    private static void camera(ClubDeviceBlockEntity be, boolean on, Direction facing, boolean hanging, long now,
                               PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer cab = buffers.getBuffer(RenderType.entitySolid(CABINET));
        VertexConsumer rig = buffers.getBuffer(RenderType.entitySolid(RIGGING));
        pose.pushPose();
        pose.translate(0.5, CameraUtil.pivotY(be.getBlockState()), 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() - be.camYaw));
        pose.mulPose(Axis.XP.rotationDegrees(be.camPitch));
        box(pose, rig, cab, -0.11f, -0.1f, -0.22f, 0.11f, 0.1f, 0.2f, light);   // corps
        box(pose, cab, cab, -0.13f, 0.1f, -0.15f, 0.13f, 0.12f, 0.26f, light);  // pare-soleil
        if (on && (now / 700) % 2 == 0) {
            VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
            Fx.glow(vc, pose.last().pose(), 0.08f, 0.06f, 0.205f, 0.015f, 0xFF2020, 1f);
        }
        pose.popPose();
    }

    /** Disque face à +Z (éventail de quads). */
    /** Bandeau LED doux : cœur fin peu saturé et halo qui s'éteint au-dessus et au-dessous. */
    private static void neon(VertexConsumer vc, Matrix4f m, float ax, float az, float bx, float bz, float y0, float y1,
                             float r, float g, float b, float level) {
        float core = 0.55f * level, halo = 0.22f * level, h = 0.8f / 16f;
        Fx.quad(vc, m, ax, y0, az, bx, y0, bz, bx, y1, bz, ax, y1, az, r, g, b, core, core);
        Fx.quad(vc, m, ax, y1, az, bx, y1, bz, bx, y1 + h, bz, ax, y1 + h, az, r, g, b, halo, 0f);
        Fx.quad(vc, m, ax, y0, az, bx, y0, bz, bx, y0 - h, bz, ax, y0 - h, az, r, g, b, halo, 0f);
    }

    private static void disc(VertexConsumer vc, Matrix4f m, Matrix3f n, float cx, float cy, float z, float r,
                             int seg, int light) {
        for (int k = 0; k < seg; k++) {
            double a0 = Math.PI * 2 * k / seg, a1 = Math.PI * 2 * (k + 1) / seg;
            float x0 = cx + (float) Math.cos(a0) * r, y0 = cy + (float) Math.sin(a0) * r;
            float x1 = cx + (float) Math.cos(a1) * r, y1 = cy + (float) Math.sin(a1) * r;
            vertex(vc, m, n, cx, cy, z - 0.008f, 0.5f, 0.5f, light);
            vertex(vc, m, n, x0, y0, z, 0.5f + (x0 - cx) / r / 2, 0.5f - (y0 - cy) / r / 2, light);
            vertex(vc, m, n, x1, y1, z, 0.5f + (x1 - cx) / r / 2, 0.5f - (y1 - cy) / r / 2, light);
            vertex(vc, m, n, cx, cy, z - 0.008f, 0.5f, 0.5f, light);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z,
                               float u, float v, int light) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
    }

    // ---------------------------------------------------------------- Platine DJ

    private void djBooth(ClubDeviceBlockEntity be, BrowserManager.Entry e, int colorId, Direction facing, long now,
                         PoseStack pose, MultiBufferSource buffers, int light) {
        float dt = AudioLink.frameDt(be, now);
        float bass = AudioLink.smooth(be, e != null ? e.bass : 0, now, 0.15);
        if (e != null) be.spin += dt * 3.5f; // 33 tours/min ≈ 3,5 rad/s
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        // Deux vinyles qui tournent
        VertexConsumer vinyl = buffers.getBuffer(RenderType.entityCutout(VINYL));
        for (float x : new float[]{-0.27f, 0.27f}) {
            pose.pushPose();
            pose.translate(x, 14 / 16f + 0.003f, -0.05f);
            pose.mulPose(Axis.YP.rotation(x < 0 ? be.spin : -be.spin * 1.03f));
            Matrix4f m = pose.last().pose();
            Matrix3f n = pose.last().normal();
            float s = 0.2f;
            vinyl.vertex(m, -s, 0, -s).color(255, 255, 255, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
            vinyl.vertex(m, -s, 0, s).color(255, 255, 255, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
            vinyl.vertex(m, s, 0, s).color(255, 255, 255, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
            vinyl.vertex(m, s, 0, -s).color(255, 255, 255, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
            pose.popPose();
        }

        // VU-mètre lumineux sur la face avant
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        int bars = 10;
        for (int k = 0; k < bars; k++) {
            float lvl = e == null ? 0.05f : bass * (0.6f + 0.4f * (float) Math.sin(now / 90.0 + k * 1.3)) ;
            float h = 0.05f + 0.35f * Math.max(0, lvl);
            float x0 = -0.42f + k * 0.085f, x1 = x0 + 0.06f;
            int rgb = colorId == StageLightBlock.RAINBOW ? AudioLink.color(colorId, now, k / (float) bars)
                    : AudioLink.color(colorId, now, 0);
            float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
            float z = 7 / 16f + 0.004f, y0 = 0.4f;
            Fx.quad(vc, m, x0, y0, z, x1, y0, z, x1, y0 + h, z, x0, y0 + h, z, r, g, b, 0.9f, 0.9f);
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- Bar : comptoir, étagère, néon

    /** Lettres du néon "BAR" : segments dans une grille de 2 x 4 unités par lettre. */
    private static final float[][] NEON_SEGMENTS = {
            // B
            {0, 0, 0, 4}, {0, 4, 1.5f, 4}, {1.5f, 4, 2, 3.5f}, {2, 3.5f, 2, 2.5f}, {2, 2.5f, 1.5f, 2}, {0, 2, 1.5f, 2},
            {1.5f, 2, 2, 1.5f}, {2, 1.5f, 2, 0.5f}, {2, 0.5f, 1.5f, 0}, {1.5f, 0, 0, 0},
            // A
            {3, 0, 3, 3}, {3, 3, 4, 4}, {4, 4, 5, 3}, {5, 3, 5, 0}, {3, 2, 5, 2},
            // R
            {6, 0, 6, 4}, {6, 4, 7.5f, 4}, {7.5f, 4, 8, 3.5f}, {8, 3.5f, 8, 2.5f}, {8, 2.5f, 7.5f, 2}, {7.5f, 2, 6, 2}, {7, 2, 8, 0},
    };

    private void barLights(ClubDeviceBlockEntity be, ClubDeviceBlock.Kind kind, BrowserManager.Entry e,
                           StageLightBlock.Mode mode, int colorId, Direction facing, long now,
                           PoseStack pose, MultiBufferSource buffers) {
        // Sans musique : lumière d'ambiance fixe. Avec musique : suit les basses ou le rythme.
        float level;
        if (e == null) {
            be.smoothed = 0;
            level = 0.55f;
        } else if (mode == StageLightBlock.Mode.BASS) {
            level = 0.25f + 0.75f * AudioLink.smooth(be, e.bass, now, 0.1);
        } else {
            level = 0.3f + 0.7f * AudioLink.smooth(be, AudioLink.target(e, mode, now), now, 0.25);
        }
        var p = be.getBlockPos();
        // En arc-en-ciel, la teinte dépend de la position : une vague de couleurs parcourt le comptoir.
        int rgb = AudioLink.color(colorId, now, (p.getX() + p.getZ()) * 0.06f);
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        float px = 1 / 16f;

        switch (kind) {
            case BAR_COUNTER -> {
                // Façades exposées selon l'angle (repère du modèle orienté nord, en px) : x0, z0, x1, z1, normale x, normale z
                var st = be.getBlockState();
                var shape = st.getBlock() instanceof com.cinematv.block.BarCounterBlock && !st.getValue(ClubDeviceBlock.HANGING)
                        ? st.getValue(com.cinematv.block.BarCounterBlock.SHAPE) : net.minecraft.world.level.block.state.properties.StairsShape.STRAIGHT;
                float[][] fronts = switch (shape) {
                    case INNER_LEFT, INNER_RIGHT -> new float[][]{{0, 2, 14, 2, 0, -1}, {14, 2, 14, 16, 1, 0}};  // angle saillant
                    case OUTER_LEFT, OUTER_RIGHT -> new float[][]{{14, 2, 16, 2, 0, -1}, {14, 0, 14, 2, 1, 0}};  // angle rentrant
                    default -> new float[][]{{0, 2, 16, 2, 0, -1}};
                };
                boolean left = shape == net.minecraft.world.level.block.state.properties.StairsShape.INNER_LEFT
                        || shape == net.minecraft.world.level.block.state.properties.StairsShape.OUTER_LEFT;
                for (float[] f : fronts) {
                    float x0 = left ? 16 - f[0] : f[0], x1 = left ? 16 - f[2] : f[2], nx = left ? -f[4] : f[4];
                    // modèle -> rendu : la rotation de 180° du repère inverse x et z
                    float ax = 0.5f - x0 * px, az = 0.5f - f[1] * px, bx = 0.5f - x1 * px, bz = 0.5f - f[3] * px;
                    float ox = -nx * 0.003f, oz = -f[5] * 0.003f;
                    ax += ox; bx += ox; az += oz; bz += oz;
                    neon(vc, m, ax, az, bx, bz, 13.2f * px, 13.8f * px, r, g, b, level);
                    neon(vc, m, ax, az, bx, bz, 1.2f * px, 1.7f * px, r, g, b, level);
                    float rx = -nx * 0.47f, rz = -f[5] * 0.47f;
                    Fx.quad(vc, m, ax, 0.01f, az, bx, 0.01f, bz, bx + rx, 0.01f, bz + rz, ax + rx, 0.01f, az + rz,
                            r, g, b, 0.22f * level, 0f);                                 // reflet au sol
                }
            }
            case BAR_SHELF, GLASS_SHELF -> {
                float edge = 0.5f - 9 * px + 0.003f, back = 0.5f - 15 * px + 0.003f;
                for (int y : new int[]{1, 8, 15}) {
                    Fx.quad(vc, m, -7 * px, y * px, edge, 7 * px, y * px, edge, 7 * px, (y + 1) * px, edge, -7 * px, (y + 1) * px, edge,
                            r, g, b, level, level);                                      // chant lumineux des planches
                }
                for (int y : new int[]{8, 15}) {
                    Fx.quad(vc, m, -7 * px, (y - 4) * px, back, 7 * px, (y - 4) * px, back, 7 * px, y * px, back, -7 * px, y * px, back,
                            r, g, b, 0f, 0.5f * level);                                   // halo sur le fond, sous chaque planche
                }
            }
            case NEON_TUBE -> {
                // Tube lumineux le long du bloc : cœur vif + halo (la vraie lumière vient du bloc)
                boolean hanging = be.getBlockState().getValue(ClubDeviceBlock.HANGING);
                float y = hanging ? 14.5f * px : 1.5f * px, c = Math.min(1f, level * 1.4f);
                Fx.quad(vc, m, -0.5f, y - 0.03f, 0, 0.5f, y - 0.03f, 0, 0.5f, y + 0.03f, 0, -0.5f, y + 0.03f, 0, r, g, b, c, c);
                Fx.quad(vc, m, -0.5f, y, -0.03f, 0.5f, y, -0.03f, 0.5f, y, 0.03f, -0.5f, y, 0.03f, r, g, b, c, c);
                Fx.quad(vc, m, -0.5f, y - 0.14f, 0, 0.5f, y - 0.14f, 0, 0.5f, y + 0.14f, 0, -0.5f, y + 0.14f, 0, r, g, b, 0.22f * level, 0.22f * level);
                Fx.quad(vc, m, -0.5f, y, -0.14f, 0.5f, y, -0.14f, 0.5f, y, 0.14f, -0.5f, y, 0.14f, r, g, b, 0.22f * level, 0.22f * level);
            }
            default -> { // NEON_SIGN
                if (be.neonCustom()) {
                    ClubFxRenderer.neonSign(be, colorId, level, now, pose, buffers);
                    break;
                }
                float u = 0.09f, x0 = -0.36f, y0 = 0.34f, z = 0.5f - 14.5f * px + 0.008f;
                for (float[] sg : NEON_SEGMENTS) {
                    float ax = x0 + sg[0] * u, ay = y0 + sg[1] * u, bx = x0 + sg[2] * u, by = y0 + sg[3] * u;
                    segment(vc, m, ax, ay, bx, by, z + 0.004f, 0.018f, r, g, b, Math.min(1f, level * 1.3f)); // tube
                    segment(vc, m, ax, ay, bx, by, z, 0.05f, r, g, b, 0.22f * level);                       // halo
                }
            }
        }
        pose.popPose();
    }

    /**
     * Halo coloré d'un tube néon : dégradés additifs posés sur les surfaces proches (sol ou plafond en face,
     * murs de chaque côté), comme si la lumière du néon les colorait. Surfaces recherchées toutes les 2 s.
     * Format d'une surface : {type (0 = horizontale, 1 = mur sur l'axe A, 2 = mur sur l'axe B), position, distance}.
     */
    private static void neonGlow(ClubDeviceBlockEntity be, int colorId, boolean hanging, Direction facing, long now,
                                 PoseStack pose, MultiBufferSource buffers) {
        var level = be.getLevel();
        if (level == null) return;
        BlockPos p = be.getBlockPos();
        // axe du tube (le long du bloc) et axe perpendiculaire, en coordonnées monde
        boolean alongX = facing.getAxis() == Direction.Axis.Z;
        if (now - be.glowScanAt > 2000 || be.glowSurfaces == null) {
            be.glowScanAt = now;
            java.util.List<Float> out = new java.util.ArrayList<>();
            // sol (tube au plafond) ou plafond (tube au sol)
            for (int k = 1; k <= 7; k++) {
                BlockPos q = hanging ? p.below(k) : p.above(k);
                if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) {
                    out.add(0f); out.add(hanging ? 1f - k + 0.012f : k - 0.012f); out.add((float) k);
                    break;
                }
            }
            // murs de chaque côté (perpendiculaires au tube)
            for (int sgn : new int[]{1, -1}) {
                for (int k = 1; k <= 5; k++) {
                    BlockPos q = alongX ? p.offset(0, 0, sgn * k) : p.offset(sgn * k, 0, 0);
                    if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) {
                        out.add(alongX ? 2f : 1f); out.add(sgn > 0 ? k - 0.012f : 1f - k + 0.012f); out.add((float) k);
                        break;
                    }
                }
            }
            be.glowSurfaces = new float[out.size()];
            for (int i = 0; i < out.size(); i++) be.glowSurfaces[i] = out.get(i);
        }
        int rgb = AudioLink.color(colorId, now, (p.getX() + p.getZ()) * 0.06f);
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        VertexConsumer vc = buffers.getBuffer(ModRenderTypes.glow());
        Matrix4f m = pose.last().pose();
        float ty = hanging ? 14.5f / 16 : 1.5f / 16; // hauteur du tube dans le bloc
        float[] s = be.glowSurfaces;
        for (int i = 0; i + 2 < s.length; i += 3) {
            int type = (int) s[i];
            float at = s[i + 1], dist = s[i + 2];
            float a = 0.42f / (1 + dist * 0.45f);           // plus loin = plus diffus
            float spread = 0.6f + dist * 0.55f;             // largeur de la tache
            float len0 = -spread * 0.6f, len1 = 1 + spread * 0.6f; // le long du tube (débordement doux)
            if (type == 0) {
                // surface horizontale à y = at ; dégradé du centre (sous le tube) vers les côtés
                if (alongX) {
                    Fx.quad(vc, m, len0, at, 0.5f, len1, at, 0.5f, len1, at, 0.5f + spread, len0, at, 0.5f + spread, r, g, b, a, 0f);
                    Fx.quad(vc, m, len0, at, 0.5f, len1, at, 0.5f, len1, at, 0.5f - spread, len0, at, 0.5f - spread, r, g, b, a, 0f);
                } else {
                    Fx.quad(vc, m, 0.5f, at, len0, 0.5f, at, len1, 0.5f + spread, at, len1, 0.5f + spread, at, len0, r, g, b, a, 0f);
                    Fx.quad(vc, m, 0.5f, at, len0, 0.5f, at, len1, 0.5f - spread, at, len1, 0.5f - spread, at, len0, r, g, b, a, 0f);
                }
            } else {
                // mur vertical à la coordonnée "at" ; dégradé depuis la hauteur du tube vers le haut et le bas
                float h = 0.5f + dist * 0.5f;
                if (type == 2) { // mur perpendiculaire à Z, tube le long de X
                    Fx.quad(vc, m, len0, ty, at, len1, ty, at, len1, ty + h, at, len0, ty + h, at, r, g, b, a, 0f);
                    Fx.quad(vc, m, len0, ty, at, len1, ty, at, len1, ty - h, at, len0, ty - h, at, r, g, b, a, 0f);
                } else {         // mur perpendiculaire à X, tube le long de Z
                    Fx.quad(vc, m, at, ty, len0, at, ty, len1, at, ty + h, len1, at, ty + h, len0, r, g, b, a, 0f);
                    Fx.quad(vc, m, at, ty, len0, at, ty, len1, at, ty - h, len1, at, ty - h, len0, r, g, b, a, 0f);
                }
            }
        }
    }

    /** Trait épais (dans le plan z) entre deux points. */
    private static void segment(VertexConsumer vc, Matrix4f m, float ax, float ay, float bx, float by, float z,
                                float half, float r, float g, float b, float a) {
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-5f) return;
        float nx = -dy / len * half, ny = dx / len * half;
        // prolonge un peu les extrémités pour que les angles se rejoignent
        float ex = dx / len * half, ey = dy / len * half;
        ax -= ex; ay -= ey; bx += ex; by += ey;
        Fx.quad(vc, m, ax + nx, ay + ny, z, ax - nx, ay - ny, z, bx - nx, by - ny, z, bx + nx, by + ny, z, r, g, b, a, a);
    }

    @Override
    public boolean shouldRenderOffScreen(ClubDeviceBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
