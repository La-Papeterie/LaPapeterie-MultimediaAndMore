package com.cinematv.network;

import com.cinematv.entity.ClubNpc;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : réglages d'un membre du personnel (outil de réglage en main, ou opérateur). */
public record NpcPacket(int entity, CompoundTag settings) {
    public static void encode(NpcPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entity);
        buf.writeNbt(p.settings);
    }

    public static NpcPacket decode(FriendlyByteBuf buf) {
        return new NpcPacket(buf.readVarInt(), buf.readNbt());
    }

    public static void handle(NpcPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer pl = ctx.get().getSender();
        if (pl == null || p.settings == null) return;
        if (!(pl.level().getEntity(p.entity) instanceof ClubNpc n) || n.distanceToSqr(pl) > 16 * 16) return;
        boolean tool = pl.getMainHandItem().getItem() instanceof com.cinematv.item.ConfigToolItem
                || pl.getOffhandItem().getItem() instanceof com.cinematv.item.ConfigToolItem;
        if (!tool && !pl.hasPermissions(2)) return;
        n.applySettings(p.settings);
    }
}
