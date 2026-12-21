package com.minephone.mixin;

import com.minephone.compat.VoiceHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Position de l'icône micro au dessin, sans toucher aux réglages du joueur. Facultatif : sans effet si Simple Voice Chat change. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.RenderEvents", remap = false)
public class VoiceIconMixin {
    @Redirect(method = "renderIcon", at = @At(value = "INVOKE", target = "Ljava/lang/Integer;intValue()I", ordinal = 0), require = 0)
    private int multimedia$x(Integer v) {
        return VoiceHud.x(v);
    }

    @Redirect(method = "renderIcon", at = @At(value = "INVOKE", target = "Ljava/lang/Integer;intValue()I", ordinal = 1), require = 0)
    private int multimedia$y(Integer v) {
        return VoiceHud.y(v);
    }
}
