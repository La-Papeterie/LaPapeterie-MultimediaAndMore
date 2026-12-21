package com.minephone.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minephone.skills.client.InventorySkin;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Inventaire du joueur : surlignage arrondi, comme les cases. */
@Mixin(AbstractContainerScreen.class)
public class ContainerScreenMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;III)V"), require = 0)
    private void multimedia$highlight(GuiGraphics g, int x, int y, int z, Operation<Void> op) {
        if ((Object) this instanceof InventoryScreen) InventorySkin.highlight(g, x, y);
        else op.call(g, x, y, z);
    }
}
