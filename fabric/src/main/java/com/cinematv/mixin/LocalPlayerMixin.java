package com.cinematv.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ex MovementInputUpdateEvent : juste après la lecture des touches de déplacement. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void cinematv_input(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        com.cinematv.client.ClientSetup.movementInput(self, self.input);
    }
}
