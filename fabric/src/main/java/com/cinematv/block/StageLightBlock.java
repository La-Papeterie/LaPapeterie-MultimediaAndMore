package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Projecteur de scène qui pulse sur la musique de l'écran le plus proche.
 * Clic droit : changer de mode (basses / rythme). Clic droit avec un colorant : changer la couleur.
 * Accroupi + clic droit : mode arc-en-ciel.
 */
public class StageLightBlock extends BaseEntityBlock {
    public enum Mode implements StringRepresentable {
        BASS("bass", "Basses"), BEAT("beat", "Rythme"), STATIC("static", "Fixe"), VOICE("voice", "Voix");
        private final String id, label;
        Mode(String id, String label) { this.id = id; this.label = label; }
        @Override public String getSerializedName() { return id; }
        public String label() { return label; }
    }

    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 16); // 16 = arc-en-ciel
    public static final BooleanProperty HANGING = BooleanProperty.create("hanging");
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");
    public static final int RAINBOW = 16;

    private static final VoxelShape FLOOR = Block.box(3, 0, 3, 13, 12, 13);
    private static final VoxelShape CEILING = Block.box(3, 4, 3, 13, 16, 13);

    public StageLightBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(MODE, Mode.BASS)
                .setValue(COLOR, DyeColor.LIGHT_BLUE.getId()).setValue(HANGING, false).setValue(POWERED, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(MODE, COLOR, HANGING, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(HANGING, ctx.getClickedFace() == Direction.DOWN);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(HANGING) ? CEILING : FLOOR;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StageLightBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        return ClubDeviceBlock.useDevice(state, level, pos, player, hand, false);
    }
}
