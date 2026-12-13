package com.cinematv.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Quelles zones de son dessiner : enceintes en cours de réglage, ou toutes quand on tient l'outil son. */
public final class SoundZones {
    /** Enceintes dont on règle le son en ce moment (menu ouvert). */
    public static final Set<BlockPos> EDITING = ConcurrentHashMap.newKeySet();

    public static boolean visible(BlockPos pos) {
        if (EDITING.contains(pos)) return true;
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        return p.getMainHandItem().is(com.cinematv.CinemaTV.SOUND_TOOL.get())
                || p.getOffhandItem().is(com.cinematv.CinemaTV.SOUND_TOOL.get());
    }

    private SoundZones() {}
}
