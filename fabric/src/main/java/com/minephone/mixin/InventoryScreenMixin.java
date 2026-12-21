package com.minephone.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minephone.skills.client.InventorySkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Inventaire du joueur au style du HUD, avec le personnage en grand à gauche. */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin extends EffectRenderingInventoryScreen<InventoryMenu> {
    @Shadow @Final private RecipeBookComponent recipeBookComponent;

    private InventoryScreenMixin(InventoryMenu m, Inventory i, Component t) {
        super(m, i, t);
    }

    /** Livre de recettes ouvert ou fenêtre étroite : pas la place, l'aperçu reste dans l'inventaire. */
    private boolean multimedia$card() {
        return !recipeBookComponent.isVisible() && InventorySkin.cardWidth(leftPos) > 0;
    }

    @WrapOperation(method = "renderBg", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"), require = 0)
    private void multimedia$back(GuiGraphics g, ResourceLocation tex, int x, int y, int u, int v, int w, int h, Operation<Void> op) {
        if (tex.equals(INVENTORY_LOCATION)) InventorySkin.background(g, x, y, menu, multimedia$card());
        else op.call(g, tex, x, y, u, v, w, h);
    }

    @WrapOperation(method = "renderBg", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;renderEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphics;IIIFFLnet/minecraft/world/entity/LivingEntity;)V"), require = 0)
    private void multimedia$player(GuiGraphics g, int x, int y, int s, float dx, float dy, LivingEntity e, Operation<Void> op) {
        if (multimedia$card()) InventorySkin.card(g, leftPos, topPos, x - dx, y - 50 - dy);
        else op.call(g, x, y, s, dx, dy, e);
    }

    /** Titre « Fabrication » : redessiné par InventorySkin, en clair. */
    @WrapOperation(method = "renderLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I"), require = 0)
    private int multimedia$label(GuiGraphics g, Font f, Component t, int x, int y, int c, boolean shadow, Operation<Integer> op) {
        return 0;
    }

    @ModifyArg(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ImageButton;<init>(IIIIIIILnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/gui/components/Button$OnPress;)V"), index = 7, require = 0)
    private ResourceLocation multimedia$book(ResourceLocation tex) {
        return new ResourceLocation("multimedia", "textures/gui/recipe_button.png");
    }

    /** Un clic sur la fiche n'est pas « hors de l'inventaire » : il jetterait l'objet tenu. */
    @ModifyReturnValue(method = "hasClickedOutside", at = @At("RETURN"), require = 0)
    private boolean multimedia$outside(boolean out, double mx, double my, int left, int top, int button) {
        return out && !(multimedia$card() && InventorySkin.onCard(mx, my, left, top));
    }
}
