package com.minephone.mixin;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** « #Métier - pseudo » au-dessus de la tête et dans le chat (après le nom RP de PersoManager). */
@Mixin(value = Player.class, priority = 2000)
public class PlayerJobNameMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void multimedia$job(CallbackInfoReturnable<Component> cir) {
        Player p = (Player) (Object) this;
        String job = com.minephone.JobTags.get(p.getUUID(), p.level().isClientSide);
        if (job == null || job.isEmpty()) return;
        cir.setReturnValue(Component.literal("#" + job).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" - ").withStyle(ChatFormatting.GRAY)).append(cir.getReturnValue()));
    }
}
