package com.cinematv.item;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Liaison d'un micro (ou d'une oreillette) à une table DJ : accroupi + clic droit sur la table. */
public final class MicLink {
    public static BlockPos booth(ItemStack s) {
        return s.hasTag() && s.getTag().contains("Booth") ? BlockPos.of(s.getTag().getLong("Booth")) : null;
    }

    /** Table liée si elle existe encore, sinon null. */
    public static BlockPos validBooth(ItemStack s, Level level) {
        BlockPos b = booth(s);
        if (b == null || !level.isLoaded(b)) return null;
        return level.getBlockEntity(b) instanceof ClubDeviceBlockEntity c && c.kind() == ClubDeviceBlock.Kind.DJ_BOOTH ? b : null;
    }

    /** À appeler depuis useOn : lie l'objet si on clique accroupi sur une table DJ. */
    public static InteractionResult tryLink(UseOnContext ctx) {
        var player = ctx.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        Level level = ctx.getLevel();
        if (!(level.getBlockEntity(ctx.getClickedPos()) instanceof ClubDeviceBlockEntity c) || c.kind() != ClubDeviceBlock.Kind.DJ_BOOTH) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            ctx.getItemInHand().getOrCreateTag().putLong("Booth", ctx.getClickedPos().asLong());
            player.displayClientMessage(Component.literal("§aMicro lié à cette table DJ : ta voix sortira par ses enceintes"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private MicLink() {}
}
