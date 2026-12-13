package com.cinematv.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Poses de bras du micro (ex HumanoidModel.ArmPose.create de Forge). */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cinematv_mic(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        com.cinematv.client.MicClient.poseArms((HumanoidModel<?>) (Object) this, entity);
    }
}
