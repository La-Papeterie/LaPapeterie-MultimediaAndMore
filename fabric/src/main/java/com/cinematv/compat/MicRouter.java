package com.cinematv.compat;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.item.MicLink;
import com.cinematv.item.MicrophoneItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Côté serveur : pour chaque joueur qui parle dans un micro, la source sonore qui va diffuser sa voix
 * (table DJ la plus proche, sinon SmartScreen allumé le plus proche, à 48 blocs max). Recalculé sur le fil
 * principal (toutes les 10 ticks) ; lu par le fil de Simple Voice Chat.
 */
public final class MicRouter {
    public static final int MIC_SLOT = 4;
    private static final double RANGE = 48;
    public static final Map<UUID, BlockPos> TARGET = new ConcurrentHashMap<>();
    /** Position du joueur (pour envoyer sa voix aux joueurs proches de la source). */
    public static final Map<UUID, ServerPlayer> PLAYERS = new ConcurrentHashMap<>();
    /** Joueurs de la foule captés par un micro tendu vers eux -> source qui diffuse leur voix. */
    public static final Map<UUID, BlockPos> CROWD_TARGET = new ConcurrentHashMap<>();
    private static final double CROWD_RANGE = 14;
    private static int tick;

    public static void tick(MinecraftServer server) {
        if (++tick % 10 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!speaking(p)) {
                TARGET.remove(p.getUUID());
                continue;
            }
            BlockPos t = target(p);
            if (t == null) TARGET.remove(p.getUUID());
            else TARGET.put(p.getUUID(), t);
            PLAYERS.put(p.getUUID(), p);
        }
        // Micro tendu vers la foule : tous les joueurs devant lui (cône large, 14 blocs) sont captés
        java.util.Map<UUID, BlockPos> crowd = new java.util.HashMap<>();
        for (UUID id : MicrophoneItem.CROWD) {
            ServerPlayer c = server.getPlayerList().getPlayer(id);
            if (c == null || !MicrophoneItem.crowd(c)) continue;
            BlockPos t = MicLink.validBooth(c.getMainHandItem(), c.level());
            if (t == null) continue;
            net.minecraft.world.phys.Vec3 look = c.getLookAngle(), eye = c.getEyePosition();
            for (ServerPlayer x : c.serverLevel().players()) {
                if (x == c) continue;
                net.minecraft.world.phys.Vec3 v = x.getEyePosition().subtract(eye);
                double d = v.length();
                if (d > CROWD_RANGE || d < 0.5) continue;
                if (look.dot(v.scale(1 / d)) < 0.35) continue; // pas devant le micro
                crowd.put(x.getUUID(), t);
                PLAYERS.put(x.getUUID(), x);
            }
        }
        CROWD_TARGET.keySet().retainAll(crowd.keySet());
        CROWD_TARGET.putAll(crowd);
        MicrophoneItem.CROWD.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        TARGET.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        PLAYERS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null
                || !TARGET.containsKey(id) && !CROWD_TARGET.containsKey(id));
    }

    /** Micro en main (clic droit maintenu), oreillette portée, ou visage devant un pied de micro équipé. */
    public static boolean speaking(ServerPlayer p) {
        if (MicrophoneItem.talking(p) || com.cinematv.item.HeadsetItem.worn(p)) return true;
        var level = p.serverLevel();
        net.minecraft.world.phys.Vec3 eye = p.getEyePosition();
        BlockPos feet = p.blockPosition();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    q.set(feet.getX() + dx, feet.getY() + dy, feet.getZ() + dz);
                    var st = level.getBlockState(q);
                    if (!(st.getBlock() instanceof com.cinematv.block.MicStandBlock) || !st.getValue(com.cinematv.block.MicStandBlock.HAS_MIC)) continue;
                    net.minecraft.world.phys.Vec3 mic = com.cinematv.block.MicStandBlock.micPos(q, st);
                    net.minecraft.world.phys.Vec3 to = eye.subtract(mic);
                    var f = st.getValue(com.cinematv.block.MicStandBlock.FACING);
                    double front = to.x * f.getStepX() + to.z * f.getStepZ(); // > 0 : devant le micro
                    if (to.lengthSqr() < 2.0 * 2.0 && front > -0.2) return true; // jusqu'à 2 blocs devant

                }
            }
        }
        return false;
    }

    /** Table qui diffuse la voix : celle liée au micro tenu / à l'oreillette, ou la plus proche pour un pied de micro. */
    private static BlockPos target(ServerPlayer p) {
        if (MicrophoneItem.talking(p)) return MicLink.validBooth(p.getUseItem(), p.level());
        var head = com.cinematv.item.HeadsetItem.stack(p);
        if (!head.isEmpty()) {
            BlockPos b = MicLink.validBooth(head, p.level());
            if (b != null) return b;
        }
        return find(p);
    }

    private static BlockPos find(ServerPlayer p) {
        var level = p.serverLevel();
        BlockPos at = p.blockPosition();
        BlockPos booth = null, screen = null;
        double bd = RANGE * RANGE, sd = RANGE * RANGE;
        int cx = at.getX() >> 4, cz = at.getZ() >> 4, r = (int) (RANGE / 16) + 1;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                LevelChunk ch = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
                if (ch == null) continue;
                for (BlockEntity be : ch.getBlockEntities().values()) {
                    double d = be.getBlockPos().distSqr(at);
                    if (be instanceof ClubDeviceBlockEntity c && c.kind() == ClubDeviceBlock.Kind.DJ_BOOTH && d < bd) {
                        bd = d;
                        booth = be.getBlockPos();
                    } else if (be instanceof ScreenBlockEntity s && s.isPowered() && d < sd) {
                        sd = d;
                        screen = be.getBlockPos();
                    }
                }
            }
        }
        return booth != null ? booth : screen;
    }

    private MicRouter() {}
}
