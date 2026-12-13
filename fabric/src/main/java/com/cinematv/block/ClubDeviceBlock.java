package com.cinematv.block;

import com.cinematv.CinemaTV;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Tous les appareils de boîte de nuit partagent ce bloc : ils se lient tout seuls à l'écran
 * qui joue le plus proche (≤ 32 blocs) et réagissent à son analyse audio.
 * Clic droit : mode (basses / rythme). Colorant : couleur. Accroupi : arc-en-ciel.
 */
public class ClubDeviceBlock extends BaseEntityBlock {
    public enum Kind {
        MOVING_HEAD("moving_head", true, DyeColor.MAGENTA, box(2.5, 0, 2.5, 13.5, 14, 13.5)),
        LASER("laser", true, DyeColor.LIME, box(3, 0, 3, 13, 6, 13)),
        STROBE("strobe", true, DyeColor.WHITE, box(2, 0, 2, 14, 4, 14)),
        DISCO_BALL("disco_ball", false, -1, box(3, 1, 3, 13, 16, 13)),
        LED_FLOOR("led_floor", false, -1, Shapes.block()),
        SPEAKER("speaker", false, DyeColor.CYAN, box(2, 0, 2, 14, 16, 14)),
        LINE_ARRAY("line_array", false, DyeColor.CYAN, box(1, 13, 1, 15, 16, 15)),
        STAGE_MONITOR("stage_monitor", false, DyeColor.CYAN, box(1, 0, 1, 15, 11, 15)),
        SMOKE_MACHINE("smoke_machine", false, DyeColor.WHITE, box(2, 0, 2, 14, 7, 14)),
        CONFETTI_CANNON("confetti_cannon", true, -1, box(4, 0, 4, 12, 10, 12)),
        DJ_BOOTH("dj_booth", false, DyeColor.CYAN, box(0, 0, 0, 16, 14, 16)),
        BAR_COUNTER("bar_counter", false, DyeColor.MAGENTA, Shapes.block()),
        BAR_SHELF("bar_shelf", false, DyeColor.LIGHT_BLUE, box(0, 0, 9, 16, 16, 16)),
        GLASS_SHELF("glass_shelf", false, DyeColor.LIGHT_BLUE, box(0, 0, 9, 16, 16, 16)),
        NEON_SIGN("neon_sign", false, DyeColor.PINK, box(1, 4, 14.5, 15, 12, 16)),
        NEON_LOGO("neon_logo", false, DyeColor.PINK, box(4, 4, 15, 12, 12, 16)),
        NEON_TUBE("neon_tube", true, DyeColor.PINK, box(0, 0, 6.5, 16, 3, 9.5)),
        CAMERA("camera", true, DyeColor.RED, box(4, 0, 4, 12, 10, 12)),
        MONITOR("monitor", false, DyeColor.LIGHT_BLUE, box(1, 0, 4, 15, 13, 12)),
        COMPUTER("computer", false, DyeColor.LIGHT_BLUE, box(1, 0, 2, 15, 12, 13)),
        FLAME_MACHINE("flame_machine", false, DyeColor.ORANGE, box(3, 0, 3, 13, 9, 13)),
        PYRO_FOUNTAIN("pyro_fountain", true, DyeColor.YELLOW, box(4, 0, 4, 12, 5, 12)),
        CO2_JET("co2_jet", true, DyeColor.WHITE, box(4, 0, 4, 12, 10, 12)),
        UV_CANNON("uv_cannon", true, DyeColor.PURPLE, box(2, 0, 4, 14, 10, 12)),
        DERBY_LIGHT("derby_light", true, -1, box(2, 0, 2, 14, 9, 14)),
        CEILING_LASER("ceiling_laser", true, DyeColor.GREEN, box(3, 0, 3, 13, 5, 13));

        public final String id;
        public final boolean hangable;
        public final int defaultColor;
        final VoxelShape floor, ceiling;

        Kind(String id, boolean hangable, DyeColor color, VoxelShape shape) {
            this(id, hangable, color.getId(), shape);
        }

        Kind(String id, boolean hangable, int color, VoxelShape shape) {
            this.id = id;
            this.hangable = hangable;
            this.defaultColor = color < 0 ? StageLightBlock.RAINBOW : color;
            this.floor = shape;
            this.ceiling = flip(shape);
        }

        /** Formes non symétriques : tournées selon l'orientation du bloc. */
        public boolean directional() {
            return this == BAR_SHELF || this == GLASS_SHELF || this == NEON_SIGN || this == NEON_LOGO || this == LINE_ARRAY || this == STAGE_MONITOR
                    || this == NEON_TUBE || this == MONITOR || this == COMPUTER || this == UV_CANNON;
        }

        /** Toutes les enceintes (diffusent le son de l'écran). */
        public boolean isSpeaker() {
            return this == SPEAKER || this == LINE_ARRAY || this == STAGE_MONITOR;
        }

        /** Machines à effets pilotées par la table DJ (déclenchées à la main). */
        public boolean isFxMachine() {
            return this == SMOKE_MACHINE || this == CONFETTI_CANNON || this == FLAME_MACHINE || this == PYRO_FOUNTAIN
                    || this == CO2_JET || this == STROBE || this == UV_CANNON;
        }

        /** Éclairage décoratif : reste allumé (doucement) même sans musique. */
        public boolean ambient() {
            return this == BAR_COUNTER || this == BAR_SHELF || this == GLASS_SHELF || this == NEON_SIGN || this == NEON_LOGO || this == NEON_TUBE;
        }

