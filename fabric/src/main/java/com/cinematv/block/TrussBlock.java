package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Barre de treillis alu (structure de scène). Orientée selon la face sur laquelle on la pose. */
public class TrussBlock extends RotatedPillarBlock {
    private static final VoxelShape Y = Block.box(2, 0, 2, 14, 16, 14);
    private static final VoxelShape X = Block.box(0, 2, 2, 16, 14, 14);
    private static final VoxelShape Z = Block.box(2, 2, 0, 14, 14, 16);

    public TrussBlock(Properties props) {
        super(props);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(AXIS)) {
            case X -> X;
            case Z -> Z;
            default -> Y;
        };
    }
}
