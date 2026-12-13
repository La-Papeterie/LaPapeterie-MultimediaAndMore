package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Barre de pole dance : s'empile sur plusieurs blocs. Le bloc du bas porte le socle (petite scène ronde
 * avec anneau lumineux), celui du haut la fixation au plafond. Les danseuses viennent y danser.
 */
public class PoleBlock extends DecorBlock {
    public static final BooleanProperty BOTTOM = BooleanProperty.create("bottom");
    public static final BooleanProperty TOP = BooleanProperty.create("top");
    private static final VoxelShape SHAFT = box(7, 0, 7, 9, 16, 9);
    private static final VoxelShape BASE = Shapes.or(SHAFT, box(1, 0, 1, 15, 1.5, 15));

    public PoleBlock(Properties props) {
        super(Kind.POLE, props);
        registerDefaultState(defaultBlockState().setValue(BOTTOM, true).setValue(TOP, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(BOTTOM, TOP);
    }

    private BlockState connect(BlockState s, BlockGetter level, BlockPos pos) {
        return s.setValue(BOTTOM, !(level.getBlockState(pos.below()).getBlock() instanceof PoleBlock))
                .setValue(TOP, !(level.getBlockState(pos.above()).getBlock() instanceof PoleBlock));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return connect(super.getStateForPlacement(ctx), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return dir.getAxis() == Direction.Axis.Y ? connect(state, level, pos) : state;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(BOTTOM) ? BASE : SHAFT;
    }
}
