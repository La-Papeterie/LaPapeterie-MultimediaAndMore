package com.cinematv.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Si la taille d'interface de Minecraft est trop grande pour un écran du mod, on la baisse (d'un cran entier,
 * texte net) tant que l'écran est ouvert : tout reste visible et cliquable. Rétablie à la fermeture.
 */
public final class GuiFit {
    private static boolean lowered;

    private GuiFit() {}

    /** Taille minimale (en points d'interface) voulue par un écran, ou null s'il n'est pas concerné. */
    private static int[] need(Screen s) {
        String n = s.getClass().getName();
        if (!n.startsWith("com.cinematv.")) return null;
        if (n.endsWith("PhoneScreen")) return new int[]{200, 342};
        return new int[]{480, 300};
    }

    /** Fabric : appelé par ScreenMixin dans Screen.init(Minecraft, int, int), une fois width/height posés. */
    public static void onInit(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        Window win = mc.getWindow();
        int[] n = need(screen);
        int normal = win.calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode());
        if (n == null && !lowered) return; // écran d'un autre mod : on n'y touche pas
        int scale = normal;
        if (n != null) while (scale > 1 && (win.getWidth() / scale < n[0] || win.getHeight() / scale < n[1])) scale--;
        if (scale != (int) win.getGuiScale()) {
            win.setGuiScale(scale);
            lowered = scale != normal;
            screen.width = win.getGuiScaledWidth();
            screen.height = win.getGuiScaledHeight();
        }
    }

    /** Fabric : appelé par MinecraftMixin (setScreen) quand l'écran courant est remplacé. */
    public static void onClose(Screen closing) {
        if (!lowered) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null && mc.screen != closing) return;
        lowered = false;
        mc.execute(() -> {
            if (mc.screen == null) {
                Window win = mc.getWindow();
                win.setGuiScale(win.calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode()));
            }
        });
    }
}
