package com.minephone.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minephone.skills.client.HotbarSkin;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void minephone$pre(GuiGraphics g, float pt, CallbackInfo ci) { com.minephone.client.ClientSetup.guiPre(); }

    /** Vie, faim, armure et air : remplacés par le HUD des compétences. */
    @Inject(method = "renderPlayerHealth", at = @At("HEAD"), cancellable = true)
    private void multimedia$health(GuiGraphics g, CallbackInfo ci) { ci.cancel(); }

    /** Barre d'inventaire au style du HUD. */
    @WrapOperation(method = "renderHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"), require = 0)
    private void multimedia$hotbar(GuiGraphics g, ResourceLocation tex, int x, int y, int u, int v, int w, int h, Operation<Void> op) {
        if (!tex.getPath().equals("textures/gui/widgets.png") || !HotbarSkin.draw(g, x, y, w)) op.call(g, tex, x, y, u, v, w, h);
    }

    /** Chat ouvert : la barre monte avec le HUD au lieu d'être coupée par la ligne de saisie. */
    @WrapMethod(method = "renderHotbar", require = 0)
    private void multimedia$lift(float pt, GuiGraphics g, Operation<Void> op) {
        int up = Math.round(com.minephone.skills.client.SkillHud.lift());
        g.pose().pushPose();
        g.pose().translate(0, -up, 0);
        op.call(pt, g);
        g.pose().popPose();
    }

    /** Barre d'XP : remplacée par le badge de niveau du HUD. */
    @Inject(method = "renderExperienceBar", at = @At("HEAD"), cancellable = true)
    private void multimedia$xp(GuiGraphics g, int x, CallbackInfo ci) { ci.cancel(); }
}
