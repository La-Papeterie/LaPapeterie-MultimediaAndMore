package com.cinematv.client;

import com.cinematv.CinemaTV;

public final class ClientSetup implements net.fabricmc.api.ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, world) -> {
            if (be instanceof com.cinematv.block.ClubDeviceBlockEntity c) c.onChunkUnloaded();
        });
        {
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(CinemaTV.SCREEN_BE.get(), ScreenRenderer::new);
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(CinemaTV.VIDEO_SCREEN_BE.get(), VideoScreenRenderer::new);
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(CinemaTV.STAGE_LIGHT_BE.get(), StageLightRenderer::new);
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(CinemaTV.CLUB_BE.get(), ClubDeviceRenderer::new);
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(CinemaTV.GLASS_BE.get(), com.cinematv.client.drink.GlassRenderer::new);
            net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(CinemaTV.SEAT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
            net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(CinemaTV.CLUB_NPC.get(), com.cinematv.client.npc.NpcRenderer::new);
        }

        // Verre : modèle « rempli » et couleur de la boisson
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, pt) -> BladderHud.render(g));
        {
            for (var it : java.util.List.of(CinemaTV.GLASS_ITEM.get(), CinemaTV.FLUTE_ITEM.get()))
                net.minecraft.client.renderer.item.ItemProperties.register(it,
                        new net.minecraft.resources.ResourceLocation(CinemaTV.MODID, "filled"),
                        (s, l, en, i) -> {
                            // Niveau de la boisson (modèles 3D à 4 hauteurs), synchronisé avec le contenu réel
                            var c = com.cinematv.drink.GlassItem.contents(s);
                            return c.empty() ? 0f : Math.max(0.13f, Math.min(1f, c.doses.size() / (float) com.cinematv.drink.GlassContents.MAX));
                        });
        }
        {
            for (var b : CinemaTV.BOTTLES.values())
                net.minecraft.client.renderer.item.ItemProperties.register(b.get(),
                        new net.minecraft.resources.ResourceLocation(CinemaTV.MODID, "empty"),
                        (s, l, en, i) -> com.cinematv.drink.BottleItem.empty(s) ? 1f : 0f);
        }
        net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.register((s, layer) -> layer == 0 && !com.cinematv.drink.GlassItem.contents(s).empty() ? 0xFF000000 | com.cinematv.drink.GlassItem.contents(s).color() : -1, CinemaTV.GLASS_ITEM.get(), CinemaTV.FLUTE_ITEM.get());

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            BrowserManager.get().tick();
            BroadcastManager.get().tick();
            com.cinematv.client.audio.AudioPlanner.tick();
            MediaCache.get().tick();
            MicClient.tick();
        });
        // Capture de diffusion, FOV, main, HUD, déplacement et clic gauche du micro : voir les mixins (GameRendererMixin, GuiMixin, LocalPlayerMixin, MinecraftMixin)
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> {
            com.cinematv.item.MicrophoneItem.CROWD.clear();
            mc.execute(BrowserManager.get()::closeAll); // GL : doit tourner sur le fil de rendu
            BroadcastManager.get().clear();
        });
    }

    /** FOV (ex ViewportEvent.ComputeFov) : vue caméra puis ivresse. */
    public static double fov(double fov, float partialTick) {
        Double cam = com.cinematv.client.gui.CameraViewScreen.activeFov;
        if (cam != null) fov = cam;
        return com.cinematv.client.drink.DrunkCamera.fov(fov, partialTick);
    }

    /** Ex MovementInputUpdateEvent : appelé juste après Input.tick dans LocalPlayer.aiStep. */
    public static void movementInput(net.minecraft.client.player.LocalPlayer p, net.minecraft.client.player.Input in) {
        if (com.cinematv.item.MicrophoneItem.talking(p) && !p.isPassenger()) {
            in.leftImpulse *= 5f;    // compense le x0,2 appliqué juste après
            in.forwardImpulse *= 5f;
        }
        com.cinematv.client.drink.DrunkCamera.move(p, in);
    }

    /** Clic gauche avec le micro : on le tend vers la foule au lieu de frapper / casser. */
    public static boolean blockAttack() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        return p != null && p.getMainHandItem().getItem() instanceof com.cinematv.item.MicrophoneItem;
    }
}
