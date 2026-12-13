package com.cinematv.network;

import com.cinematv.item.MicrophoneItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;
import com.cinematv.forge.PacketDistributor;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Micro tendu vers la foule (clic gauche maintenu) : client -> serveur, puis relayé à tous les joueurs
 * pour qu'ils voient le geste. Pendant ce temps, la voix des joueurs devant le micro passe dans les enceintes.
 */
public record MicCrowdPacket(UUID player, boolean on) {
    public static void encode(MicCrowdPacket p, FriendlyByteBuf buf) {
        buf.writeUUID(p.player);
        buf.writeBoolean(p.on);
    }

    public static MicCrowdPacket decode(FriendlyByteBuf buf) {
        return new MicCrowdPacket(buf.readUUID(), buf.readBoolean());
    }

    public static void handle(MicCrowdPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            boolean on = p.on && sender.getMainHandItem().getItem() instanceof MicrophoneItem;
            if (on) MicrophoneItem.CROWD.add(sender.getUUID());
            else MicrophoneItem.CROWD.remove(sender.getUUID());
            ModNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), new MicCrowdPacket(sender.getUUID(), on));
        } else {
            if (p.on) MicrophoneItem.CROWD.add(p.player);
            else MicrophoneItem.CROWD.remove(p.player);
        }
    }
}
