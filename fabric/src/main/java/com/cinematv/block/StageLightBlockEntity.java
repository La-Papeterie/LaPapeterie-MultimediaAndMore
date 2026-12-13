package com.cinematv.block;

import com.cinematv.CinemaTV;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Projecteur : nom personnalisable ; le reste (lien vers l'écran, faisceau) vit côté client. */
public class StageLightBlockEntity extends BlockEntity implements NamedDevice {
    public static final int BEAM_LENGTH = 12;

    private String deviceName = "";

    // Côté client uniquement
    public BlockPos linkedScreen;
    public long nextLinkCheck;
    public float smoothed;
    public long lastFrameMs;

    public StageLightBlockEntity(BlockPos pos, BlockState state) {
        super(CinemaTV.STAGE_LIGHT_BE.get(), pos, state);
    }

    @Override
    public String getDeviceName() {
        return deviceName;
    }

    @Override
    public void setDeviceName(String name) {
        deviceName = NamedDevice.clean(name);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!deviceName.isEmpty()) tag.putString("DevName", deviceName);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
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
        return new AABB(worldPosition).inflate(3, BEAM_LENGTH, 3);
    }
}
