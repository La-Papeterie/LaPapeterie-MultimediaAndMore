package com.cinematv.block;

import com.cinematv.CinemaTV;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Données d'un "Screen" : taille de l'image et table DJ source (null = la plus proche). */
public class VideoScreenBlockEntity extends BlockEntity implements NamedDevice {
    public static final int MAX_SIZE = 32;

    public int width = 6, height = 3;
    public BlockPos booth;
    private String deviceName = "";
    /** Côté client : table trouvée automatiquement (revérifiée de temps en temps). */
    public BlockPos autoBooth;
    public long nextAutoCheck;

    public VideoScreenBlockEntity(BlockPos pos, BlockState state) {
        super(CinemaTV.VIDEO_SCREEN_BE.get(), pos, state);
    }

    @Override
    public String getDeviceName() {
        return deviceName;
    }

    @Override
    public void setDeviceName(String name) {
        deviceName = NamedDevice.clean(name);
        changed();
    }

    public void configure(int w, int h, BlockPos booth) {
        width = Mth.clamp(w, 1, MAX_SIZE);
        height = Mth.clamp(h, 1, MAX_SIZE);
        this.booth = booth == null ? null : booth.immutable();
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("W", width);
        tag.putInt("H", height);
        if (booth != null) tag.putLong("Booth", booth.asLong());
        if (!deviceName.isEmpty()) tag.putString("DevName", deviceName);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        width = tag.contains("W") ? Mth.clamp(tag.getInt("W"), 1, MAX_SIZE) : 6;
        height = tag.contains("H") ? Mth.clamp(tag.getInt("H"), 1, MAX_SIZE) : 3;
        booth = tag.contains("Booth") ? BlockPos.of(tag.getLong("Booth")) : null;
        deviceName = NamedDevice.clean(tag.getString("DevName"));
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(MAX_SIZE / 2.0 + 1, 0, MAX_SIZE / 2.0 + 1).expandTowards(0, MAX_SIZE, 0);
    }
}
