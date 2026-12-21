package com.minephone.skills.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Animations du personnage pendant le sport, pilotées par la phase du mouvement (clics) : entrée et sortie fondues,
 * courbes douces, rebond, respiration, tremblement dans l'effort. Le modèle n'a ni coudes ni genoux : un bras plié
 * est simulé en le raccourcissant (vu en perspective), une jambe levée pareil.
 */
public final class GymAnim {
    private GymAnim() {}

    private static final class Pose {
        float hx, hy, hz, bx, by, bz, rax, ray, raz, lax, lay, laz, rlx, rly, rlz, llx, lly, llz;
        float off, legOff, rArmZ, lArmZ;
        float ras = 1, las = 1, rls = 1, lls = 1; // longueur apparente des bras / jambes
    }

    public static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float time(LivingEntity e) {
        return e.level().getGameTime() + Minecraft.getInstance().getFrameTime();
    }

    /** Phase affichée, lissée (le joueur local suit ses clics, les autres suivent le serveur). */
    static float phase(ClientSkills.Gym g) {
        long now = System.currentTimeMillis();
        float dt = g.smoothAt == 0 ? 0 : Math.min(0.1f, (now - g.smoothAt) / 1000f);
        g.smoothAt = now;
        g.shown += (g.phase - g.shown) * (1 - (float) Math.exp(-dt * 14)); // même douceur quel que soit le nombre d'images/s
        return g.shown;
    }

    /** Effort 0..1 : le poids monte (on pousse) ; sert au tremblement et à la grimace. */
    private static float effort(ClientSkills.Gym g) {
        return Mth.clamp((g.phase - g.shown) * 12f, 0, 1);
    }

    /** Poids 0..1 de la position allongée (banc), y compris pendant le relevé. */
    public static float lying(LivingEntity e) {
        long now = System.currentTimeMillis();
        ClientSkills.Gym g = ClientSkills.GYM.get(e.getUUID());
        if (g != null) return g.type.equals("bench") ? ease((now - g.since) / 550f) : 0;
        ClientSkills.Ended end = ClientSkills.ENDED.get(e.getUUID());
        if (end != null && end.gym().type.equals("bench")) return 1 - ease((now - end.at() - 500) / 500f);
        return 0;
    }

    public static boolean apply(PlayerModel<?> m, LivingEntity e, float age) {
        long now = System.currentTimeMillis();
        ClientSkills.Gym gym = ClientSkills.GYM.get(e.getUUID());
        float w;
        String type;
        ClientSkills.Gym src = gym;
        boolean ending = false;
        if (gym != null) {
            w = ease((now - gym.since) / 400f);
            type = gym.type;
        } else {
            ClientSkills.Ended end = ClientSkills.ENDED.get(e.getUUID());
            boolean curl = e.isUsingItem() && e.getUseItem().getItem() instanceof com.minephone.skills.DumbbellItem;
            if (curl) {
                w = ease(e.getTicksUsingItem() / 8f);
                type = "curl";
            } else if (end != null && now - end.at() < 1000) {
                src = end.gym();
                type = src.type;
                ending = true;
                w = !type.equals("bench") ? 1 - ease((now - end.at()) / 400f) : now - end.at() > 500 ? 1 - ease((now - end.at() - 500) / 500f) : 1;
            } else return false;
        }
        float t = time(e);
        Pose p = new Pose();
        float breathe = Mth.sin(t * 0.09f);
        switch (type) {
            case "treadmill" -> run(p, t, phase(src), src);
            case "bag" -> box(p, t, src, now);
            case "pullup" -> pullup(p, t, src);
            case "bench" -> bench(p, t, src, now, ending);
            default -> curl(p, t);
        }
        p.off += breathe * 0.25f;
        p.bx += breathe * 0.015f;
        set(m.head, p.hx, p.hy, p.hz, w);
        set(m.body, p.bx, p.by, p.bz, w);
        set(m.rightArm, p.rax, p.ray, p.raz, w);
        set(m.leftArm, p.lax, p.lay, p.laz, w);
        set(m.rightLeg, p.rlx, p.rly, p.rlz, w);
        set(m.leftLeg, p.llx, p.lly, p.llz, w);
        float o = p.off * w;
        m.head.y += o;
        m.body.y += o;
        m.rightArm.y += o;
        m.leftArm.y += o;
        m.rightLeg.y += (o + p.legOff * w);
        m.leftLeg.y += (o + p.legOff * w);
        m.rightArm.z += p.rArmZ * w;
        m.leftArm.z += p.lArmZ * w;
        m.rightArm.yScale = Mth.lerp(w, 1, p.ras);
        m.leftArm.yScale = Mth.lerp(w, 1, p.las);
        m.rightLeg.yScale = Mth.lerp(w, 1, p.rls);
        m.leftLeg.yScale = Mth.lerp(w, 1, p.lls);
        return true;
    }

