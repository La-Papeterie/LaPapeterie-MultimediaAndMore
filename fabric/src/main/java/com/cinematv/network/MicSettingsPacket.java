package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.SoundFx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : réglages du micro d'une table DJ (volume, EQ, écho, réverbe). */
public record MicSettingsPacket(BlockPos pos, SoundFx fx) {
    public static void encode(MicSettingsPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        p.fx.write(buf);
    }

    public static MicSettingsPacket decode(FriendlyByteBuf buf) {
        return new MicSettingsPacket(buf.readBlockPos(), SoundFx.read(buf));
    }

    public static void handle(MicSettingsPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 160 * 160) return;
        if (level.getBlockEntity(p.pos) instanceof ClubDeviceBlockEntity dj && dj.kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            dj.setMicFx(p.fx);
        }
    }
}
