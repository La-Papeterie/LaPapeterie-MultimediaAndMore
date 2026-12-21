package com.minephone.mixin;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Liste Tab : « #Métier - » devant le nom (après PersoManager, d'où la priorité). */
@Mixin(value = ServerPlayer.class, priority = 2000)
public class ServerPlayerJobTabMixin {
    @Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
    private void multimedia$job(CallbackInfoReturnable<Component> cir) {
        ServerPlayer p = (ServerPlayer) (Object) this;
        String job = com.minephone.JobTags.SERVER.get(p.getUUID());
        if (job == null || job.isEmpty()) return;
        Component base = cir.getReturnValue() != null ? cir.getReturnValue() : Component.literal(p.getGameProfile().getName());
        cir.setReturnValue(Component.literal("#" + job).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" - ").withStyle(ChatFormatting.GRAY)).append(base));
    }
}