        private static VoxelShape flip(VoxelShape s) {
            var b = s.bounds();
            return Shapes.box(b.minX, 1 - b.maxY, b.minZ, b.maxX, 1 - b.minY, b.maxZ);
        }
    }

    public static final EnumProperty<StageLightBlock.Mode> MODE = StageLightBlock.MODE;
    public static final IntegerProperty COLOR = StageLightBlock.COLOR;
    public static final BooleanProperty HANGING = StageLightBlock.HANGING;
    public static final BooleanProperty POWERED = StageLightBlock.POWERED;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Synchro : tous les appareils font le même mouvement au même moment. Sinon : même tempo, mouvements décalés. */
    public static final BooleanProperty SYNC = BooleanProperty.create("sync");
    /** Fixé contre un mur (caméras). */
    public static final BooleanProperty WALL = BooleanProperty.create("wall");

    private static final VoxelShape WALL_CAMERA = Block.box(4, 3, 4, 12, 11, 16);

    public final Kind kind;

    public ClubDeviceBlock(Kind kind, Properties props) {
        super(props);
        this.kind = kind;
        registerDefaultState(stateDefinition.any()
                .setValue(MODE, kind == Kind.NEON_TUBE || kind == Kind.CAMERA || kind == Kind.MONITOR || kind == Kind.COMPUTER
                        || kind == Kind.FLAME_MACHINE || kind == Kind.PYRO_FOUNTAIN || kind == Kind.CO2_JET || kind == Kind.UV_CANNON ? StageLightBlock.Mode.STATIC
                        : kind == Kind.LED_FLOOR || kind.isSpeaker() || kind.ambient() ? StageLightBlock.Mode.BASS : StageLightBlock.Mode.BEAT)
                .setValue(COLOR, kind.defaultColor)
                .setValue(HANGING, false)
                .setValue(FACING, Direction.NORTH)
                .setValue(SYNC, true)
                .setValue(POWERED, true)
                .setValue(WALL, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(MODE, COLOR, HANGING, FACING, SYNC, POWERED, WALL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        if (kind == Kind.CAMERA && face.getAxis().isHorizontal()) {
            // contre un mur : la caméra regarde à l'opposé du mur
            return defaultBlockState().setValue(WALL, true).setValue(FACING, face);
        }
        boolean hanging = kind.hangable && face == Direction.DOWN;
        return defaultBlockState()
                .setValue(HANGING, hanging)
                .setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (state.getValue(WALL)) return ShapeUtil.rotate(WALL_CAMERA, state.getValue(FACING));
        VoxelShape shape = state.getValue(HANGING) ? kind.ceiling : kind.floor;
        return kind.directional() ? ShapeUtil.rotate(shape, state.getValue(FACING)) : shape;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ClubDeviceBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide || (kind != Kind.SMOKE_MACHINE && kind != Kind.CONFETTI_CANNON && kind != Kind.FLAME_MACHINE
                && kind != Kind.PYRO_FOUNTAIN && kind != Kind.CO2_JET)) return null;
        return createTickerHelper(type, CinemaTV.CLUB_BE.get(),
                (lvl, pos, st, be) -> com.cinematv.client.ClubEffects.tick(lvl, pos, st, be));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState ns, boolean moving) {
        if (!s.is(ns.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof ClubDeviceBlockEntity be)
            for (var it : be.shelf)
                if (!it.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, it.copy());
        super.onRemove(s, level, pos, ns, moving);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if ((kind == Kind.BAR_SHELF || kind == Kind.GLASS_SHELF)
                && !(player.getItemInHand(hand).getItem() instanceof com.cinematv.item.ConfigToolItem)
                && level.getBlockEntity(pos) instanceof ClubDeviceBlockEntity shelf) {
            InteractionResult r = com.cinematv.drink.Shelf.use(shelf, kind == Kind.BAR_SHELF, state.getValue(FACING), player, hand, hit);
            if (r != InteractionResult.PASS) return r;
        }
        if (kind == Kind.COMPUTER && !player.isShiftKeyDown()
                && !(player.getItemInHand(hand).getItem() instanceof com.cinematv.item.ConfigToolItem)) {
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openComputer(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind == Kind.MONITOR && !player.isShiftKeyDown()
                && !(player.getItemInHand(hand).getItem() instanceof com.cinematv.item.ConfigToolItem)) {
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openMonitor(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if ((kind == Kind.NEON_SIGN || kind == Kind.NEON_LOGO) && !player.isShiftKeyDown()
                && !(player.getItemInHand(hand).getItem() instanceof com.cinematv.item.ConfigToolItem)) {
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openNeonSign(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return useDevice(state, level, pos, player, hand, kind == Kind.DJ_BOOTH);
    }

    /**
     * Commun aux appareils : colorant en main = change la couleur directement ;
     * sinon ouvre le menu de réglage. La platine DJ ouvre l'OS de l'écran (accroupi = menu).
     */
    public static InteractionResult useDevice(BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, boolean djBooth) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof com.cinematv.item.ConfigToolItem
                || held.getItem() instanceof com.cinematv.item.SoundToolItem) return InteractionResult.PASS; // l'outil s'en charge
        if (djBooth && !player.isShiftKeyDown()) {
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openDj(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        // Les appareils se règlent depuis l'ordinateur de gestion ou avec l'outil de réglage / l'outil son
        return InteractionResult.PASS;
    }
}
