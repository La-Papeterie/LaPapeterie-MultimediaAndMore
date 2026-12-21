package com.minephone.mixin;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Bug de Minecraft 1.20.1 : la marge gauche des lettres TTF est comptée deux fois, « le joueur » s'affiche « lejoueur ». */
@Mixin(TrueTypeGlyphProvider.class)
public class TrueTypeGlyphMixin {
    @ModifyArg(method = "getGlyph", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/font/TrueTypeGlyphProvider$Glyph;<init>(Lcom/mojang/blaze3d/font/TrueTypeGlyphProvider;IIIIFFI)V"), index = 6, require = 0)
    private float multimedia$bearing(float bearing) {
        return 0; // déjà comprise dans la position du dessin de la lettre
    }
}
