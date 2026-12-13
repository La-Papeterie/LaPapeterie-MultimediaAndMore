package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Gaine de ventilation ronde (alu spiralé), orientée selon la face où on la pose. */
public class DuctBlock extends RotatedPillarBlock {
    private static final VoxelShape Y = Block.box(1, 0, 1, 15, 16, 15);
    private static final VoxelShape X = Block.box(0, 1, 1, 16, 15, 15);
    private static final VoxelShape Z = Block.box(1, 1, 0, 15, 15, 16);

    public DuctBlock(Properties props) {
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
