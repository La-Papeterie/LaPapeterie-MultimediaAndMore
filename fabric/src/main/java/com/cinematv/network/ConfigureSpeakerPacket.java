package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.SoundFx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : volume, zone de diffusion (O, E, N, S, bas, haut), fondu et effets d'une enceinte. */
public record ConfigureSpeakerPacket(BlockPos pos, int volume, int[] zone, int fade, SoundFx fx) {

    public static void encode(ConfigureSpeakerPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeVarInt(p.volume);
        for (int i = 0; i < 6; i++) buf.writeByte(p.zone[i]);
        buf.writeByte(p.fade);
        p.fx.write(buf);
    }

    public static ConfigureSpeakerPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int vol = buf.readVarInt();
        int[] z = new int[6];
        for (int i = 0; i < 6; i++) z[i] = buf.readByte();
        int fade = buf.readByte();
        return new ConfigureSpeakerPacket(pos, vol, z, fade, SoundFx.read(buf));
    }

    public static void handle(ConfigureSpeakerPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        // Réglable à distance depuis l'ordinateur de gestion : on limite juste à la zone chargée proche
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 160 * 160) return;
        if (level.getBlockEntity(p.pos) instanceof ClubDeviceBlockEntity be && be.kind().isSpeaker()) {
            be.setSound(p.volume, p.zone, p.fade, p.fx);
        }
    }
}
