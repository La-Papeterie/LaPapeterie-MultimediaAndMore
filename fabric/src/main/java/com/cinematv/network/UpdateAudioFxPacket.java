package com.cinematv.network;

import com.cinematv.block.ScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : effets audio d'un écran (égaliseur, réverbération, vitesse). */
public record UpdateAudioFxPacket(BlockPos pos, int[] eq, int reverb, int speed) {

    public static void encode(UpdateAudioFxPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeVarIntArray(p.eq);
        buf.writeVarInt(p.reverb);
        buf.writeVarInt(p.speed);
    }

    public static UpdateAudioFxPacket decode(FriendlyByteBuf buf) {
        return new UpdateAudioFxPacket(buf.readBlockPos(), buf.readVarIntArray(ScreenBlockEntity.EQ_BANDS.length),
                buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(UpdateAudioFxPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 64 * 64) return;
        if (level.getBlockEntity(p.pos) instanceof ScreenBlockEntity be) {
            be.setFx(p.eq, p.reverb, p.speed);
        }
    }
}
