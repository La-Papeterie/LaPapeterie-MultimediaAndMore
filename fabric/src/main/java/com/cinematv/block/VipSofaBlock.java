package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Canapé VIP modulaire : les canapés posés côte à côte se raccordent (comme des escaliers), et deux rangées
 * à angle droit forment un coin (dossier sur deux côtés). Le modèle "avec accoudoir" met un accoudoir
 * seulement aux bouts libres, du côté opposé au raccord.
 */
public class VipSofaBlock extends DecorBlock {
    public enum Shape implements StringRepresentable {
        STRAIGHT("straight"), INNER_LEFT("inner_left"), INNER_RIGHT("inner_right");
        private final String name;

        Shape(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Shape> SHAPE = EnumProperty.create("shape", Shape.class);
    /** Raccordé à un autre canapé à gauche / à droite (vu par la personne assise). */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    public VipSofaBlock(Kind kind, Properties props) {
        super(kind, props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ON_TABLE, false)
                .setValue(SHAPE, Shape.STRAIGHT).setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(SHAPE, LEFT, RIGHT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return connect(super.getStateForPlacement(ctx), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        BlockState s = super.updateShape(state, dir, other, level, pos, otherPos);
        return dir.getAxis().isHorizontal() ? connect(s, level, pos) : s;
    }

    private static boolean isSofa(BlockState s) {
        return s.getBlock() instanceof VipSofaBlock;
    }

    /** Calcule les raccords : voisins à gauche / à droite, et coin si un canapé perpendiculaire est devant. */
    private static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        Direction f = state.getValue(FACING); // le canapé "regarde" vers f (la personne assise fait face à f)
        // gauche / droite de la personne assise qui regarde vers f
        Direction left = f.getCounterClockWise(), right = f.getClockWise();
        BlockState front = level.getBlockState(pos.relative(f));
        Shape shape = Shape.STRAIGHT;
        if (isSofa(front)) {
            Direction nf = front.getValue(FACING);
            // la rangée devant tourne le dos vers notre droite (elle regarde vers notre gauche) -> dossier à droite
            if (nf == left) shape = Shape.INNER_RIGHT;
            else if (nf == right) shape = Shape.INNER_LEFT;
        }
        boolean l = isSofa(level.getBlockState(pos.relative(left))) || shape == Shape.INNER_LEFT;
        boolean r = isSofa(level.getBlockState(pos.relative(right))) || shape == Shape.INNER_RIGHT;
        return state.setValue(SHAPE, shape).setValue(LEFT, l).setValue(RIGHT, r);
    }
}
