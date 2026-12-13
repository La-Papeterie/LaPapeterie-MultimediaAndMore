package com.cinematv.client.npc;

import com.cinematv.CinemaTV;
import com.cinematv.entity.ClubNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import io.github.kosmx.emotes.server.serializer.UniversalEmoteSerializer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Joue une emote Emotecraft sur le modèle d'un PNJ (chargée seulement si Emotecraft et playerAnimator sont installés).
 * L'emote est cherchée dans le dossier « emotes » du jeu (nom du fichier ou nom de l'emote), puis parmi celles du mod.
 */
final class EmoteDriver {
    private static final class State {
        KeyframeAnimationPlayer player;
        String emote;
        int lastTick;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Map<String, Optional<KeyframeAnimation>> CACHE = new HashMap<>();
    /** Emotes fournies avec le mod. */
    private static final Map<String, String> BUNDLED = Map.of("casualonas (qsmp)", "casualonas_qsmp.emotecraft");

    private EmoteDriver() {}

    static void stop(int id) {
        STATES.remove(id);
    }

    private static Optional<KeyframeAnimation> load(String name) {
        return CACHE.computeIfAbsent(name.toLowerCase(), key -> {
            try {
                Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("emotes");
                if (Files.isDirectory(dir)) {
                    try (var files = Files.list(dir)) {
                        for (Path f : (Iterable<Path>) files::iterator) {
                            String fn = f.getFileName().toString();
                            int dot = fn.lastIndexOf('.');
                            if (dot <= 0 || !fn.substring(0, dot).equalsIgnoreCase(key)) continue;
                            try (InputStream in = Files.newInputStream(f)) {
                                List<KeyframeAnimation> l = UniversalEmoteSerializer.readData(in, fn);
                                if (!l.isEmpty()) return Optional.of(l.get(0));
                            }
                        }
                    }
                }
                String res = BUNDLED.get(key);
                if (res != null) {
                    try (InputStream in = EmoteDriver.class.getResourceAsStream("/assets/multimedia/emotes/" + res)) {
                        if (in != null) {
                            List<KeyframeAnimation> l = UniversalEmoteSerializer.readData(in, res);
                            if (!l.isEmpty()) return Optional.of(l.get(0));
                        }
                    }
                }
                CinemaTV.LOGGER.warn("Emote « {} » introuvable (dossier emotes/)", name);
            } catch (Throwable t) {
                CinemaTV.LOGGER.warn("Emote « {} » illisible : {}", name, t.toString());
            }
            return Optional.empty();
        });
    }

    private static State state(ClubNpc e) {
        State s = STATES.get(e.getId());
        if (s == null || !e.emote().equals(s.emote) || !s.player.isActive()) {
            Optional<KeyframeAnimation> a = load(e.emote());
            if (a.isEmpty()) return null;
            s = new State();
            s.player = new KeyframeAnimationPlayer(a.get());
            s.emote = e.emote();
            s.lastTick = e.tickCount;
            STATES.put(e.getId(), s);
        }
        int n = 0;
        while (s.lastTick < e.tickCount && n++ < 40) {
            s.player.tick();
            s.lastTick++;
        }
        s.lastTick = e.tickCount;
        return s;
    }

    private static void part(KeyframeAnimationPlayer p, String name, ModelPart part, float pt) {
        Vec3f pos = p.get3DTransform(name, TransformType.POSITION, pt, new Vec3f(part.x, part.y, part.z));
        Vec3f rot = p.get3DTransform(name, TransformType.ROTATION, pt, new Vec3f(part.xRot, part.yRot, part.zRot));
        part.setPos(pos.getX(), pos.getY(), pos.getZ());
        part.setRotation(rot.getX(), rot.getY(), rot.getZ());
    }

    static boolean pose(ClubNpc e, PlayerModel<?> m, float pt) {
        State s = state(e);
        if (s == null) return false;
        KeyframeAnimationPlayer p = s.player;
        p.setupAnim(pt);
        part(p, "head", m.head, pt);
        part(p, "torso", m.body, pt);
        part(p, "rightArm", m.rightArm, pt);
        part(p, "leftArm", m.leftArm, pt);
        part(p, "rightLeg", m.rightLeg, pt);
        part(p, "leftLeg", m.leftLeg, pt);
        return true;
    }

    static boolean body(ClubNpc e, PoseStack ps, float pt) {
        State s = STATES.get(e.getId());
        if (s == null) return false;
        KeyframeAnimationPlayer p = s.player;
        p.setupAnim(pt);
        Vec3f pos = p.get3DTransform("body", TransformType.POSITION, pt, Vec3f.ZERO);
        ps.translate(pos.getX(), pos.getY() + 0.7, pos.getZ());
        Vec3f rot = p.get3DTransform("body", TransformType.ROTATION, pt, Vec3f.ZERO);
        ps.mulPose(Axis.ZP.rotation(rot.getZ()));
        ps.mulPose(Axis.YP.rotation(rot.getY()));
        ps.mulPose(Axis.XP.rotation(rot.getX()));
        ps.translate(0, -0.7, 0);
        return true;
    }
}
