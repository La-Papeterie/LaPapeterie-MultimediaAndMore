package com.cinematv.network;

import com.cinematv.block.NamedDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : nouveau nom d'un appareil (depuis l'ordinateur de gestion). */
public record RenameDevicePacket(BlockPos pos, String name) {

    public static void encode(RenameDevicePacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeUtf(p.name, NamedDevice.MAX_NAME * 4);
    }

    public static RenameDevicePacket decode(FriendlyByteBuf buf) {
        return new RenameDevicePacket(buf.readBlockPos(), buf.readUtf(NamedDevice.MAX_NAME * 4));
    }

    public static void handle(RenameDevicePacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 64 * 64) return;
        if (level.getBlockEntity(p.pos) instanceof NamedDevice n) n.setDeviceName(p.name);
    }
}
