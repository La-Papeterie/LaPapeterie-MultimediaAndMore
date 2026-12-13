package com.cinematv.network;

import com.cinematv.item.ConfigToolItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : réglages enregistrés dans l'outil tenu en main. */
public record ConfigureToolPacket(InteractionHand hand, int color, int mode, boolean sync) {

    public static void encode(ConfigureToolPacket p, FriendlyByteBuf buf) {
        buf.writeEnum(p.hand);
        buf.writeVarInt(p.color);
        buf.writeVarInt(p.mode);
        buf.writeBoolean(p.sync);
    }

    public static ConfigureToolPacket decode(FriendlyByteBuf buf) {
        return new ConfigureToolPacket(buf.readEnum(InteractionHand.class), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(ConfigureToolPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        ItemStack stack = player.getItemInHand(p.hand);
        if (stack.getItem() instanceof ConfigToolItem) {
            ConfigToolItem.set(stack, p.color, p.mode, p.sync);
        }
    }
}
