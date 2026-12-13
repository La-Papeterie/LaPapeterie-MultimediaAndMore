package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : caméra affichée en permanence sur un moniteur (null = aucune). */
public record MonitorLinkPacket(BlockPos monitor, BlockPos camera) {

    public static void encode(MonitorLinkPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.monitor);
        buf.writeBoolean(p.camera != null);
        if (p.camera != null) buf.writeBlockPos(p.camera);
    }

    public static MonitorLinkPacket decode(FriendlyByteBuf buf) {
        BlockPos m = buf.readBlockPos();
        return new MonitorLinkPacket(m, buf.readBoolean() ? buf.readBlockPos() : null);
    }

    public static void handle(MonitorLinkPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.monitor) || player.distanceToSqr(p.monitor.getCenter()) > 32 * 32) return;
        if (p.camera != null && p.camera.distSqr(p.monitor) > 64 * 64) return;
        if (level.getBlockEntity(p.monitor) instanceof ClubDeviceBlockEntity be && be.kind() == ClubDeviceBlock.Kind.MONITOR) {
            be.setLinkedCamera(p.camera);
        }
    }
}
