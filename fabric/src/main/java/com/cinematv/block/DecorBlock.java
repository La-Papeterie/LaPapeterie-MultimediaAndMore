package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import java.util.EnumMap;
import java.util.Map;

/** Bloc de décor simple (sans logique) orienté vers le joueur qui le pose. */
public class DecorBlock extends HorizontalDirectionalBlock {
    public enum Kind {
        BOTTLES("bottles", box(2, 0, 6, 15, 11, 13), 0),
        CHAMPAGNE_BUCKET("champagne_bucket", box(3, 0, 4, 13, 14, 12), 0),
        BEER_TAP("beer_tap", box(3, 0, 5, 13, 15, 11), 0),
        BAR_STOOL("bar_stool", box(3.5, 0, 3.5, 12.5, 13.5, 12.5), 13.5 / 16),
        COCKTAILS("cocktails", box(2, 0, 6, 13, 6, 9), 0),
        CINEMA_SEAT("cinema_seat", Shapes.or(box(0, 0, 1, 16, 7, 13), box(1, 0, 13, 15, 16, 15.5)), 7.5 / 16),
        MIRROR_PANEL("mirror_panel", box(0, 0, 14, 16, 16, 16), 0),
        VIP_SOFA("vip_sofa", Shapes.or(box(0, 0, 0, 16, 7, 13), box(0, 0, 12, 16, 16, 16)), 7.5 / 16),
        VIP_SOFA_END("vip_sofa_end", Shapes.or(box(0, 0, 0, 16, 7, 13), box(0, 0, 12, 16, 16, 16), box(0, 0, 0, 3, 11, 16)), 7.5 / 16),
        VIP_TABLE("vip_table", box(2, 0, 2, 14, 7, 14), 0),
        POLE("pole", box(6.5, 0, 6.5, 9.5, 16, 9.5), 0),
        WOOD_SLATS("wood_slats", box(0, 0, 14, 16, 16, 16), 0),
        WOOD_SLATS_DARK("wood_slats_dark", box(0, 0, 14, 16, 16, 16), 0),
        URINAL("urinal", box(3, 2, 9, 13, 15, 16), 0),
        TOILET("toilet", Shapes.or(box(3, 0, 1, 13, 7, 13), box(2.5, 0, 12, 13.5, 15, 16)), 7.5 / 16),
        SINK("sink", box(1, 0, 6, 15, 15, 16), 0),
        WINE_RACK("wine_rack", box(0, 0, 8, 16, 16, 16), 0),
        CHAMPAGNE_TOWER("champagne_tower", box(2, 0, 2, 14, 12, 14), 0),
        SPIRITS("spirits", box(1, 0, 5, 15, 12, 11), 0);

        public final String id;
        final VoxelShape north;

        /** Objets de table : posés sur une table VIP, ils descendent sur le plateau. */
        public boolean tabletop() {
            return this == BOTTLES || this == CHAMPAGNE_BUCKET || this == COCKTAILS || this == SPIRITS || this == CHAMPAGNE_TOWER;
        }
        /** Hauteur de l'assise (en blocs), 0 = on ne peut pas s'asseoir. */
        public final double seatHeight;

        Kind(String id, VoxelShape north, double seatHeight) {
            this.id = id;
            this.north = north;
            this.seatHeight = seatHeight;
        }
    }

    /** Posé sur une table VIP (dessiné 9 px plus bas, sur le plateau). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty ON_TABLE =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("on_table");
    private static final double TABLE_DROP = 9 / 16.0;

    public final Kind kind;
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
    private final Map<Direction, VoxelShape> lowShapes = new EnumMap<>(Direction.class);

    public DecorBlock(Kind kind, Properties props) {
        super(props);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ON_TABLE, false));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            shapes.put(d, ShapeUtil.rotate(kind.north, d));
            lowShapes.put(d, ShapeUtil.rotate(kind.north, d).move(0, -TABLE_DROP, 0));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, ON_TABLE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(ON_TABLE, onTable(ctx.getLevel(), ctx.getClickedPos()));
    }

    private boolean onTable(BlockGetter level, BlockPos pos) {
        return kind.tabletop() && level.getBlockState(pos.below()).getBlock() instanceof DecorBlock d && d.kind == Kind.VIP_TABLE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, net.minecraft.world.level.LevelAccessor level,
                                  BlockPos pos, BlockPos otherPos) {
        if (dir == Direction.DOWN && kind.tabletop()) return state.setValue(ON_TABLE, onTable(level, pos));
        return state;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (kind == Kind.URINAL || (kind == Kind.TOILET && !player.isShiftKeyDown())) {
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                boolean went = com.cinematv.drink.Bladder.relieve(sp);
                if (kind == Kind.TOILET && went) com.cinematv.entity.SeatEntity.sit(level, pos, player, kind.seatHeight, state.getValue(FACING));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.seatHeight <= 0 || player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            com.cinematv.entity.SeatEntity.sit(level, pos, player, kind.seatHeight, state.getValue(FACING));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return (state.getValue(ON_TABLE) ? lowShapes : shapes).get(state.getValue(FACING));
    }
}
