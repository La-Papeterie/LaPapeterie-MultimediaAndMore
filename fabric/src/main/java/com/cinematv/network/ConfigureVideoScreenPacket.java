package com.cinematv.network;

import com.cinematv.block.VideoScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : taille d'un "Screen" et table DJ source (absente = la plus proche). */
public record ConfigureVideoScreenPacket(BlockPos pos, int width, int height, BlockPos booth) {

    public static void encode(ConfigureVideoScreenPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeVarInt(p.width);
        buf.writeVarInt(p.height);
        buf.writeBoolean(p.booth != null);
        if (p.booth != null) buf.writeBlockPos(p.booth);
    }

    public static ConfigureVideoScreenPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int w = buf.readVarInt(), h = buf.readVarInt();
        BlockPos booth = buf.readBoolean() ? buf.readBlockPos() : null;
        return new ConfigureVideoScreenPacket(pos, w, h, booth);
    }

    public static void handle(ConfigureVideoScreenPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 64 * 64) return;
        if (level.getBlockEntity(p.pos) instanceof VideoScreenBlockEntity be) be.configure(p.width, p.height, p.booth);
    }
}
