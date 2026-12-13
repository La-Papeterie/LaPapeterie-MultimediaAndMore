package com.cinematv.drink;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/** Objets posés sur un bloc : 4 emplacements, un par coin, pour des verres ou des bouteilles. */
public class GlassBlockEntity extends BlockEntity {
    public static final int MAX = 4;
    private final ItemStack[] slots = new ItemStack[MAX];

    public GlassBlockEntity(BlockPos pos, BlockState s) {
        super(com.cinematv.CinemaTV.GLASS_BE.get(), pos, s);
        Arrays.fill(slots, ItemStack.EMPTY);
    }

    public int count() {
        int n = 0;
        for (ItemStack s : slots) if (!s.isEmpty()) n++;
        return n;
    }

    public ItemStack get(int i) {
        return slots[i];
    }

    public boolean isGlass(int i) {
        return slots[i].getItem() instanceof GlassItem;
    }

    public GlassContents glass(int i) {
        return GlassItem.contents(slots[i]);
    }

    public void setGlass(int i, GlassContents c) {
        GlassItem.setContents(slots[i], c);
        changed();
    }

    public void put(int i, ItemStack s) {
        slots[i] = s;
        changed();
    }

    public ItemStack take(int i) {
        ItemStack s = slots[i];
        slots[i] = ItemStack.EMPTY;
        changed();
        return s;
    }

    /** Coin i (x, z dans le bloc), assez proche du centre pour tenir sur une petite table. */
    public static double[] spot(int i) {
        return new double[]{(i & 1) == 0 ? 0.31 : 0.69, i < 2 ? 0.31 : 0.69};
    }

    /** Emplacement le plus proche du point visé : libre ({@code free}) ou occupé ; -1 si aucun. */
    public int nearest(Vec3 hit, boolean free) {
        int best = -1;
        double bd = 1e9;
        for (int i = 0; i < MAX; i++) {
            if (slots[i].isEmpty() != free) continue;
            double[] c = spot(i);
            double dx = hit.x - (worldPosition.getX() + c[0]), dz = hit.z - (worldPosition.getZ() + c[1]);
            double d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    public void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        ListTag l = new ListTag();
        for (int i = 0; i < MAX; i++) {
            if (slots[i].isEmpty()) continue;
            CompoundTag it = slots[i].save(new CompoundTag());
            it.putByte("Slot", (byte) i);
            l.add(it);
        }
        t.put("Items", l);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        Arrays.fill(slots, ItemStack.EMPTY);
        for (Tag x : t.getList("Items", Tag.TAG_COMPOUND)) {
            CompoundTag it = (CompoundTag) x;
            int i = it.getByte("Slot");
            if (i >= 0 && i < MAX) slots[i] = ItemStack.of(it);
        }
        // Anciennes sauvegardes (1.10.0) : liste de verres
        ListTag old = t.getList("glasses", Tag.TAG_COMPOUND);
        for (int i = 0; i < old.size() && i < MAX; i++) {
            ItemStack g = new ItemStack(com.cinematv.CinemaTV.GLASS_ITEM.get());
            GlassItem.setContents(g, GlassContents.load(old.getCompound(i)));
            slots[i] = g;
        }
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
