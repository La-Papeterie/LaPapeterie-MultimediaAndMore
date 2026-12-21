package com.minephone.mixin;

import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sur une machine de sport, les touches de déplacement ne déplacent pas (le tapis les lit à part) ; Maj reste pour sortir. */
@Mixin(KeyboardInput.class)
public class KeyboardInputGymMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void multimedia$hold(boolean sneaking, float factor, CallbackInfo ci) {
        if (!com.minephone.skills.client.GymInput.active()) return;
        KeyboardInput in = (KeyboardInput) (Object) this;
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
    }
}
