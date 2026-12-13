package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * "Screen" : écran d'affichage seul (pas d'OS ni de navigateur). Il montre la fenêtre VIDÉO (platine C)
 * de la table DJ liée — ou de la plus proche. Clic droit : taille et table source.
 */
public class VideoScreenBlock extends ScreenBlock {
    public VideoScreenBlock(Properties props) {
        super(props);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VideoScreenBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof com.cinematv.item.ConfigToolItem) return InteractionResult.PASS;
        if (level.isClientSide) {
            com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openVideoScreen(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
