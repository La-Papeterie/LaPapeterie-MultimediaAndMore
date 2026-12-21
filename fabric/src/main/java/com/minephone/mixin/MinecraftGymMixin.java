package com.minephone.mixin;

import com.minephone.skills.client.GymInput;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pendant une séance de sport, les clics pilotent l'exercice : pas de coup, de minage ni d'utilisation d'objet. */
@Mixin(Minecraft.class)
public class MinecraftGymMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void multimedia$attack(CallbackInfoReturnable<Boolean> cir) {
        if (GymInput.active()) {
            GymInput.leftClicks++;
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void multimedia$use(CallbackInfo ci) {
        if (GymInput.active()) {
            GymInput.rightClicks++;
            ci.cancel();
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void multimedia$mine(boolean b, CallbackInfo ci) {
        if (GymInput.active()) ci.cancel();
    }
}
