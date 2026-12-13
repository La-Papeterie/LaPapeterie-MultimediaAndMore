package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : envoie la vidéo d'une platine sur un écran (deck -1 = l'écran reprend son contenu). */
public record DjSendPacket(BlockPos booth, int deck, BlockPos screen) {

    public static void encode(DjSendPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.booth);
        buf.writeVarInt(p.deck + 1);
        buf.writeBlockPos(p.screen);
    }

    public static DjSendPacket decode(FriendlyByteBuf buf) {
        return new DjSendPacket(buf.readBlockPos(), buf.readVarInt() - 1, buf.readBlockPos());
    }

    public static void handle(DjSendPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.booth) || !level.isLoaded(p.screen)) return;
        if (player.distanceToSqr(p.booth.getCenter()) > 32 * 32 || p.screen.distSqr(p.booth) > 64 * 64) return;
        if (!(level.getBlockEntity(p.booth) instanceof ClubDeviceBlockEntity dj) || dj.kind() != ClubDeviceBlock.Kind.DJ_BOOTH) return;
        if (level.getBlockEntity(p.screen) instanceof ScreenBlockEntity s) {
            s.setSource(p.booth, Math.min(p.deck, 2));
        }
    }
}
