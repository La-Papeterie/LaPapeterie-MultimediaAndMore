package com.minephone.client;

import com.minephone.MinePhone;
import com.minephone.client.gui.Apps;
import com.minephone.client.gui.PhoneScreen;
import com.minephone.client.gui.Ui;
import com.minephone.item.PhoneItem;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Écran verrouillé vivant sur l'iPhone tenu en main : fond d'écran du téléphone, heure qui avance, date et notifications.
 * L'écran est dessiné hors écran (quelques fois par seconde) puis posé sur la face avant du modèle.
 */
public final class HeldPhoneScreen {
    private static final int W = 150, H = 300, SCALE = 4;
    /** 0 : écran du joueur (fond, notifications) ; 1 : écran neutre montré sur le téléphone des autres joueurs. */
    private static final ResourceLocation[] TEX = {new ResourceLocation(MinePhone.MODID, "dynamic/held_screen"),
            new ResourceLocation(MinePhone.MODID, "dynamic/held_screen_public")};
    private static final TextureTarget[] TARGETS = new TextureTarget[2];
    private static long lastDraw, lastCfg, lastUi, lastSend;
    private static boolean realistic, otherSeen;
    private static final int SEND_MS = 1000, REMOTE_TTL_MS = 5000, SEND_WIDTH = 90;
    /** Écran reçu des autres joueurs : texture et date de réception. */
    private record Remote(ResourceLocation tex, net.minecraft.client.renderer.texture.DynamicTexture dyn, long at) {}
    private static final Map<java.util.UUID, Remote> REMOTE = new HashMap<>();
    private static final Map<BakedModel, BakedModel> ORIGINAL = new HashMap<>();
    // Tranches de l'écran du modèle (coins arrondis) : x0, y0, x1, y1 en unités de modèle
    private static final float[][] SLICES = slices();
    /** Coins en vrai quart de cercle (rayon 1,3), finement découpés pour suivre l'arrondi du téléphone. */
    private static float[][] slices() {
        final int n = 28;
        final float x0 = 4.8f, x1 = 11.2f, y0 = 1.5f, y1 = 14.5f, r = 1.3f, h = r / n;
        float[][] out = new float[2 * n + 1][];
        for (int k = 0; k < n; k++) {
            float d = (k + 0.5f) * h;
            float inset = r - (float) Math.sqrt(Math.max(0, r * r - (r - d) * (r - d)));
            out[2 * k] = new float[]{x0 + inset, y1 - (k + 1) * h, x1 - inset, y1 - k * h};
            out[2 * k + 1] = new float[]{x0 + inset, y0 + k * h, x1 - inset, y0 + (k + 1) * h};
        }
        out[2 * n] = new float[]{x0, y0 + r, x1, y1 - r};
        return out;
    }
    private static final float SX0 = 4.8f, SX1 = 11.2f, SY0 = 1.5f, SY1 = 14.5f, Z = 8.42f;

    private HeldPhoneScreen() {}

    private static boolean holding() {
        var p = Minecraft.getInstance().player;
        return p != null && (p.getMainHandItem().getItem() instanceof PhoneItem || p.getOffhandItem().getItem() instanceof PhoneItem);
    }

    /** Pack de ressources Réaliste actif : marqueur assets/multimedia/pack_level.txt = « realiste » (relu toutes les 5 s, donc après un rechargement). */
    private static boolean realistic() {
        long now = System.currentTimeMillis();
        if (now - lastCfg > 5_000) {
            lastCfg = now;
            try {
                var res = Minecraft.getInstance().getResourceManager().getResource(new ResourceLocation("multimedia", "pack_level.txt"));
                try (var in = res.orElseThrow().open()) {
                    realistic = "realiste".equals(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim());
                }
            } catch (Exception e) {
                realistic = false;
            }
        }
        return realistic;
    }

