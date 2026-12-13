package com.cinematv.block;

import com.cinematv.CinemaTV;
import com.cinematv.item.MicrophoneItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Pied de micro : le micro est posé à hauteur de visage (~1,7 bloc). Clic droit avec un micro = le poser,
 * clic droit main vide = le reprendre. Quand le micro est en place, il suffit d'être devant lui
 * (jusqu'à 2 blocs) pour parler dans les enceintes, sans rien tenir.
 */
public class MicStandBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty HAS_MIC = BooleanProperty.create("has_mic");
    private static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 16, 11);
    /** Hauteur de la grille du micro au-dessus du bas du bloc. */
    public static final double MIC_HEIGHT = 1.49;

    public MicStandBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HAS_MIC, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, HAS_MIC);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    /** Position de la grille du micro (devant le pied, du côté où il regarde). */
    public static Vec3 micPos(BlockPos pos, BlockState state) {
        Direction f = state.getValue(FACING);
        return new Vec3(pos.getX() + 0.5 + f.getStepX() * 0.24, pos.getY() + MIC_HEIGHT, pos.getZ() + 0.5 + f.getStepZ() * 0.24);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        boolean has = state.getValue(HAS_MIC);
        if (!has && held.getItem() instanceof MicrophoneItem) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(HAS_MIC, true), Block.UPDATE_ALL);
                if (!player.getAbilities().instabuild) held.shrink(1);
                level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_IRON, SoundSource.BLOCKS, 0.8f, 1.4f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (has && held.isEmpty()) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(HAS_MIC, false), Block.UPDATE_ALL);
                player.setItemInHand(hand, new ItemStack(CinemaTV.MICROPHONE.get()));
                level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_IRON, SoundSource.BLOCKS, 0.8f, 1.1f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (state.getValue(HAS_MIC) && !next.is(this) && !level.isClientSide) {
            Block.popResource(level, pos, new ItemStack(CinemaTV.MICROPHONE.get()));
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
