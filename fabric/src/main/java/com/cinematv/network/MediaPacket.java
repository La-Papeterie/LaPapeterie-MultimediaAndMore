package com.cinematv.network;

import com.cinematv.media.MediaStore;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/**
 * Médiathèque du serveur (fichiers importés : musiques, vidéos, images), dans les deux sens.
 * Client -> serveur : LIST_REQ, UPLOAD (morceau), DOWNLOAD_REQ, DELETE.
 * Serveur -> client : LIST, CHUNK (morceau d'un fichier demandé), INFO (message).
 */
public record MediaPacket(int op, String name, long offset, long total, byte[] data) {
    public static final int LIST_REQ = 0, UPLOAD = 1, DOWNLOAD_REQ = 2, DELETE = 3;
    public static final int LIST = 10, CHUNK = 11, INFO = 12;
    public static final int MAX_CHUNK = 30 * 1024;

    public static MediaPacket simple(int op, String name) {
        return new MediaPacket(op, name, 0, 0, new byte[0]);
    }

    public static void encode(MediaPacket p, FriendlyByteBuf buf) {
        buf.writeByte(p.op);
        buf.writeUtf(p.name, 256);
        buf.writeVarLong(p.offset);
        buf.writeVarLong(p.total);
        buf.writeByteArray(p.data);
    }

    public static MediaPacket decode(FriendlyByteBuf buf) {
        return new MediaPacket(buf.readByte(), buf.readUtf(256), buf.readVarLong(), buf.readVarLong(), buf.readByteArray(64 * 1024));
    }

    public static void handle(MediaPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            MediaStore.handle(sender, p);
        } else {
            com.cinematv.Plat.client(() -> () -> com.cinematv.client.MediaCache.get().handle(p));
        }
    }
}
