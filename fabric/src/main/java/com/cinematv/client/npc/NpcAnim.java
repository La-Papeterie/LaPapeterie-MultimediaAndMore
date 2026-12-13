package com.cinematv.client.npc;

import com.cinematv.entity.ClubNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;

/**
 * Animation des danseuses : emote Emotecraft (via playerAnimator) si les deux mods sont là,
 * sinon une petite danse calculée. Cette classe ne touche pas directement aux classes de ces mods.
 */
public final class NpcAnim {
    private static Boolean available;

    private NpcAnim() {}

    public static boolean available() {
        if (available == null) available = com.cinematv.Plat.loaded("playeranimator") && com.cinematv.Plat.loaded("emotecraft");
        return available;
    }

    /** Applique la pose de danse au modèle (après le setupAnim normal). */
    public static void pose(ClubNpc e, PlayerModel<?> m, float pt) {
        if (!e.dancing()) {
            if (available()) EmoteDriver.stop(e.getId());
            return;
        }
        if (available() && EmoteDriver.pose(e, m, pt)) return;
        float t = (e.tickCount + pt) / 20f * Mth.TWO_PI * 0.5f;
        m.rightArm.xRot = -2.6f + Mth.sin(t) * 0.3f;
        m.leftArm.xRot = -2.6f + Mth.cos(t) * 0.3f;
        m.rightArm.zRot = 0.3f;
        m.leftArm.zRot = -0.3f;
        m.body.yRot = Mth.sin(t) * 0.25f;
        m.head.yRot = Mth.sin(t) * 0.3f;
        m.rightLeg.xRot = Mth.sin(t * 2) * 0.15f;
        m.leftLeg.xRot = -Mth.sin(t * 2) * 0.15f;
    }

    /** Mouvement du corps entier (déhanché, rotation autour de la barre). */
    public static void body(ClubNpc e, PoseStack ps, float pt) {
        if (!e.dancing()) return;
        if (available() && EmoteDriver.body(e, ps, pt)) return;
        float t = (e.tickCount + pt) / 20f * Mth.TWO_PI;
        ps.translate(Mth.sin(t * 0.5f) * 0.06f, Math.abs(Mth.sin(t)) * 0.05f, 0);
    }
}
