package com.cinematv.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Micro en première personne (ex IClientItemExtensions.applyForgeHandTransform). */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Shadow protected abstract void applyItemArmTransform(PoseStack pose, HumanoidArm arm, float equip);
    @Shadow protected abstract void applyItemArmAttackTransform(PoseStack pose, HumanoidArm arm, float swing);

    @Unique private AbstractClientPlayer cinematv_player;
    @Unique private ItemStack cinematv_stack;
    @Unique private float cinematv_pt;
    @Unique private boolean cinematv_done;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void cinematv_capture(AbstractClientPlayer player, float pt, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                  float equip, PoseStack pose, MultiBufferSource buf, int light, CallbackInfo ci) {
        cinematv_player = player;
        cinematv_stack = stack;
        cinematv_pt = pt;
        cinematv_done = false;
    }

    @Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
    private void cinematv_arm(ItemInHandRenderer self, PoseStack pose, HumanoidArm arm, float equip) {
        cinematv_done = cinematv_stack != null && cinematv_stack.getItem() instanceof com.cinematv.item.MicrophoneItem
                && cinematv_player instanceof LocalPlayer lp
                && com.cinematv.client.MicClient.handTransform(pose, lp, arm, cinematv_stack, cinematv_pt);
        if (!cinematv_done) applyItemArmTransform(pose, arm, equip);
    }

    @Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmAttackTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
    private void cinematv_attack(ItemInHandRenderer self, PoseStack pose, HumanoidArm arm, float swing) {
        if (!cinematv_done) applyItemArmAttackTransform(pose, arm, swing);
    }
}
