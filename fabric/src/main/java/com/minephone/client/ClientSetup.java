package com.minephone.client;

import com.minephone.Ringtones;
import com.minephone.client.gui.PhoneScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup implements ClientModInitializer {
    public static final KeyMapping OPEN = new KeyMapping("key.multimedia.open", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Y, "key.categories.minephone");
    /** Zoom de la mini-carte du GPS (3 niveaux). */
    public static final KeyMapping SKILLS = new KeyMapping("key.multimedia.skills", InputConstants.Type.KEYSYM,
            org.lwjgl.glfw.GLFW.GLFW_KEY_K, "key.categories.minephone");
    public static final KeyMapping MINIMAP_ZOOM = new KeyMapping("key.multimedia.minimap_zoom", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N, "key.categories.minephone");

    public static String keyName() {
        return OPEN.getTranslatedKeyMessage().getString().toUpperCase();
    }

    private static int ringback, volTick;
    private static boolean ducked;

    private static Minecraft mc0() {
        return Minecraft.getInstance();
    }

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(OPEN);
        KeyBindingHelper.registerKeyBinding(MINIMAP_ZOOM);
        KeyBindingHelper.registerKeyBinding(SKILLS);
        // cases Trinkets sombres : au-dessus des ressources des mods, d'où le pack intégré
        net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(new net.minecraft.resources.ResourceLocation("multimedia", "hud"),
                net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("multimedia").orElseThrow(), net.fabricmc.fabric.api.resource.ResourcePackActivationType.ALWAYS_ENABLED);
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlocks(net.minecraft.client.renderer.RenderType.cutout(),
                com.minephone.skills.Skills.LED_HEX.get(), com.minephone.skills.Skills.LED_SPOT.get());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (SKILLS.consumeClick()) if (mc.screen == null) mc.setScreen(new com.minephone.skills.client.SkillsScreen());
            if (mc.screen == null) com.minephone.skills.client.GymInput.tick(mc);
        });
        net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(com.minephone.skills.Skills.GYM_BE.get(), com.minephone.skills.client.GymRenderer::new);
        com.minephone.network.NetClient.register();
        net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(com.minephone.MinePhone.FRAME_BE.get(), PhotoFrameRenderer::new);
        net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(com.minephone.MinePhone.PRINTER_BE.get(), PrinterRenderer::new);
        AirPods.init();
        CardRender.init();
        GuiFit.init();
        HudRenderCallback.EVENT.register((g, pt) -> {
            int w = g.guiWidth(), h = g.guiHeight();
            com.minephone.skills.client.SkillHud.render(g, pt);
            Banners.render(g, w, h);
            LumiHud.render(g, w, h);
            CameraMode.render(g, w, h);
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(RoadOverlay::render);
        // iPhone en main : modèle enveloppé (rendu spécial) pour poser l'écran vivant sur le modèle
        net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(plugin -> {
            HeldPhoneScreen.clearWrapped();
            plugin.modifyModelAfterBake().register((model, ctx) -> {
                if (model == null || !HeldPhoneScreen.isPhoneModel(ctx.id())) return model;
                var wrap = new net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel() {
                    { wrapped = model; }
                    @Override public boolean isCustomRenderer() { return true; }
                };
                HeldPhoneScreen.wrapped(wrap, model);
                return wrap;
            });
        });
        for (var ph : com.minephone.MinePhone.PHONES)
            net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry.INSTANCE.register(ph.get(),
                    (stack, ctx, pose, buf, light, overlay) -> HeldPhoneScreen.renderer().renderByItem(stack, ctx, pose, buf, light, overlay));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> logout());
    }

    private static void tick() {
        Scheduler.tick();
        if (++volTick % 40 == 0) BackgroundMedia.applyVolumeAll();
        if (volTick % 20 == 5) BackgroundMedia.pollNow();
        boolean duck = Lumi.ducking();
        if (duck != ducked) {
            ducked = duck;
            BackgroundMedia.applyVolumeAll();
        }
        if (volTick % 5 == 0) Gps.tick();
        ClientBt.tick();
        Lumi.tick();
        com.minephone.client.gui.apps.StoreApp.tickAll();
        AirPods.tick();
        VideoCache.tick();
        VideoRecorder.tick();
        // Téléphone posé (coffre, sol, coffre de l'Ender…) : la musique s'arrête.
        if (volTick % 20 == 0 && mc0().player != null && BackgroundMedia.playing()) {
            boolean has = false;
            var inv = mc0().player.getInventory();
            for (int i = 0; i < inv.getContainerSize() && !has; i++)
                has = inv.getItem(i).getItem() instanceof com.minephone.item.PhoneItem;
            has |= mc0().player.containerMenu.getCarried().getItem() instanceof com.minephone.item.PhoneItem;
            if (!has) BackgroundMedia.stopAll();
        }
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        while (MINIMAP_ZOOM.consumeClick()) {
            com.minephone.client.gui.apps.GpsApp.miniZoom = com.minephone.client.gui.apps.GpsApp.miniZoom % 4 + 1;
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("Mini-carte : zoom "
                    + new String[]{"très éloigné", "éloigné", "moyen", "rapproché"}[com.minephone.client.gui.apps.GpsApp.miniZoom - 1]), true);
        }
        while (OPEN.consumeClick()) {
            if (CameraMode.active) CameraMode.exit(true);
            else if (mc.screen == null) {
                CompoundTag t = new CompoundTag();
                t.putString("a", "open");
                com.minephone.network.Net.toServer(t);
            }
        }
        // Tonalité de retour d'appel chez l'appelant.
        if (ClientPhone.callState.equals("out")) {
            if (ringback++ % 60 == 0) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BIT.value(),
                        Ringtones.pitch(7), 0.35f));
                Scheduler.later(14, () -> mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BIT.value(), Ringtones.pitch(7), 0.35f)));
            }
        } else ringback = 0;
    }

    // Appelés par les mixins (com.minephone.mixin).
    public static void frameStart() { CameraMode.frameStart(); }
    public static void frameEnd() { CameraMode.frameEnd(); }
    public static void guiPre() { CameraMode.guiPre(); }

    public static void key(int key, int action) {
        if (CameraMode.active && Minecraft.getInstance().screen == null && action == GLFW.GLFW_PRESS && key == GLFW.GLFW_KEY_V)
            CameraMode.toggleMode();
        if (CameraMode.active && Minecraft.getInstance().screen == null && action == GLFW.GLFW_PRESS && key == GLFW.GLFW_KEY_R)
            CameraMode.toggleOrientation();
    }

    public static double fov(double fov) {
        return CameraMode.active && CameraMode.zoom > 1f ? fov / CameraMode.zoom : fov;
    }

    /** true = molette consommée. */
    public static boolean wheel(double delta) {
        if (!CameraMode.active || Minecraft.getInstance().screen != null) return false;
        CameraMode.scroll(delta);
        return true;
    }

    /** true = clic consommé par l'appareil photo. */
    public static boolean click(boolean attack) {
        if (!CameraMode.active) return false;
        if (attack) CameraMode.shoot();
        else CameraMode.toggleSelfie();
        return true;
    }

    /** true = ouverture d'écran annulée. */
    public static boolean screen(Screen s) {
        if (CameraMode.active && s instanceof PauseScreen) {
            CameraMode.exit(true);
            return true;
        } else if (CameraMode.active && s != null && !(s instanceof PhoneScreen)) {
            CameraMode.exit(false);
        }
        return false;
    }

    private static void logout() {
        VoiceClient.stop();
        BackgroundMedia.stopAll();
        ClientBt.reset();
        AirPods.reset();
        GameNet.reset();
        CameraMode.active = false;
        ClientPhone.callState = "";
        ClientPhone.id = null;
        ClientPhone.unlocked = false;
    }
}
