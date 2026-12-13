package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.StairsShape;

/** Comptoir de bar : se raccorde en angle (coin intérieur ou extérieur) aux comptoirs voisins, comme un escalier. */
public class BarCounterBlock extends ClubDeviceBlock {
    public static final EnumProperty<StairsShape> SHAPE = BlockStateProperties.STAIRS_SHAPE;

    public BarCounterBlock(Kind kind, Properties props) {
        super(kind, props);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(SHAPE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = super.getStateForPlacement(ctx);
        return s.setValue(SHAPE, shape(s, ctx.getLevel(), ctx.getClickedPos()));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState s, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        BlockState r = super.updateShape(s, dir, other, level, pos, otherPos);
        return dir.getAxis().isHorizontal() && r.is(this) ? r.setValue(SHAPE, shape(r, level, pos)) : r;
    }

    private static boolean counter(BlockState s) {
        return s.getBlock() instanceof BarCounterBlock && !s.getValue(HANGING);
    }

    private static StairsShape shape(BlockState s, BlockGetter level, BlockPos pos) {
        Direction dir = s.getValue(FACING);
        BlockState front = level.getBlockState(pos.relative(dir));
        if (counter(front)) {
            Direction d = front.getValue(FACING);
            if (d.getAxis() != dir.getAxis() && free(s, level, pos, d.getOpposite()))
                return d == dir.getCounterClockWise() ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
        }
        BlockState back = level.getBlockState(pos.relative(dir.getOpposite()));
        if (counter(back)) {
            Direction d = back.getValue(FACING);
            if (d.getAxis() != dir.getAxis() && free(s, level, pos, d))
                return d == dir.getCounterClockWise() ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
        }
        return StairsShape.STRAIGHT;
    }

    private static boolean free(BlockState s, BlockGetter level, BlockPos pos, Direction side) {
        BlockState o = level.getBlockState(pos.relative(side));
        return !counter(o) || o.getValue(FACING) != s.getValue(FACING);
    }
}