    private static void set(ModelPart part, float x, float y, float z, float w) {
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.yRot = Mth.lerp(w, part.yRot, y);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }

    /**
     * Tapis : de la marche rapide au sprint. Bras pliés à 90° qui balancent à contre-temps, genou qui monte devant
     * (jambe raccourcie), pied qui pousse loin derrière, bassin qui roule, rebond à chaque appui, tête stable.
     */
    private static void run(Pose p, float t, float speed, ClientSkills.Gym g) {
        float cadence = speed < 0.02f ? 0 : 0.24f + 0.46f * speed;
        // la foulée avance de la cadence à chaque instant (et non cadence × heure du monde, qui faisait tourner les
        // jambes à toute vitesse pendant que la vitesse changeait)
        float dt = t - g.strideT;
        if (dt < 0 || dt > 5) dt = 0;
        g.strideT = t;
        g.stride += dt * cadence;
        float ph = g.stride, s = Mth.sin(ph), c = Mth.cos(ph);
        float amp = 0.3f + 0.75f * speed;
        // la jambe qui passe devant se plie (genou haut), celle de derrière reste tendue
        p.rlx = s * amp;
        p.llx = -s * amp;
        p.rlx *= p.rlx < 0 ? 1.15f : 0.8f; // xRot négatif = jambe devant
        p.llx *= p.llx < 0 ? 1.15f : 0.8f;
        p.rls = 1 - Math.max(0, -p.rlx) * 0.28f * speed;
        p.lls = 1 - Math.max(0, -p.llx) * 0.28f * speed;
        // bras pliés : plus courts, portés vers l'avant, contre-temps des jambes
        float arm = 0.25f + 0.85f * speed;
        p.rax = -s * arm - 0.45f * speed;
        p.lax = s * arm - 0.45f * speed;
        p.ras = p.las = 1 - 0.3f * speed;
        p.raz = 0.08f + 0.06f * speed;
        p.laz = -p.raz;
        p.ray = 0.1f * speed;
        p.lay = -0.1f * speed;
        // buste : penché, rotation avec les épaules, roulis du bassin
        p.bx = 0.08f + 0.14f * speed;
        p.by = -s * 0.14f * speed;
        p.bz = c * 0.03f * speed;
        p.hx = -0.08f - 0.06f * speed;
        p.hy = -p.by * 0.8f;
        p.hz = -p.bz;
        p.off = -Math.abs(c) * (0.35f + 1.0f * speed) + 0.4f * speed;
    }

    /**
     * Boxe : garde haute (bras pliés, poings au menton), jeu de jambes sautillé avec transfert du poids. Chaque clic
     * lance un direct du bon bras : le bras se déplie, l'épaule avance, le bassin tourne, le pied arrière pivote,
     * puis retour rapide en garde.
     */
    private static void box(Pose p, float t, ClientSkills.Gym g, long now) {
        float hop = Mth.sin(t * 0.42f), sway = Mth.sin(t * 0.13f);
        p.rax = p.lax = -1.95f;
        p.ray = -0.45f;
        p.lay = 0.45f;
        p.raz = 0.1f;
        p.laz = -0.1f;
        p.ras = p.las = 0.62f; // bras pliés en garde
        p.hx = 0.28f; // menton rentré
        p.rlx = 0.28f + hop * 0.06f;
        p.llx = -0.32f - hop * 0.06f;
        p.rlz = 0.12f;
        p.llz = -0.12f;
        p.by = sway * 0.12f;
        p.bz = sway * 0.04f;
        p.off = Math.abs(hop) * -0.6f + 0.3f;
        p.legOff = Math.abs(hop) * 0.3f;
        float k = (now - g.punchAt) / 200f;
        if (k < 1.3f) {
            float strike = k < 0.35f ? ease(k / 0.35f) : 1 - ease((k - 0.35f) / 0.95f);
            float rot = (g.punchLeft ? 1 : -1) * 0.5f * strike;
            if (g.punchLeft) {
                p.lax = Mth.lerp(strike, -1.95f, -1.62f);
                p.lay = Mth.lerp(strike, 0.45f, 0.0f);
                p.las = Mth.lerp(strike, 0.62f, 1.05f);
                p.lArmZ = -2.8f * strike;
                p.rax = -2.15f; // l'autre poing protège le visage
                p.llx -= 0.2f * strike;
                p.rlx += 0.15f * strike;
            } else {
                p.rax = Mth.lerp(strike, -1.95f, -1.62f);
                p.ray = Mth.lerp(strike, -0.45f, 0.0f);
                p.ras = Mth.lerp(strike, 0.62f, 1.05f);
                p.rArmZ = -2.8f * strike;
                p.lax = -2.15f;
                p.rlx += 0.3f * strike; // pivot du pied arrière
                p.llx -= 0.1f * strike;
            }
            p.by = rot + sway * 0.12f * (1 - strike);
            p.hy = -rot * 0.5f;
            p.hx = 0.28f + 0.08f * strike;
            p.off += 0.3f * strike; // on rentre dans le coup
        }
    }

