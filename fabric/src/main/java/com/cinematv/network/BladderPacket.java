package com.cinematv.network;

import net.minecraft.network.FriendlyByteBuf;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : niveau de la vessie (jauge du HUD). */
public record BladderPacket(float level, boolean active) {
    public static void encode(BladderPacket p, FriendlyByteBuf buf) {
        buf.writeFloat(p.level);
        buf.writeBoolean(p.active);
    }

    public static BladderPacket decode(FriendlyByteBuf buf) {
        return new BladderPacket(buf.readFloat(), buf.readBoolean());
    }

    public static void handle(BladderPacket p, Supplier<NetworkEvent.Context> ctx) {
        com.cinematv.client.BladderHud.level = p.level;
        com.cinematv.client.BladderHud.active = p.active;
    }
}
