package com.minephone.mixin;

import com.minephone.skills.client.GymAnim;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Poses de sport (tapis, sac, tractions, banc, haltères), fondues avec la pose normale. Le détail est dans {@link GymAnim}. */
@Mixin(PlayerModel.class)
public class PlayerModelGymMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void multimedia$gym(LivingEntity e, float limb, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        PlayerModel<?> m = (PlayerModel<?>) (Object) this;
        // le modèle est partagé par tous les joueurs : longueurs remises à zéro à chaque fois
        for (ModelPart part : new ModelPart[]{m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants})
            part.yScale = 1;
        if (!GymAnim.apply(m, e, age)) return;
        copy(m.rightSleeve, m.rightArm);
        copy(m.leftSleeve, m.leftArm);
        copy(m.rightPants, m.rightLeg);
        copy(m.leftPants, m.leftLeg);
        m.jacket.copyFrom(m.body);
        m.hat.copyFrom(m.head);
    }

    private static void copy(ModelPart to, ModelPart from) {
        to.copyFrom(from);
        to.yScale = from.yScale;
    }
}
