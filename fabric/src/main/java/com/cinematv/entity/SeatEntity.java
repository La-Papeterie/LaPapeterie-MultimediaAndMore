package com.cinematv.entity;

import com.cinematv.CinemaTV;
import com.cinematv.block.DecorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Entité invisible sur laquelle le joueur "s'assoit". Disparaît dès qu'il se lève ou que le siège est cassé. */
public class SeatEntity extends Entity {

    public SeatEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Assoit le joueur sur le siège en pos (hauteur de l'assise en blocs). */
    public static boolean sit(Level level, BlockPos pos, Player player, double seatHeight, Direction facing) {
        if (player.isPassenger()) return false;
        boolean taken = !level.getEntitiesOfClass(SeatEntity.class, new net.minecraft.world.phys.AABB(pos)).isEmpty();
        if (taken) return false;
        SeatEntity seat = new SeatEntity(CinemaTV.SEAT.get(), level);
        seat.setPos(pos.getX() + 0.5, pos.getY() + seatHeight, pos.getZ() + 0.5);
        seat.setYRot(facing.toYRot());
        level.addFreshEntity(seat);
        player.setYRot(facing.toYRot());
        player.setYHeadRot(facing.toYRot());
        return player.startRiding(seat);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (getPassengers().isEmpty()
                || !(level().getBlockState(blockPosition()).getBlock() instanceof DecorBlock))) {
            ejectPassengers();
            discard();
        }
    }

    @Override
    public double getPassengersRidingOffset() {
        // Le joueur assis a les cuisses ~0,625 au-dessus de ses pieds, et Minecraft le décale déjà de -0,35.
        return -0.275;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
