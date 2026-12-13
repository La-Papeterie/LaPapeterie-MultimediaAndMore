package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : réglages d'une platine (deck 0/1) ou du crossfader (deck -1). */
public record DjUpdatePacket(BlockPos pos, int deck, String url, int volume, boolean clean, int crossfader,
                             int speed, com.cinematv.block.SoundFx fx) {

    public DjUpdatePacket(BlockPos pos, int deck, String url, int volume, boolean clean, int crossfader) {
        this(pos, deck, url, volume, clean, crossfader, 100, null);
    }

    public static void encode(DjUpdatePacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeVarInt(p.deck + 1);
        buf.writeUtf(p.url, ScreenBlockEntity.MAX_URL);
        buf.writeVarInt(p.volume);
        buf.writeBoolean(p.clean);
        buf.writeVarInt(p.crossfader);
        buf.writeVarInt(p.speed);
        buf.writeBoolean(p.fx != null);
        if (p.fx != null) p.fx.write(buf);
    }

    public static DjUpdatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int deck = buf.readVarInt() - 1;
        String url = buf.readUtf(ScreenBlockEntity.MAX_URL);
        int vol = buf.readVarInt();
        boolean clean = buf.readBoolean();
        int cross = buf.readVarInt();
        int speed = buf.readVarInt();
        com.cinematv.block.SoundFx fx = buf.readBoolean() ? com.cinematv.block.SoundFx.read(buf) : null;
        return new DjUpdatePacket(pos, deck, url, vol, clean, cross, speed, fx);
    }

    public static void handle(DjUpdatePacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 32 * 32) return;
        if (level.getBlockEntity(p.pos) instanceof ClubDeviceBlockEntity dj && dj.kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            int speed = p.fx == null && p.speed == 100 && p.deck >= 0 && p.deck < 3 ? dj.deckSpeed[p.deck] : p.speed;
            dj.setDeck(p.deck, p.url, p.volume, p.clean, p.crossfader, player.getUUID(), speed, p.fx);
        }
    }
}
