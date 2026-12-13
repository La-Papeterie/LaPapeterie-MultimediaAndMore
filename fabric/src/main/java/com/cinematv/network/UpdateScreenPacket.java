package com.cinematv.network;

import com.cinematv.block.ScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : nouveaux réglages d'un écran (URL, taille, volume, allumé). */
public record UpdateScreenPacket(BlockPos pos, String url, int width, int height, int volume, boolean powered) {

    public static void encode(UpdateScreenPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeUtf(p.url, ScreenBlockEntity.MAX_URL);
        buf.writeVarInt(p.width);
        buf.writeVarInt(p.height);
        buf.writeVarInt(p.volume);
        buf.writeBoolean(p.powered);
    }

    public static UpdateScreenPacket decode(FriendlyByteBuf buf) {
        return new UpdateScreenPacket(buf.readBlockPos(), buf.readUtf(ScreenBlockEntity.MAX_URL),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(UpdateScreenPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos)) return;
        // Il faut être assez près de l'écran pour le contrôler.
        if (player.distanceToSqr(p.pos.getCenter()) > 64 * 64) return;
        if (level.getBlockEntity(p.pos) instanceof ScreenBlockEntity be) {
            be.apply(p.url, p.width, p.height, p.volume, p.powered, player.getUUID());
        }
    }
}
