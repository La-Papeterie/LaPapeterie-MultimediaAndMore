package com.cinematv.network;

import com.cinematv.CinemaTV;
import com.cinematv.block.TicketMachineBlockEntity;
import com.cinematv.item.TicketItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * Client -> serveur : réglages du distributeur (op 0), ou impression d'un ticket personnalisé (op 1 :
 * titulaire + dates). Réservé au joueur qui tient l'outil de réglage.
 */
public record TicketMachinePacket(BlockPos pos, int op, String event, int price, int days, String holder, String from, String until) {

    public static void encode(TicketMachinePacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeByte(p.op);
        buf.writeUtf(p.event, 64);
        buf.writeVarInt(p.price);
        buf.writeVarInt(p.days);
        buf.writeUtf(p.holder, 64);
        buf.writeUtf(p.from, 16);
        buf.writeUtf(p.until, 16);
    }

    public static TicketMachinePacket decode(FriendlyByteBuf buf) {
        return new TicketMachinePacket(buf.readBlockPos(), buf.readByte(), buf.readUtf(64), buf.readVarInt(), buf.readVarInt(),
                buf.readUtf(64), buf.readUtf(16), buf.readUtf(16));
    }

    public static void handle(TicketMachinePacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 16 * 16) return;
        boolean tool = player.getMainHandItem().getItem() instanceof com.cinematv.item.ConfigToolItem
                || player.getOffhandItem().getItem() instanceof com.cinematv.item.ConfigToolItem;
        if (!tool || !(level.getBlockEntity(p.pos) instanceof TicketMachineBlockEntity m)) return;
        if (p.op != 1) return;
        int days;
        try {
            days = Math.max(1, Math.min(3650, Integer.parseInt(p.until.trim())));
        } catch (NumberFormatException e) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("§cDurée invalide"), true);
            return;
        }
        long now = level.getDayTime();
        var s = TicketItem.make(CinemaTV.ENTRY_TICKET.get(), p.holder, m.company(), p.event.isEmpty() ? m.event : p.event, 0, now, now + days * 24000L);
        if (!player.addItem(s)) player.drop(s, false);
    }
}
