package com.cinematv.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Données persistantes du joueur. Balise propre « CinemaTVData » (PersoManager Fabric écrit déjà « ForgeData ») ;
 * au premier chargement d'un monde Forge on reprend « ForgeData ».
 */
@Mixin(Player.class)
public abstract class PlayerMixin implements com.cinematv.PersistentData {
    @Unique private CompoundTag cinematv_tag = new CompoundTag();

    @Override
    public CompoundTag cinematv_data() { return cinematv_tag; }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void cinematv_save(CompoundTag tag, CallbackInfo ci) { tag.put("CinemaTVData", cinematv_tag); }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void cinematv_load(CompoundTag tag, CallbackInfo ci) {
        cinematv_tag = tag.contains("CinemaTVData") ? tag.getCompound("CinemaTVData") : tag.getCompound("ForgeData").copy();
    }
}
