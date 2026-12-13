package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.StageLightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;


/** Lien entre un appareil et l'analyse audio de l'écran qui joue le plus proche. */
public final class AudioLink {
    private static final double RANGE = 48;

    /** Entrée audio active (son reçu il y a moins de 0,5 s), ou null. Re-cherche l'écran toutes les 2 s. */
    public static BrowserManager.Entry entry(ClubDeviceBlockEntity be) {
        var level = be.getLevel();
        if (level == null) return null;
        long t = level.getGameTime();
        if (t >= be.nextLinkCheck) {
            be.nextLinkCheck = t + 40;
            be.linkedScreen = nearest(be.getBlockPos());
        }
        if (be.linkedScreen == null) return null;
        BrowserManager.Entry e = com.cinematv.client.audio.AudioPlanner.analysis(be.linkedScreen);
        if (e == null || System.currentTimeMillis() - e.lastAudioMs > 500) return null;
        return e;
    }

    private static BlockPos nearest(BlockPos from) {
        BlockPos best = null;
        double bestD = RANGE * RANGE;
        for (BlockPos p : com.cinematv.client.audio.AudioPlanner.activeSources()) {
            double d = p.distSqr(from);
            if (d <= bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Source à utiliser : la musique de l'écran lié, ou la source virtuelle en mode Fixe. */
    public static BrowserManager.Entry forMode(ClubDeviceBlockEntity be, StageLightBlock.Mode mode) {
        if (mode == StageLightBlock.Mode.STATIC) return BrowserManager.staticEntry(System.currentTimeMillis());
        BrowserManager.Entry e = entry(be);
        if (mode == StageLightBlock.Mode.VOICE) return voiceView(e);
        // Basses / rythme à plat (montée avant un drop) : tout s'éteint comme à l'arrêt, jusqu'au drop.
        return e != null && e.calm ? null : e;
    }

    /** Vue "voix" d'une source : mêmes temps, mais le niveau suivi est celui des voix. */
    private static final java.util.Map<BrowserManager.Entry, BrowserManager.Entry> VOICE_VIEWS = new java.util.WeakHashMap<>();

    public static BrowserManager.Entry voiceView(BrowserManager.Entry e) {
        if (e == null) return null;
        BrowserManager.Entry v = VOICE_VIEWS.computeIfAbsent(e, k -> BrowserManager.blankEntry());
        v.bass = e.voice;
        v.voice = e.voice;
        v.lastBeatMs = e.lastBeatMs;
        v.beats = e.beats;
        v.lastAudioMs = e.lastAudioMs;
        v.mixGain = e.mixGain;
        v.beatIntervalMs = e.beatIntervalMs;
        return v;
    }

    /** Rythme rapide (plus de ~150 temps par minute). */
    public static boolean fast(BrowserManager.Entry e) {
        return e != null && e.beatIntervalMs > 0 && e.beatIntervalMs < 400;
    }

    /** Le mode Voix se comporte comme le mode Basses, appliqué à la voix. */
    public static StageLightBlock.Mode effective(StageLightBlock.Mode mode) {
        return mode == StageLightBlock.Mode.VOICE ? StageLightBlock.Mode.BASS : mode;
    }

    /** Valeur brute 0..1 selon le mode : niveau des basses, ou flash au moment d'un temps. */
    public static float target(BrowserManager.Entry e, StageLightBlock.Mode mode, long now) {
        if (e == null) return 0;
        if (mode == StageLightBlock.Mode.STATIC) return 1f;
        if (mode == StageLightBlock.Mode.BASS) return e.bass;
        if (mode == StageLightBlock.Mode.VOICE) return e.voice;
        long since = now - e.lastBeatMs;
        if (since < 60) return 1f;
        // Rythme rapide : flash aussi sur les demi-temps
        if (fast(e) && since < e.beatIntervalMs * 1.2f && since % Math.max(1L, (long) (e.beatIntervalMs / 2)) < 45) return 1f;
        return 0f;
    }

    /** Lissage : montée instantanée, descente exponentielle (tau en secondes), indépendant des FPS. */
    public static float smooth(ClubDeviceBlockEntity be, float target, long now, double tau) {
        float dt = be.lastFrameMs == 0 ? 0.016f : Math.min((now - be.lastFrameMs) / 1000f, 0.1f);
        be.lastFrameMs = now;
        be.smoothed = Math.max(target, be.smoothed * (float) Math.exp(-dt / tau));
        return be.smoothed;
    }

    public static float frameDt(ClubDeviceBlockEntity be, long now) {
        return be.lastFrameMs == 0 ? 0.016f : Math.min((now - be.lastFrameMs) / 1000f, 0.1f);
    }

    /** Couleur RGB : un colorant, ou arc-en-ciel (décalé par offset pour varier entre appareils/faisceaux). */
    public static int color(int id, long now, float offset) {
        if (id == StageLightBlock.RAINBOW) {
            float h = (now % 6000) / 6000f + offset;
            h -= (float) Math.floor(h); // toujours dans [0, 1[, même avec un décalage négatif
            return Mth.hsvToRgb(h, 1f, 1f);
        }
        return DyeColor.byId(id).getFireworkColor();
    }

    private AudioLink() {}
}
