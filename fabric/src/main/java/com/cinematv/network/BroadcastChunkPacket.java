package com.cinematv.network;

import com.cinematv.client.BroadcastManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;
import com.cinematv.forge.PacketDistributor;

import java.util.function.Supplier;

/**
 * Un morceau du flux de diffusion d'une source (SmartScreen = emplacement 0, platines = 1..3) :
 * image JPEG (kind 0, éventuellement en plusieurs morceaux) ou son ADPCM (kind 1, un bloc de 20 ms).
 * Le serveur relaie le morceau aux joueurs proches, qui le réassemblent.
 */
public record BroadcastChunkPacket(BlockPos pos, int slot, byte kind, int streamId, int chunkIdx, int chunkCount, byte[] data) {

    public static void encode(BroadcastChunkPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeByte(p.slot);
        buf.writeByte(p.kind);
        buf.writeVarInt(p.streamId);
        buf.writeVarInt(p.chunkIdx);
        buf.writeVarInt(p.chunkCount);
        buf.writeByteArray(p.data);
    }

    public static BroadcastChunkPacket decode(FriendlyByteBuf buf) {
        return new BroadcastChunkPacket(buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readByteArray(96 * 1024));
    }

    public static void handle(BroadcastChunkPacket p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        ServerPlayer sender = c.getSender();
        if (sender != null) {
            // Serveur : relais aux joueurs proches de la source (sauf l'émetteur)
            if (p.data.length > 64 * 1024 || p.slot < 0 || p.slot > 3) return;
            if (sender.distanceToSqr(p.pos.getCenter()) > 160 * 160) return;
            ServerLevel level = (ServerLevel) sender.level();
            PacketDistributor.TargetPoint point = new PacketDistributor.TargetPoint(
                    sender, p.pos.getX() + 0.5, p.pos.getY() + 0.5, p.pos.getZ() + 0.5, 128, level.dimension());
            ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point), p);
        } else {
            com.cinematv.Plat.client(() -> () -> BroadcastManager.get().receive(p));
        }
    }
}
