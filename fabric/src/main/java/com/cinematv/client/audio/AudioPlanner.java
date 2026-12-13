package com.cinematv.client.audio;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.block.SoundFx;
import com.cinematv.client.BrowserManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Construit à chaque tick le "plan de mixage" pour le joueur local : quelles sources jouent, avec quels
 * gains et effets (crossfader, effets par platine), et quelles enceintes les diffusent (lien explicite fait
 * avec l'outil, sinon la source la plus proche), avec le gain de leur zone et le panoramique.
 * Fournit aussi l'analyse du son de chaque source aux lumières.
 */
public final class AudioPlanner {
    private static final double FALLBACK_RANGE = 48;
    private static final SoundFx NEUTRAL = new SoundFx();
    /** Voie micro : léger écho + un peu de réverbe, comme une vraie sono. */
    private static final SoundFx MIC_FX = new SoundFx();

    static {
        MIC_FX.echo = 22;
        MIC_FX.echoMs = 210;
        MIC_FX.reverb = 18;
        MIC_FX.eq[0] = -6; // coupe un peu le grave (souffle, bruits de manipulation)
        MIC_FX.eq[3] = 3;  // présence de la voix
    }

    private static final Map<BlockPos, BrowserManager.Entry> MIXES = new HashMap<>();
    private static volatile List<BlockPos> ACTIVE = List.of();

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        AudioEngine engine = AudioEngine.get();
        if (mc.level == null || mc.player == null) {
            engine.setPlan(List.of());
            ACTIVE = List.of();
            return;
        }
        // ---- Sources : celles qui ont du son, plus les tables DJ (pour les sons ponctuels)
        Map<BlockPos, Source> sources = new HashMap<>();
        for (BrowserManager.Key k : engine.activeKeys()) addSource(sources, k.pos());
        for (BlockPos dj : ClubDeviceBlockEntity.CLIENT_DJ) addSource(sources, dj);

        // ---- Enceintes
        Vec3 ear = mc.player.getEyePosition();
        float yaw = (float) Math.toRadians(mc.player.getYRot());
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        for (BlockPos sp : ClubDeviceBlockEntity.CLIENT_SPEAKERS) {
            if (!(mc.level.getBlockEntity(sp) instanceof ClubDeviceBlockEntity spk) || !spk.kind().isSpeaker()) continue;
            if (!spk.getBlockState().getValue(ClubDeviceBlock.POWERED)) continue;
            Source src = null;
            if (spk.linkedSource != null) {
                src = sources.get(spk.linkedSource);
            } else {
                double best = FALLBACK_RANGE * FALLBACK_RANGE;
                for (Source s : sources.values()) {
                    double d = s.pos.distSqr(sp);
                    if (d < best) {
                        best = d;
                        src = s;
                    }
                }
            }
            if (src == null) continue;
            float g = spk.gainAt(ear);
            Vec3 to = Vec3.atCenterOf(sp).subtract(ear);
            double len = Math.sqrt(to.x * to.x + to.z * to.z);
            float pan = len < 0.5 ? 0 : (float) ((to.x * rx + to.z * rz) / len * 0.8);
            src.speakers.add(new AudioEngine.SpeakerPlan(sp.immutable(), g, pan, spk.speakerFx));
        }

        float master = mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        List<AudioEngine.SourcePlan> plan = new ArrayList<>();
        List<BlockPos> active = new ArrayList<>();
        for (Source s : sources.values()) {
            if (s.speakers.isEmpty()) {
                // Pas d'enceinte : haut-parleurs intégrés (écran) ou retour casque/moniteur (table DJ), à courte portée
                boolean screen = s.slots[0] == 0;
                double full = screen ? 4 : 3, end = screen ? 24 : 12;
                double d = Math.sqrt(s.pos.distToCenterSqr(ear));
                float g = (float) Math.max(0, Math.min(1, (end - d) / (end - full)));
                Vec3 to = Vec3.atCenterOf(s.pos).subtract(ear);
                double len = Math.sqrt(to.x * to.x + to.z * to.z);
                float pan = len < 0.5 ? 0 : (float) ((to.x * rx + to.z * rz) / len * 0.8);
                s.speakers.add(new AudioEngine.SpeakerPlan(s.pos, g, pan, NEUTRAL));
            } else {
                // Plusieurs enceintes qui jouent la même chose s'additionnent : on limite la montée (racine)
                float sum = 0;
                for (AudioEngine.SpeakerPlan sp : s.speakers) sum += sp.gain();
                if (sum > 1) {
                    float k = (float) (Math.sqrt(sum) / sum);
                    s.speakers.replaceAll(sp -> new AudioEngine.SpeakerPlan(sp.pos(), sp.gain() * k, sp.pan(), sp.fx()));
                }
            }
            plan.add(new AudioEngine.SourcePlan(s.pos, s.slots, s.gains, s.fx, s.speakers, master));
            BrowserManager.Entry mix = analysisMix(engine, s);
            if (mix != null && System.currentTimeMillis() - mix.lastAudioMs < 2000) active.add(s.pos);
        }
        engine.setPlan(plan);
        ACTIVE = active;
    }

    private static final class Source {
        final BlockPos pos;
        final int[] slots;
        final float[] gains;
        final SoundFx[] fx;
        final List<AudioEngine.SpeakerPlan> speakers = new ArrayList<>();

        Source(BlockPos pos, int[] slots, float[] gains, SoundFx[] fx) {
            this.pos = pos;
            this.slots = slots;
            this.gains = gains;
            this.fx = fx;
        }
    }

    private static void addSource(Map<BlockPos, Source> sources, BlockPos pos) {
        if (sources.containsKey(pos)) return;
        var be = Minecraft.getInstance().level.getBlockEntity(pos);
        if (be instanceof ScreenBlockEntity s) {
            float g = s.isPowered() ? s.getVolume() / 100f : 0f;
            // voie 4 = micro (voix d'un joueur, via Simple Voice Chat)
            sources.put(pos.immutable(), new Source(pos.immutable(), new int[]{0, 4}, new float[]{g, 1f},
                    new SoundFx[]{s.soundFx(), MIC_FX}));
        } else if (be instanceof ClubDeviceBlockEntity dj && dj.kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            sources.put(pos.immutable(), new Source(pos.immutable(), new int[]{1, 2, 4},
                    new float[]{dj.decks[0].crossGain(), dj.decks[1].crossGain(), 1f},
                    new SoundFx[]{dj.deckFx[0], dj.deckFx[1], dj.micFx}));
        }
    }

    /** Analyse "ce qu'on entend" d'une source : pour une table DJ, mélange des platines selon le crossfader. */
    private static BrowserManager.Entry analysisMix(AudioEngine engine, Source s) {
        if (s.slots[0] == 0) return engine.analysis(new BrowserManager.Key(s.pos, 0)); // SmartScreen (le micro n'anime pas les lumières)
        float wSum = 0, bass = 0, voice = 0, maxG = 0;
        long lastBeat = 0, lastAudio = 0;
        int beats = 0;
        boolean calm = true;
        float interval = 0;
        for (int i = 0; i < s.slots.length; i++) if (s.slots[i] != 4) maxG = Math.max(maxG, s.gains[i]);
        boolean any = false;
        for (int i = 0; i < s.slots.length; i++) {
            if (s.slots[i] == 4) continue; // le micro n'anime pas les lumières
            BrowserManager.Entry e = engine.analysis(new BrowserManager.Key(s.pos, s.slots[i]));
            float g = s.gains[i];
            if (e == null || g < 0.05f) continue;
            any = true;
            wSum += g;
            bass += e.bass * g;
            voice += e.voice * g;
            lastAudio = Math.max(lastAudio, e.lastAudioMs);
            if (g >= maxG * 0.3f) {
                lastBeat = Math.max(lastBeat, e.lastBeatMs);
                beats += e.beats;
                calm &= e.calm;
                if (e.beatIntervalMs > 0 && (interval == 0 || e.beatIntervalMs < interval)) interval = e.beatIntervalMs;
            }
        }
        if (!any) return null;
        BrowserManager.Entry mix = MIXES.computeIfAbsent(s.pos, k -> BrowserManager.blankEntry());
        mix.bass = bass / wSum;
        mix.voice = voice / wSum;
        mix.lastBeatMs = lastBeat;
        mix.beats = beats;
        mix.lastAudioMs = lastAudio;
        mix.mixGain = maxG;
        mix.calm = calm;
        mix.beatIntervalMs = interval;
        return mix;
    }

    /** Analyse du son d'une source pour les lumières (null si muette). */
    public static BrowserManager.Entry analysis(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        var be = level.getBlockEntity(pos);
        AudioEngine engine = AudioEngine.get();
        if (be instanceof ScreenBlockEntity) return engine.analysis(new BrowserManager.Key(pos, 0));
        if (be instanceof ClubDeviceBlockEntity dj && dj.kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            return MIXES.get(pos);
        }
        return null;
    }

    /** Sources qui jouent du son en ce moment (pour lier les lumières à la plus proche). */
    public static List<BlockPos> activeSources() {
        return ACTIVE;
    }

    private AudioPlanner() {}
}
