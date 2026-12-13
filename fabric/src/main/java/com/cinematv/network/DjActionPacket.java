package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.NetworkEvent;
import com.cinematv.forge.PacketDistributor;

import java.util.function.Supplier;

/**
 * Action ponctuelle de la table DJ : son d'ambiance (pad du sampler) ou déclenchement d'un effet
 * (fumée, confettis, flammes, pyro, CO2, strobos). Client -> serveur, puis relayé à tous les joueurs proches.
 * Le niveau de fumée est en plus mémorisé dans la table.
 */
public record DjActionPacket(BlockPos booth, int action, int value) {
    public static final int SAMPLE = 0, SMOKE_LEVEL = 1, SMOKE_BURST = 2, CONFETTI = 3, FLAMES = 4, PYRO = 5,
            CO2 = 6, STROBE_BLAST = 7, UV = 8, SCREEN_DECK = 9, SMOKE_RANGE = 10,
            /** valeur = platine | marche << 2 | indice de longueur << 3 */ LOOP = 11,
            /** valeur = platine | BPM x10 << 2 */ BPM = 12;

    public static void encode(DjActionPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.booth);
        buf.writeByte(p.action);
        buf.writeVarInt(p.value);
    }

    public static DjActionPacket decode(FriendlyByteBuf buf) {
        return new DjActionPacket(buf.readBlockPos(), buf.readByte(), buf.readVarInt());
    }

    public static void handle(DjActionPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            ServerLevel level = (ServerLevel) sender.level();
            if (!level.isLoaded(p.booth) || sender.distanceToSqr(p.booth.getCenter()) > 48 * 48) return;
            if (!(level.getBlockEntity(p.booth) instanceof ClubDeviceBlockEntity dj) || dj.kind() != ClubDeviceBlock.Kind.DJ_BOOTH) return;
            if (p.action < 0 || p.action > BPM) return;
            if (p.action == LOOP) {
                dj.setLoop(p.value & 3, (p.value >> 2 & 1) != 0, p.value >> 3);
                return; // le son passe par le navigateur du DJ (diffusé à tous) : l'état sert à la synchro et à la reprise
            }
            if (p.action == BPM) {
                dj.setBpm(p.value & 3, p.value >> 2);
                return;
            }
            if (p.action == STROBE_BLAST) {
                dj.setStrobeHold(p.value != 0);
                return;
            }
            if (p.action == SMOKE_RANGE) {
                dj.setSmokeRange(p.value);
                return;
            }
            if (p.action == SCREEN_DECK) {
                dj.setScreenDeck(p.value);
                return;
            }
            if (p.action == SMOKE_LEVEL) {
                dj.setSmokeLevel(p.value);
                return; // synchronisé par la mise à jour du bloc
            }
            if (p.action == UV) {
                dj.setUvLevel(p.value);
                return;
            }
            PacketDistributor.TargetPoint point = new PacketDistributor.TargetPoint(
                    p.booth.getX() + 0.5, p.booth.getY() + 0.5, p.booth.getZ() + 0.5, 128, level.dimension());
            ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point), p);
        } else {
            com.cinematv.Plat.client(() -> () -> com.cinematv.client.DjFx.handle(p));
        }
    }
}