    /**
     * Tractions : suspendu bras tendus, jambes croisées qui balancent un peu ; en montant les bras se plient
     * (raccourcis, coudes écartés) pour que les mains restent sur la barre, menton au-dessus, tremblement à l'effort.
     */
    private static void pullup(Pose p, float t, ClientSkills.Gym g) {
        float up = phase(g), u = ease(up), ef = effort(g);
        float shake = Mth.sin(t * 2.7f) * 0.025f * ef;
        p.rax = p.lax = Mth.lerp(u, -3.1f, -2.95f) + shake;
        p.raz = Mth.lerp(u, 0.0f, -1.05f); // bras levé : zRot négatif = coude vers l'extérieur
        p.laz = -p.raz;
        p.ras = p.las = Mth.lerp(u, 1f, 0.5f);
        p.off = -8.5f * u;
        float swing = Mth.sin(t * 0.11f) * (1 - u * 0.6f);
        p.bx = Mth.lerp(u, 0.04f, -0.12f) + swing * 0.05f;
        p.rlx = 0.5f + 0.25f * u + swing * 0.12f;
        p.llx = 0.62f + 0.25f * u + swing * 0.12f;
        p.rls = p.lls = 0.85f - 0.1f * u; // genoux pliés
        p.rlz = 0.06f;
        p.llz = 0.1f; // jambes croisées
        p.hx = Mth.lerp(u, 0.3f, -0.45f) - shake;
    }

    /**
     * Banc : le rendu couche le corps sur le dos. Mise en place : les bras montent saisir la barre ; ensuite phase 1 =
     * bras tendus, 0 = barre sur la poitrine (bras pliés et coudes écartés). Pieds au sol de part et d'autre du banc,
     * tremblement quand on pousse, tête qui se soulève dans l'effort.
     */
    private static void bench(Pose p, float t, ClientSkills.Gym g, long now, boolean ending) {
        float s = (now - g.since) / (float) GymInput.BENCH_SETUP;
        float ext = ending || s < 1 ? 1 : ease(phase(g));
        float reach = ending ? 1 : ease((s - 0.3f) / 0.35f);
        float ef = ending || s < 1 ? 0 : effort(g);
        float shake = Mth.sin(t * 2.9f) * 0.03f * ef;
        float bend = (1 - ext) * reach;
        p.rax = p.lax = Mth.lerp(reach, 0.15f, -Mth.HALF_PI) + shake;
        p.ray = 0.22f + 0.5f * bend; // prise large, coudes qui s'ouvrent en bas
        p.lay = -p.ray;
        p.ras = p.las = Mth.lerp(bend, 1f, 0.42f);
        p.rArmZ = p.lArmZ = 1.6f * bend;
        // jambes : vers le sol, écartées de chaque côté du banc
        p.rlx = p.llx = 1.25f;
        p.rly = -0.5f;
        p.lly = 0.5f;
        p.rls = p.lls = 0.95f;
        p.hx = -0.15f - 0.25f * ef - 0.1f * (1 - ext);
        p.bx = shake * 0.3f;
    }

    /** Haltères : flexions alternées, l'avant-bras remonte (bras raccourci), descente lente, buste qui compense. */
    private static void curl(Pose p, float t) {
        float c = (t % 36) / 36f;
        float r = c < 0.5f ? 0.5f - 0.5f * Mth.cos(c * 2 * Mth.TWO_PI) : 0, l = c >= 0.5f ? 0.5f - 0.5f * Mth.cos((c - 0.5f) * 2 * Mth.TWO_PI) : 0;
        p.rax = -0.1f - r * 1.35f;
        p.lax = -0.1f - l * 1.35f;
        p.ras = 1 - 0.45f * r;
        p.las = 1 - 0.45f * l;
        p.raz = 0.06f;
        p.laz = -0.06f;
        p.bx = -0.04f * (r + l);
        p.by = (l - r) * 0.08f;
        p.hx = 0.1f;
    }
}
