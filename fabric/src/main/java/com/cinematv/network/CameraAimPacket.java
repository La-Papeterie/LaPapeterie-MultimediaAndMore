package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : orientation d'une caméra pilotée depuis un moniteur (visible par tous). */
public record CameraAimPacket(BlockPos pos, float yaw, float pitch) {

    public static void encode(CameraAimPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeFloat(p.yaw);
        buf.writeFloat(p.pitch);
    }

    public static CameraAimPacket decode(FriendlyByteBuf buf) {
        return new CameraAimPacket(buf.readBlockPos(), buf.readFloat(), buf.readFloat());
    }

    public static void handle(CameraAimPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null || !Float.isFinite(p.yaw) || !Float.isFinite(p.pitch)) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 96 * 96) return;
        if (level.getBlockEntity(p.pos) instanceof ClubDeviceBlockEntity be && be.kind() == ClubDeviceBlock.Kind.CAMERA) {
            be.setAim(p.yaw, p.pitch);
        }
    }
}
