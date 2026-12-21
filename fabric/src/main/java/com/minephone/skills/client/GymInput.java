package com.minephone.skills.client;

import com.minephone.skills.Skill;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/**
 * Commandes pendant une séance, façon jeu d'action : la caméra passe en vue extérieure, le joueur est tenu en place
 * et chaque appareil a ses touches (tapis : avancer / sprinter ; sac : clic gauche = poing gauche, clic droit = poing
 * droit ; tractions et banc : clic droit = monter / pousser, clic gauche = descendre).
 */
public final class GymInput {
    private GymInput() {}

    private static boolean top;
    private static int sendCd;
    private static float lastSent = -1;
    private static CameraType camera;
    public static int reps, leftClicks, rightClicks;

    /** Temps (ms) avant de pouvoir pousser au banc : s'allonger, saisir puis décrocher la barre. */
    public static final long BENCH_SETUP = 1600;

    static void begin(ClientSkills.Gym g) {
        top = false;
        reps = 0;
        leftClicks = rightClicks = 0;
        g.phase = g.shown = g.type.equals("bench") ? 1 : 0; // au banc on démarre bras tendus, barre décrochée
        Minecraft mc = Minecraft.getInstance();
        if (camera == null) camera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    static void end() {
        if (camera != null) Minecraft.getInstance().options.setCameraType(camera);
        camera = null;
    }

    public static ClientSkills.Gym mine() {
        var p = Minecraft.getInstance().player;
        return p == null ? null : ClientSkills.GYM.get(p.getUUID());
    }

    public static boolean active() {
        return mine() != null;
    }

    public static void tick(Minecraft mc) {
        ClientSkills.Gym g = mine();
        if (g == null || mc.player == null) return;
        // tenu sur la machine : pas de chute ni de glissade (le serveur fait pareil)
        var p = mc.player;
        if (g.y != 0) {
            p.setPos(g.x, g.y, g.z);
            p.xo = p.xOld = g.x;
            p.yo = p.yOld = g.y;
            p.zo = p.zOld = g.z;
        }
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;

        int lc = leftClicks, rc = rightClicks;
        leftClicks = rightClicks = 0;
        boolean use = mc.options.keyUse.isDown(), atk = mc.options.keyAttack.isDown();
        float dt = 0.05f;
        float force = Skill.level(ClientSkills.xp.getDouble(Skill.FORCE.key())) / 100f;
        boolean rep = false, punch = false, left = false;
        long now = System.currentTimeMillis();
        switch (g.type) {
            case "treadmill" -> { // avancer = marche rapide, sprint = course ; on relâche = la bande ralentit
                float target = mc.options.keyUp.isDown() ? (mc.options.keySprint.isDown() || p.isSprinting() ? 1f : 0.55f) : 0;
                g.phase += Math.signum(target - g.phase) * Math.min(Math.abs(target - g.phase), (target > g.phase ? 1.8f : 1.6f) * dt);
            }
            case "bag" -> {
                if ((lc > 0 || rc > 0) && now - g.punchAt > 180) {
                    left = lc > 0 && (rc == 0 || !g.punchLeft);
                    g.punchAt = now;
                    g.punchLeft = left;
                    punch = true;
                }
            }
            default -> { // tractions, banc
                if (g.type.equals("bench") && now - g.since < BENCH_SETUP) break;
                float up = (0.85f + force * 0.8f) * (g.type.equals("pullup") ? 1f : 0.9f);
                if (atk) g.phase += up * dt; // clic gauche : pousser / monter
                else if (use) g.phase -= 1.4f * dt; // clic droit : relâcher
                else g.phase -= (g.type.equals("bench") ? 0.22f : 0.6f) * dt; // le poids redescend tout seul
                g.phase = clamp(g.phase);
                if (g.phase >= 0.97f) top = true;
                if (top && g.phase <= 0.06f) {
                    top = false;
                    rep = true;
                    reps++;
                }
            }
        }
        g.phase = clamp(g.phase);
        if (--sendCd <= 0 || rep || punch || Math.abs(g.phase - lastSent) > 0.08f) {
            sendCd = 4;
            lastSent = g.phase;
            CompoundTag t = new CompoundTag();
            t.putString("a", "gym_input");
            t.putFloat("phase", g.phase);
            t.putBoolean("rep", rep);
            t.putBoolean("punch", punch);
            t.putBoolean("left", left);
            com.minephone.network.Net.toServer(t);
        }
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
