package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : texte, pictogramme et taille d'une enseigne néon. */
public record NeonSignPacket(BlockPos pos, String text, int icon, int size) {
    public static void encode(NeonSignPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeUtf(p.text, 64);
        buf.writeVarInt(p.icon);
        buf.writeVarInt(p.size);
    }

    public static NeonSignPacket decode(FriendlyByteBuf buf) {
        return new NeonSignPacket(buf.readBlockPos(), buf.readUtf(64), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(NeonSignPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 160 * 160) return;
        if (level.getBlockEntity(p.pos) instanceof ClubDeviceBlockEntity be && (be.kind() == ClubDeviceBlock.Kind.NEON_SIGN || be.kind() == ClubDeviceBlock.Kind.NEON_LOGO)) {
            be.setNeon(p.text, p.icon, p.size);
        }
    }
}
