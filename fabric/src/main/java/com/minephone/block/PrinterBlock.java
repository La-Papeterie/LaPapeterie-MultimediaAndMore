package com.minephone.block;

import com.minephone.network.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Imprimante Wi-Fi : clic droit (propriétaire) pour la connecter à une box ; imprime depuis le PC ou le téléphone. */
public class PrinterBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final Set<GlobalPos> LOADED = ConcurrentHashMap.newKeySet();

    public PrinterBlock(Properties p) {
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
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return Block.box(1, 0, 0, 15, 8, 16);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player p && level.getBlockEntity(pos) instanceof Entity be) {
            be.owner = p.getUUID();
            be.setChanged();
        }
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Entity be && player instanceof ServerPlayer sp) {
            if (be.owner == null) {
                be.owner = player.getUUID();
                be.setChanged();
            }
            CompoundTag t = new CompoundTag(); // tout le monde peut photocopier ; seul le propriétaire règle le Wi-Fi
            t.putBoolean("owner", be.owner.equals(player.getUUID()));
            t.putString("a", "printer_open");
            t.putLong("pos", pos.asLong());
            t.putString("ssid", be.wifi.getString("ssid"));
            t.putBoolean("online", com.minephone.server.ServerWifi.printerBox(level, be) != null);
            Net.toPlayer(sp, t);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState s,
            net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide || type != com.minephone.MinePhone.PRINTER_BE.get() ? null
                : (l, p, st, be) -> ((Entity) be).serverTick();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return Block.box(1, 0, 3, 15, 7, 14);
    }

    /** Photocopie (paquet « printer_copy ») : photo ou page imprimée, ou une page d'un livre de l'inventaire. */
    public static void copy(ServerPlayer p, CompoundTag t) {
        BlockPos pos = BlockPos.of(t.getLong("pos"));
        if (p.distanceToSqr(pos.getCenter()) > 64 || !(p.level().getBlockEntity(pos) instanceof Entity be)) return;
        int slot = t.getInt("slot");
        if (slot < 0 || slot >= p.getInventory().getContainerSize()) return;
        ItemStack src = p.getInventory().getItem(slot), out;
        var photo = com.minephone.MinePhone.PRINT_PHOTO.get();
        var page = com.minephone.MinePhone.PRINT_PAGE.get();
        if (src.is(photo) || src.is(page)) out = src.copyWithCount(1);
        else if (src.is(net.minecraft.world.item.Items.WRITTEN_BOOK) || src.is(net.minecraft.world.item.Items.WRITABLE_BOOK)) {
            var pages = src.getOrCreateTag().getList("pages", net.minecraft.nbt.Tag.TAG_STRING);
            int n = t.getInt("page");
            if (n < 0 || n >= pages.size()) return;
            String text = pages.getString(n);
            if (src.is(net.minecraft.world.item.Items.WRITTEN_BOOK)) {
                var c = Component.Serializer.fromJson(text);
                text = c == null ? text : c.getString();
            }
            String book = src.getOrCreateTag().getString("title");
            out = new ItemStack(page);
            out.getOrCreateTag().putString("text", text.length() > 4000 ? text.substring(0, 4000) : text);
            String title = (book.isEmpty() ? src.getHoverName().getString() : book) + " — p. " + (n + 1);
            out.getOrCreateTag().putString("title", title);
            out.setHoverName(Component.literal(title).withStyle(st -> st.withItalic(false)));
        } else return;
        out.getOrCreateTag().putString("from", p.getGameProfile().getName());
        if (t.getBoolean("bw")) out.getOrCreateTag().putBoolean("bw", true);
        else out.getOrCreateTag().remove("bw");
        int copies = Math.max(1, Math.min(16, t.getInt("copies")));
        for (int i = 0; i < copies; i++) be.print(out.copy());
        p.displayClientMessage(Component.literal("Photocopie : " + copies + " exemplaire" + (copies > 1 ? "s" : "")), true);
    }

    /** Données de l'imprimante : Wi-Fi (box + version de clé) et propriétaire. */
    public static class Entity extends BlockEntity {
        public CompoundTag wifi = new CompoundTag();
        public UUID owner;
        public int printed;

        public Entity(BlockPos pos, BlockState state) {
            super(com.minephone.MinePhone.PRINTER_BE.get(), pos, state);
        }

        // ------------------------------------------------ impression animée
        public static final int JOB_TICKS = 60; // 3 s : la feuille sort petit à petit de la fente
        private final java.util.ArrayDeque<ItemStack> queue = new java.util.ArrayDeque<>();
        /** Heure de jeu du début de la feuille en cours (0 = rien), envoyée aux joueurs pour l'animation. */
        public long jobStart;
        public boolean jobPhoto;
        /** Côté client : feuilles en attente (affichées sur l'écran de l'imprimante). */
        public int queued;

        public int queueSize() {
            return queue.size();
        }

        /** Une feuille de plus à imprimer (les suivantes attendent leur tour). */
        public void print(ItemStack item) {
            queue.add(item);
            if (jobStart == 0) next();
        }

        private void next() {
            if (queue.size() > 64) while (queue.size() > 64) queue.pollLast(); // pas de file sans fin
            ItemStack it = queue.peek();
            jobStart = it == null ? 0 : level.getGameTime();
            jobPhoto = it != null && it.is(com.minephone.MinePhone.PRINT_PHOTO.get());
            if (it != null) sound(snd("start"), 0.4f, 1f); // la feuille est happée
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }

        private static net.minecraft.sounds.SoundEvent snd(String n) {
            return net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new net.minecraft.resources.ResourceLocation(com.minephone.MinePhone.MODID, "printer." + n));
        }

        private void sound(net.minecraft.sounds.SoundEvent e, float vol, float pitch) {
            level.playSound(null, worldPosition, e, net.minecraft.sounds.SoundSource.BLOCKS, vol, pitch);
        }

        void serverTick() {
            if (jobStart == 0 || queue.isEmpty()) return;
            long t = level.getGameTime() - jobStart;
            if (t == 8) sound(snd("printing"), 0.4f, 1f); // chariot, buses et avance du papier (2,6 s)
            if (t < JOB_TICKS) return;
            ItemStack item = queue.poll();
            Direction f = getBlockState().getValue(FACING);
            var ent = new net.minecraft.world.entity.item.ItemEntity(level, worldPosition.getX() + 0.5 + f.getStepX() * 0.45,
                    worldPosition.getY() + 0.2, worldPosition.getZ() + 0.5 + f.getStepZ() * 0.45, item);
            ent.setDeltaMovement(f.getStepX() * 0.05, 0.05, f.getStepZ() * 0.05);
            level.addFreshEntity(ent);
            sound(snd("end"), 0.4f, 1f);
            printed++;
            next();
        }

        @Override
        public CompoundTag getUpdateTag() {
            CompoundTag t = new CompoundTag();
            t.putLong("jobStart", jobStart);
            t.putBoolean("jobPhoto", jobPhoto);
            t.putInt("queued", queue.size());
            t.putInt("printed", printed);
            t.putString("ssid", wifi.getString("ssid"));
            return t;
        }

        @Override
        public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public void setLevel(net.minecraft.world.level.Level lv) {
            super.setLevel(lv);
            if (level != null && !level.isClientSide) LOADED.add(GlobalPos.of(level.dimension(), worldPosition));
        }

        @Override
        public void setRemoved() {
            super.setRemoved();
            if (level != null && !level.isClientSide) LOADED.remove(GlobalPos.of(level.dimension(), worldPosition));
        }

        @Override
        protected void saveAdditional(CompoundTag t) {
            super.saveAdditional(t);
            t.put("wifi", wifi);
            if (owner != null) t.putUUID("owner", owner);
            t.putInt("printed", printed);
            if (!queue.isEmpty()) {
                net.minecraft.nbt.ListTag q = new net.minecraft.nbt.ListTag();
                for (ItemStack it : queue) q.add(it.save(new CompoundTag()));
                t.put("queue", q);
            }
        }

        @Override
        public void load(CompoundTag t) {
            super.load(t);
            wifi = t.getCompound("wifi");
            owner = t.hasUUID("owner") ? t.getUUID("owner") : null;
            printed = t.getInt("printed");
            jobStart = t.getLong("jobStart");
            queue.clear(); // feuilles pas encore sorties (sauvegarde) : elles reprennent au chargement
            for (net.minecraft.nbt.Tag q : t.getList("queue", net.minecraft.nbt.Tag.TAG_COMPOUND)) queue.add(ItemStack.of((CompoundTag) q));
            jobPhoto = t.getBoolean("jobPhoto");
            queued = t.getInt("queued");
        }
    }
}
