package com.minephone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minephone.client.Hd;
import com.minephone.skills.client.InventorySkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ligne de saisie du chat au style du HUD. */
@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"), require = 0)
    private void multimedia$input(GuiGraphics g, int x1, int y1, int x2, int y2, int c, Operation<Void> op) {
        InventorySkin.bar(g, x1, y1 - 1, x2 - x1, y2 - y1 + 1);
    }

    @ModifyExpressionValue(method = "init", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;fontFilterFishy:Lnet/minecraft/client/gui/Font;"), require = 0)
    private Font multimedia$font(Font f) {
        return Hd.smooth();
    }
}
