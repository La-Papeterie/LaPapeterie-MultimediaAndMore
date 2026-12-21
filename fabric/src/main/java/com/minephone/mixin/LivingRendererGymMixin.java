package com.minephone.mixin;

import com.minephone.skills.client.ClientSkills;
import com.minephone.skills.client.GymAnim;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sur une machine, le corps reste face à l'appareil (la souris ne tourne que la tête) ; au banc, il s'allonge sur le dos. */
@Mixin(LivingEntityRenderer.class)
public class LivingRendererGymMixin {
    @Inject(method = "setupRotations", at = @At("TAIL"))
    private void multimedia$gym(LivingEntity e, PoseStack pose, float age, float bodyYaw, float pt, CallbackInfo ci) {
        ClientSkills.Gym g = ClientSkills.GYM.get(e.getUUID());
        if (g == null) {
            ClientSkills.Ended end = ClientSkills.ENDED.get(e.getUUID());
            if (end == null || System.currentTimeMillis() - end.at() > 1000) return;
            g = end.gym();
        }
        pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - g.yaw));
        float w = GymAnim.lying(e);
        if (w <= 0) return;
        pose.translate(0, 0.14 * w, 0); // le dos repose sur le coussin
        pose.mulPose(Axis.XP.rotationDegrees(90 * w));
    }
}