    /**
     * Redessine les écrans hors écran tant qu'un téléphone est visible : 4 fois par seconde en Qualité Réaliste,
     * une fois par seconde sinon (repli léger).
     */
    public static void refresh() {
        long now = System.currentTimeMillis();
        boolean other = otherSeen;
        if (now - lastDraw < (realistic() ? 250 : 1000) || !(holding() || other)) return;
        lastDraw = now;
        otherSeen = false;
        // Interface ouverte et capturée (Réaliste) : on ne la remplace pas par l'écran verrouillé
        if (holding() && now - lastUi > 500) draw(0);
        if (other) draw(1);
        if (holding()) send(now);
    }

    /**
     * Après le rendu de l'interface du téléphone (coordonnées d'interface) : en qualité Réaliste, copie la zone
     * de l'écran dans la texture du téléphone tenu (copie GPU, à la cadence de refresh).
     */
    public static void captureUi(float x, float y, float w, float h) {
        long now = System.currentTimeMillis();
        if (!realistic() || !holding() || now - lastUi < 250) return;
        Minecraft mc = Minecraft.getInstance();
        if (TARGETS[0] == null) draw(0);
        var main = mc.getMainRenderTarget();
        double s = mc.getWindow().getGuiScale();
        int x0 = (int) (x * s), x1 = (int) ((x + w) * s);
        int y0 = main.height - (int) ((y + h) * s), y1 = main.height - (int) (y * s);
        TextureTarget t = TARGETS[0];
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, t.frameBufferId);
        org.lwjgl.opengl.GL30.glBlitFramebuffer(x0, y0, x1, y1, 0, 0, t.width, t.height,
                org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT, org.lwjgl.opengl.GL11.GL_LINEAR);
        main.bindWrite(true);
        lastUi = now;
    }

    /** Envoie l'écran du téléphone tenu au serveur (petite image JPEG, une fois par seconde) pour les joueurs proches. */
    private static void send(long now) {
        Minecraft mc = Minecraft.getInstance();
        if (now - lastSend < SEND_MS || TARGETS[0] == null || mc.getConnection() == null) return;
        lastSend = now;
        TextureTarget t = TARGETS[0];
        try (var ni = new com.mojang.blaze3d.platform.NativeImage(t.width, t.height, false)) {
            RenderSystem.bindTexture(t.getColorTextureId());
            ni.downloadTexture(0, false);
            // Pas de retournement : l'image garde le sens des lignes des textures de rendu (bas en premier)
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("a", "held_screen");
            tag.putByteArray("img", PhotoCache.encode(ni, SEND_WIDTH));
            com.minephone.network.Net.toServer(tag);
        } catch (Exception ignored) {
        }
    }

    /** Écran du téléphone d'un autre joueur, reçu du serveur. */
    public static void remote(java.util.UUID player, byte[] jpeg) {
        try {
            var ni = PhotoCache.decode(jpeg);
            if (ni == null) return;
            Remote r = REMOTE.get(player);
            if (r != null && r.dyn().getPixels() != null && r.dyn().getPixels().getWidth() == ni.getWidth()
                    && r.dyn().getPixels().getHeight() == ni.getHeight()) {
                r.dyn().setPixels(ni);
                r.dyn().upload();
                REMOTE.put(player, new Remote(r.tex(), r.dyn(), System.currentTimeMillis()));
            } else {
                var dyn = new net.minecraft.client.renderer.texture.DynamicTexture(ni);
                var rl = new ResourceLocation(MinePhone.MODID, "dynamic/held_remote/" + player);
                Minecraft.getInstance().getTextureManager().register(rl, dyn);
                REMOTE.put(player, new Remote(rl, dyn, System.currentTimeMillis()));
            }
        } catch (Exception ignored) {
        }
    }

    /** Texture de l'écran reçu du joueur qui tient ce téléphone (Réaliste seulement), ou null. */
    private static ResourceLocation remoteTex(ItemStack stack) {
        var level = Minecraft.getInstance().level;
        if (level == null || !realistic()) return null;
        for (var p : level.players()) {
            if (stack != p.getMainHandItem() && stack != p.getOffhandItem()) continue;
            Remote r = REMOTE.get(p.getUUID());
            return r != null && System.currentTimeMillis() - r.at() < REMOTE_TTL_MS ? r.tex() : null;
        }
        return null;
    }

    private static void draw(int i) {
        Minecraft mc = Minecraft.getInstance();
        if (TARGETS[i] == null) {
            TextureTarget t = new TextureTarget(W * SCALE, H * SCALE, true, Minecraft.ON_OSX);
            t.setFilterMode(org.lwjgl.opengl.GL11.GL_LINEAR);
            TARGETS[i] = t;
            mc.getTextureManager().register(TEX[i], new AbstractTexture() {
                @Override public void load(ResourceManager rm) {}
                @Override public int getId() { return t.getColorTextureId(); }
                @Override public void releaseId() {}
            });
        }
        TextureTarget target = TARGETS[i];
        target.setClearColor(0, 0, 0, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Matrix4f proj = RenderSystem.getProjectionMatrix();
        VertexSorting sort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, W, H, 0, 1000, 3000), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        mv.translate(0, 0, -2000);
        RenderSystem.applyModelViewMatrix();
        try {
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            drawLock(g, 0, 0, W, H, i == 0);
            g.flush();
        } catch (Exception ignored) {
        } finally {
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(proj, sort);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    /** Écran verrouillé façon iPhone, sans interaction. */
    public static void drawLock(GuiGraphics g, int sx, int sy, int sw, int sh) {
        drawLock(g, sx, sy, sw, sh, true);
    }

    /** own = false : écran vu sur le téléphone d'un autre joueur (heure et date, sans fond ni notifications du joueur local). */
    public static void drawLock(GuiGraphics g, int sx, int sy, int sw, int sh, boolean own) {
        var font = Ui.font();
        if (own && !ClientPhone.deviceOk) { g.fill(sx, sy, sx + sw, sy + sh, 0xFF000000); return; }
        if (own) Ui.wallpaper(g, sx, sy, sw, sh);
        else g.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF1C2A4A, 0xFF0A0F1E);
        g.fillGradient(sx, sy, sx + sw, sy + sh / 3, 0x50000000, 0x00000000);
        var lvl = Minecraft.getInstance().level;
        int lx = sx + sw / 2;
        // Cadenas
        g.fill(lx - 4, sy + 14, lx + 4, sy + 20, 0xFFFFFFFF);
        g.fill(lx - 3, sy + 10, lx - 2, sy + 14, 0xFFFFFFFF);
        g.fill(lx + 2, sy + 10, lx + 3, sy + 14, 0xFFFFFFFF);
        g.fill(lx - 2, sy + 9, lx + 2, sy + 10, 0xFFFFFFFF);
        String date = fr.lapapeterie.temps.WorldCalendar.today(lvl).full();
        Ui.scaled(g, date, lx, sy + 28, 1f, 0xF0FFFFFF, true);
        Ui.scaled(g, Ui.gameTime(), lx, sy + 40, 4f, 0xFFFFFFFF, true);
        // Notifications
        int ny = sy + 90;
        List<PhoneScreen.LockNotif> list = PhoneScreen.lockNotifs();
        for (int i = 0; own && i < list.size() && ny < sy + sh - 70; i++) {
            PhoneScreen.LockNotif n = list.get(i);
            int nx = sx + 7, nw = sw - 14;
            Ui.roundRect(g, nx, ny, nw, 30, 9, 0xC8303035);
            Apps.drawIcon(g, n.app(), nx + 5, ny + 6, 18);
            g.drawString(font, Ui.clip(font, n.title(), nw - 60), nx + 28, ny + 6, 0xFFFFFFFF, false);
            String when = Ui.day(n.ts());
            g.drawString(font, when, nx + nw - 5 - font.width(when), ny + 6, 0xFFA0A0A8, false);
            g.drawString(font, Ui.clip(font, n.text(), nw - 34), nx + 28, ny + 17, 0xFFD8D8D8, false);
            ny += 34;
        }
        // Lampe torche et appareil photo
        int ly = sy + sh - 30, lxl = sx + 26, lxr = sx + sw - 26;
        Ui.circle(g, lxl, ly, 12, 0x80303035);
        Ui.circle(g, lxr, ly, 12, own && ClientPhone.torch ? 0xFFF2F2F7 : 0x80303035);
        g.fill(lxl - 6, ly - 3, lxl + 6, ly + 5, 0xFFFFFFFF);
        g.fill(lxl - 2, ly - 5, lxl + 3, ly - 3, 0xFFFFFFFF);
        Ui.circle(g, lxl, ly + 1, 3, 0xFF303035);
        int tc = own && ClientPhone.torch ? 0xFF1C1C1E : 0xFFFFFFFF;
        g.fill(lxr - 4, ly - 7, lxr + 4, ly - 3, tc);
        g.fill(lxr - 2, ly - 3, lxr + 2, ly + 7, tc);
        g.fill(sx + sw / 3, sy + sh - 7, sx + sw * 2 / 3, sy + sh - 5, 0xFFFFFFFF);
    }

    /** Dessine le téléphone puis l'écran vivant par-dessus. */
    private static BlockEntityWithoutLevelRenderer renderer;
    public static BlockEntityWithoutLevelRenderer renderer() {
        if (renderer == null) renderer = new Bewlr();
        return renderer;
    }

    private static final class Bewlr extends BlockEntityWithoutLevelRenderer {
        Bewlr() { super(
            Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()); }
        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
            var ir = Minecraft.getInstance().getItemRenderer();
            BakedModel shown = ir.getModel(stack, null, null, 0);
            BakedModel orig = ORIGINAL.getOrDefault(shown, shown);
            // Modèle JSON simple : une passe, type de rendu par défaut de l'objet (comme Forge)
            ir.renderModelLists(orig, stack, light, overlay, pose, buf.getBuffer(ItemBlockRenderTypes.getRenderType(stack, true)));
            boolean hand = ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            if (!hand) return;
            // Téléphone du joueur local (1re ou 3e personne) ou celui d'un autre joueur
            var me = Minecraft.getInstance().player;
            boolean own = ctx.firstPerson() || me != null && (stack == me.getMainHandItem() || stack == me.getOffhandItem());
            int i = own ? 0 : 1;
            // Autre joueur : son vrai écran reçu du serveur en qualité Réaliste, sinon un écran neutre (repli léger)
            ResourceLocation tex = own ? null : remoteTex(stack);
            if (tex == null) {
                if (!own) otherSeen = true;
                if (TARGETS[i] == null) return;
                tex = TEX[i];
            }
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
            PoseStack.Pose p = pose.last();
            for (float[] s : SLICES) {
                float x0 = s[0] / 16, y0 = s[1] / 16, x1 = s[2] / 16, y1 = s[3] / 16, z = Z / 16;
                float u0 = (s[0] - SX0) / (SX1 - SX0), u1 = (s[2] - SX0) / (SX1 - SX0);
                float v0 = (s[1] - SY0) / (SY1 - SY0), v1 = (s[3] - SY0) / (SY1 - SY0);
                vert(vc, p, x0, y0, z, u0, v0);
                vert(vc, p, x1, y0, z, u1, v0);
                vert(vc, p, x1, y1, z, u1, v1);
                vert(vc, p, x0, y1, z, u0, v1);
            }
        }
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v) {
        vc.vertex(p.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(0xF000F0).normal(p.normal(), 0, 0, 1).endVertex();
    }

    /** Modèle d'inventaire d'un iPhone du mod (enveloppé par ClientSetup pour le rendu spécial). */
    public static boolean isPhoneModel(ResourceLocation k) {
        return k instanceof ModelResourceLocation mrl && "inventory".equals(mrl.getVariant())
                && MinePhone.MODID.equals(k.getNamespace()) && k.getPath().startsWith("iphone_");
    }

    public static void wrapped(BakedModel wrap, BakedModel orig) {
        ORIGINAL.put(wrap, orig);
    }

    public static void clearWrapped() {
        ORIGINAL.clear();
    }
}
