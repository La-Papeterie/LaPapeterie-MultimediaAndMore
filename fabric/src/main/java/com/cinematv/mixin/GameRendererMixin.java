package com.cinematv.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ex ViewportEvent (FOV, angles), RenderHandEvent et RenderTickEvent de Forge. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void cinematv_fov(Camera camera, float partialTick, boolean useFov, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(com.cinematv.client.ClientSetup.fov(cir.getReturnValue(), partialTick));
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void cinematv_hand(PoseStack pose, Camera camera, float partialTick, CallbackInfo ci) {
        if (com.cinematv.client.gui.CameraViewScreen.activeFov != null) ci.cancel();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void cinematv_renderTick(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci) {
        // La capture d'image de diffusion doit se faire sur le fil de rendu (contexte OpenGL).
        com.cinematv.client.BroadcastManager.get().captureTick();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", shift = At.Shift.AFTER))
    private void cinematv_angles(float partialTick, long nanos, PoseStack pose, CallbackInfo ci) {
        float roll = com.cinematv.client.drink.DrunkCamera.angles(((GameRenderer) (Object) this).getMainCamera(), partialTick);
        if (roll != 0) pose.mulPose(Axis.ZP.rotationDegrees(roll));
    }
}
