package com.cinematv.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ex ScreenEvent.Init.Pre : après l'affectation de width/height, avant init(). */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/Screen;height:I", opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void cinematv_fit(CallbackInfo ci) {
        com.cinematv.client.GuiFit.onInit((Screen) (Object) this);
    }
}
