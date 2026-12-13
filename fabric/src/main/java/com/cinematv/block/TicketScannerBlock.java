package com.cinematv.block;

import com.cinematv.item.TicketItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.time.LocalDate;

/**
 * Validateur : clic droit avec un ticket ou une carte d'abonnement valide = bip vert et signal redstone (fort, de tous côtés) pendant 3 s
 * (pour ouvrir une porte, un portillon…). Ticket expiré ou absent = bip rouge.
 */
public class TicketScannerBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");
    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);

    public TicketScannerBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, POWERED);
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

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(held.getItem() instanceof TicketItem)) {
            player.displayClientMessage(Component.literal("§cPrésente ton ticket d'entrée"), true);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 1f, 0.5f);
            return InteractionResult.CONSUME;
        }
        long now = level.getDayTime();
        boolean ok = TicketItem.valid(held, now);
        String why = ok ? "" : TicketItem.refusal(held, now);
        if (held.getItem() instanceof com.cinematv.item.SubscriptionCardItem && level.getServer() != null) {
            // Abonnement : c'est l'abonnement payé qui compte, pas la date imprimée
            var sub = com.cinematv.shop.Subscriptions.get(level.getServer()).find(com.cinematv.item.SubscriptionCardItem.subId(held));
            ok = sub != null && now < sub.paidUntil;
            why = sub == null ? "Abonnement inconnu" : "Abonnement impayé ou résilié";
            if (ok && player instanceof net.minecraft.server.level.ServerPlayer sp) com.cinematv.shop.Subscriptions.refreshCards(sp, sub);
        }
        if (ok) {
            String h = TicketItem.holder(held);
            player.displayClientMessage(Component.literal("§a✔ Ticket valide" + (h.isEmpty() ? "" : " — bienvenue " + h) + " !"), true);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 1f, 1.6f);
            level.setBlock(pos, state.setValue(POWERED, true), Block.UPDATE_ALL);
            updateNeighbours(level, pos, state);
            level.scheduleTick(pos, this, 60);
        } else {
            player.displayClientMessage(Component.literal("§c✖ " + why), true);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 1f, 0.5f);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource rnd) {
        if (state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, false), Block.UPDATE_ALL);
            updateNeighbours(level, pos, state);
        }
    }

    /** Le signal traverse aussi les blocs voisins (porte, piston ou lampe collés au bloc support). */
    private void updateNeighbours(Level level, BlockPos pos, BlockState state) {
        level.updateNeighborsAt(pos, this);
        for (Direction d : Direction.values()) level.updateNeighborsAt(pos.relative(d), this);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return state.getValue(POWERED) ? 15 : 0;
    }
}
