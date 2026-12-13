package com.cinematv.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow public Screen screen;

    /** Clic gauche avec le micro : pas de coup ni de cassage (ex InteractionKeyMappingTriggered annulé). */
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void cinematv_attack(CallbackInfoReturnable<Boolean> cir) {
        if (com.cinematv.client.ClientSetup.blockAttack()) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void cinematv_continueAttack(boolean leftClick, CallbackInfo ci) {
        if (leftClick && com.cinematv.client.ClientSetup.blockAttack()) ci.cancel();
    }

    /** Ex ScreenEvent.Closing : l'écran courant va être remplacé. */
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void cinematv_closing(Screen next, CallbackInfo ci) {
        if (screen != null && screen != next) com.cinematv.client.GuiFit.onClose(screen);
    }
}
