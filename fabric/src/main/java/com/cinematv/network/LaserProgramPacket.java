package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : programme manuel d'un laser (forme + mouvements). */
public record LaserProgramPacket(BlockPos pos, CompoundTag program) {
    public static void encode(LaserProgramPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeNbt(p.program);
    }

    public static LaserProgramPacket decode(FriendlyByteBuf buf) {
        return new LaserProgramPacket(buf.readBlockPos(), buf.readNbt());
    }

    public static void handle(LaserProgramPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null || p.program == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 160 * 160) return;
        if (level.getBlockEntity(p.pos) instanceof ClubDeviceBlockEntity be
                && (be.kind() == ClubDeviceBlock.Kind.LASER || be.kind() == ClubDeviceBlock.Kind.CEILING_LASER)) {
            be.setLaserProgram(p.program);
        }
    }
}
