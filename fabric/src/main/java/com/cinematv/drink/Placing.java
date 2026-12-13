package com.cinematv.drink;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Pose d'un verre ou d'une bouteille dans le coin visé (sur n'importe quel bloc, jusqu'à 4 par bloc). */
public final class Placing {
    private Placing() {}

    public static InteractionResult place(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof GlassBlockEntity)) {
            if (ctx.getClickedFace() != Direction.UP) return InteractionResult.PASS;
            pos = pos.above();
            if (!(level.getBlockEntity(pos) instanceof GlassBlockEntity)) {
                if (!level.getBlockState(pos).canBeReplaced()) return InteractionResult.PASS;
                if (!level.isClientSide) level.setBlock(pos, com.cinematv.CinemaTV.GLASS.get().defaultBlockState(), 3);
            }
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof GlassBlockEntity be)) return InteractionResult.FAIL;
        int i = be.nearest(ctx.getClickLocation(), true);
        if (i < 0) {
            if (ctx.getPlayer() != null) ctx.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.literal("Plus de place ici (4 maximum)"), true);
            return InteractionResult.FAIL;
        }
        ItemStack held = ctx.getItemInHand();
        ItemStack one = held.copyWithCount(1);
        if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) held.shrink(1);
        be.put(i, one);
        level.playSound(null, pos, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.6f, 1.6f);
        return InteractionResult.CONSUME;
    }
}
