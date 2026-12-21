package com.minephone.compat;

import com.minephone.skills.client.SkillHud;
import de.maxhenkel.voicechat.VoicechatClient;

/** Icône micro de Simple Voice Chat : par défaut en bas à gauche, sous notre HUD ; elle est dessinée près des compétences. */
public final class VoiceHud {
    private VoiceHud() {}

    /** Le HUD est affiché et le joueur a gardé la position d'origine : sinon, on respecte la sienne. */
    private static boolean covered() {
        var c = VoicechatClient.CLIENT_CONFIG;
        return SkillHud.height() > 0 && c.hudIconPosX.get() == 16 && c.hudIconPosY.get() == -16;
    }

    public static int x(int x) {
        return covered() ? -Math.round(127 * SkillHud.zoom()) : x;
    }

    public static int y(int y) {
        return covered() ? -Math.round(17.5f * SkillHud.zoom() - 8 + SkillHud.lift()) : y;
    }
}
