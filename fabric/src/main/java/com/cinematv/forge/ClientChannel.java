package com.cinematv.forge;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Partie client de SimpleChannel (jamais chargée sur un serveur dédié). */
final class ClientChannel {
    private ClientChannel() {}

    static <M> void register(SimpleChannel.Msg<M> m) {
        ClientPlayNetworking.registerGlobalReceiver(m.id(), (mc, h, buf, rs) -> {
            M msg = m.dec().apply(buf);
            NetworkEvent.Context c = new NetworkEvent.Context(null, mc, NetworkDirection.PLAY_TO_CLIENT);
            m.handler().accept(msg, () -> c);
        });
    }

    static void send(ResourceLocation id, FriendlyByteBuf b) { ClientPlayNetworking.send(id, b); }
}
