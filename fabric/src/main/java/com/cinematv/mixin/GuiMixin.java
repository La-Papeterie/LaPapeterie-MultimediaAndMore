package com.cinematv.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vue caméra : pas de HUD (ex RenderGuiOverlayEvent.Pre annulé). */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void cinematv_hideHud(GuiGraphics g, float partialTick, CallbackInfo ci) {
        if (com.cinematv.client.gui.CameraViewScreen.activeFov != null) ci.cancel();
    }
}
