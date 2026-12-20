package com.minephone.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Cadre photo mural : affiche une photo ou une vidéo imprimée, à la taille choisie (comme les écrans).
 * Clic droit avec une impression = la poser (l'ancienne revient), main vide = la reprendre, accroupi main vide = taille.
 */
public class PhotoFrameBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final int MAX_SIZE = 8;
    private static final VoxelShape NORTH = Block.box(0, 0, 15, 16, 16, 16);
    private static final VoxelShape SOUTH = Block.box(0, 0, 0, 16, 16, 1);
    private static final VoxelShape EAST = Block.box(0, 0, 0, 1, 16, 16);
    private static final VoxelShape WEST = Block.box(15, 0, 0, 16, 16, 16);

    public PhotoFrameBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (s.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> NORTH;
        };
    }

    @Override
    @SuppressWarnings("deprecation")
    public RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE; // tout est dessiné par le rendu du cadre (il dépasse du bloc)
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new Entity(pos, s);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof Entity e)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty() && player.isShiftKeyDown()) {
            if (level.isClientSide) com.minephone.Plat.client(() -> () -> com.minephone.client.FrameSizeScreen.open(pos, e.width, e.height));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (held.is(com.minephone.MinePhone.PRINT_PHOTO.get())) {
            if (!level.isClientSide) {
                ItemStack old = e.photo;
                e.photo = held.split(1);
                if (!old.isEmpty() && !player.getInventory().add(old)) player.drop(old, false);
                e.sync();
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (held.isEmpty() && !e.photo.isEmpty()) {
            if (!level.isClientSide) {
                player.setItemInHand(hand, e.photo);
                e.photo = ItemStack.EMPTY;
                e.sync();
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) player.displayClientMessage(Component.literal("Clic droit avec une photo ou une vidéo imprimée pour l'encadrer (accroupi : taille)"), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState n, boolean moved) {
        if (!s.is(n.getBlock()) && level.getBlockEntity(pos) instanceof Entity e && !e.photo.isEmpty())
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), e.photo); // l'impression n'est jamais perdue
        super.onRemove(s, level, pos, n, moved);
    }

    /** Taille demandée depuis l'écran de réglage (paquet « frame_size »). */
    public static void size(ServerPlayer p, CompoundTag t) {
        BlockPos pos = BlockPos.of(t.getLong("pos"));
        if (p.distanceToSqr(pos.getCenter()) > 64 || !(p.level().getBlockEntity(pos) instanceof Entity e)) return;
        e.width = Mth.clamp(t.getInt("w"), 1, MAX_SIZE);
        e.height = Mth.clamp(t.getInt("h"), 1, MAX_SIZE);
        e.sync();
    }

    public static class Entity extends BlockEntity {
        public int width = 1, height = 1;
        public ItemStack photo = ItemStack.EMPTY;

        public Entity(BlockPos pos, BlockState s) {
            super(com.minephone.MinePhone.FRAME_BE.get(), pos, s);
        }

        /** Identifiant de la photo ou vidéo encadrée (0 = vide). */
        public long pid() {
            return photo.hasTag() ? photo.getTag().getLong("pid") : 0;
        }

        void sync() {
            setChanged();
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }

        @Override
        protected void saveAdditional(CompoundTag t) {
            t.putInt("W", width);
            t.putInt("H", height);
            if (!photo.isEmpty()) t.put("Photo", photo.save(new CompoundTag()));
        }

        @Override
        public void load(CompoundTag t) {
            super.load(t);
            width = t.contains("W") ? Mth.clamp(t.getInt("W"), 1, MAX_SIZE) : 1;
            height = t.contains("H") ? Mth.clamp(t.getInt("H"), 1, MAX_SIZE) : 1;
            photo = t.contains("Photo") ? ItemStack.of(t.getCompound("Photo")) : ItemStack.EMPTY;
        }

        @Override
        public CompoundTag getUpdateTag() {
            return saveWithoutMetadata();
        }

        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }
}
