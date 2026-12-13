package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.client.audio.AudioEngine;
import com.cinematv.client.audio.Samples;
import com.cinematv.network.DjActionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Côté client : effets déclenchés à la main depuis la table DJ. Chaque machine à moins de {@link #RANGE} blocs
 * de la table réagit (flammes, pyro, CO2, confettis, bouffée de fumée, rafale de strobos).
 */
public final class DjFx {
    public static final double RANGE = 40;
    /** Machine -> fin de l'effet en cours (ms). */
    private static final Map<BlockPos, Long> UNTIL = new ConcurrentHashMap<>();
    /** Machine -> début de l'effet en cours (ms). */
    private static final Map<BlockPos, Long> START = new ConcurrentHashMap<>();

    public static void handle(DjActionPacket p) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (p.action() == DjActionPacket.SAMPLE) {
            AudioEngine.get().playOnSource(p.booth(), Samples.get(p.value()));
            return;
        }
        ClubDeviceBlock.Kind kind = switch (p.action()) {
            case DjActionPacket.SMOKE_BURST -> ClubDeviceBlock.Kind.SMOKE_MACHINE;
            case DjActionPacket.CONFETTI -> ClubDeviceBlock.Kind.CONFETTI_CANNON;
            case DjActionPacket.FLAMES -> ClubDeviceBlock.Kind.FLAME_MACHINE;
            case DjActionPacket.PYRO -> ClubDeviceBlock.Kind.PYRO_FOUNTAIN;
            case DjActionPacket.CO2 -> ClubDeviceBlock.Kind.CO2_JET;
            case DjActionPacket.STROBE_BLAST -> ClubDeviceBlock.Kind.STROBE;
            default -> null;
        };
        if (kind == null) return;
        long now = System.currentTimeMillis();
        long dur = switch (kind) {
            case FLAME_MACHINE -> 1400;
            case PYRO_FOUNTAIN -> 4000;
            case CO2_JET -> 1500;
            case STROBE -> 2500;
            case SMOKE_MACHINE -> 3000;
            default -> 300;
        };
        for (BlockPos m : ClubDeviceBlockEntity.CLIENT_FX) {
            if (m.distSqr(p.booth()) > RANGE * RANGE) continue;
            if (!(mc.level.getBlockEntity(m) instanceof ClubDeviceBlockEntity be) || be.kind() != kind) continue;
            if (!be.getBlockState().getValue(ClubDeviceBlock.POWERED)) continue;
            UNTIL.put(m, now + dur);
            START.put(m, now);
            if (kind == ClubDeviceBlock.Kind.CONFETTI_CANNON) be.cooldownUntil = 0; // tir immédiat
            be.manualShot = true;
        }
    }

    /** Vrai pendant l'effet déclenché sur cette machine. */
    public static boolean active(BlockPos pos) {
        Long u = UNTIL.get(pos);
        if (u == null) return false;
        if (System.currentTimeMillis() > u) {
            UNTIL.remove(pos);
            START.remove(pos);
            return false;
        }
        return true;
    }

    /** Avancement 0..1 de l'effet en cours (0 si rien). */
    public static float progress(BlockPos pos) {
        Long u = UNTIL.get(pos), s = START.get(pos);
        if (u == null || s == null) return 0;
        long now = System.currentTimeMillis();
        if (now > u) return 0;
        return (now - s) / (float) Math.max(1, u - s);
    }

    /** Strobo allumé en continu par la table DJ la plus proche. */
    public static boolean strobeOn(BlockPos strobe) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        double best = RANGE * RANGE;
        boolean out = false;
        for (BlockPos d : ClubDeviceBlockEntity.CLIENT_DJ) {
            double dist = d.distSqr(strobe);
            if (dist <= best && mc.level.getBlockEntity(d) instanceof ClubDeviceBlockEntity dj) {
                best = dist;
                out = dj.strobeHold;
            }
        }
        return out;
    }

    /** Niveau de fumée (0..100) réglé par la table DJ la plus proche, ou -1 si aucune table ne le pilote. */
    public static int smokeLevel(BlockPos machine) {
        return boothValue(machine, true);
    }

    /** Niveau UV (0..100) réglé par la table DJ la plus proche, ou -1. */
    public static int uvLevel(BlockPos machine) {
        return boothValue(machine, false);
    }

    /** Portée de la fumée (blocs) de la table DJ la plus proche (10 par défaut). */
    public static int smokeRange(BlockPos machine) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return 10;
        double best = RANGE * RANGE;
        int out = 10;
        for (BlockPos d : ClubDeviceBlockEntity.CLIENT_DJ) {
            double dist = d.distSqr(machine);
            if (dist <= best && mc.level.getBlockEntity(d) instanceof ClubDeviceBlockEntity dj) {
                best = dist;
                out = dj.smokeRange;
            }
        }
        return out;
    }

    private static int boothValue(BlockPos machine, boolean smoke) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return -1;
        double best = RANGE * RANGE;
        int out = -1;
        for (BlockPos d : ClubDeviceBlockEntity.CLIENT_DJ) {
            double dist = d.distSqr(machine);
            if (dist > best) continue;
            if (mc.level.getBlockEntity(d) instanceof ClubDeviceBlockEntity dj) {
                int v = smoke ? dj.smokeLevel : dj.uvLevel;
                best = dist;
                out = v > 0 ? v : -1;
            }
        }
        return out;
    }

    private DjFx() {}
}
