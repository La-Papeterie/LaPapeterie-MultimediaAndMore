package com.cinematv.client.drink;

import net.minecraft.client.Minecraft;

/**
 * Ivresse côté client : la caméra tangue et penche, et la marche zigzague (un pas tout droit dévie à gauche puis à
 * droite). Plus fort selon le niveau d'ivresse ; tout est réglable dans config/cinematv-common.toml.
 */
public final class DrunkCamera {
    private static float strength;

    private DrunkCamera() {}

    private static float target() {
        var p = Minecraft.getInstance().player;
        if (p == null) return 0;
        var e = p.getEffect(com.cinematv.CinemaTV.DRUNK.get());
        if (e == null) return 0;
        float s = com.cinematv.DrunkConfig.strength(e.getAmplifier());
        if (e.getDuration() < 400) s *= e.getDuration() / 400f; // dégrisement progressif
        return s;
    }

    private static double freq() {
        return com.cinematv.DrunkConfig.FREQUENCY.get();
    }

    /** Fabric : appelé juste après Camera.setup ; retourne le roulis (degrés) à appliquer à la vue. */
    public static float angles(net.minecraft.client.Camera cam, float partialTick) {
        strength += (target() - strength) * 0.02f;
        if (strength < 0.005f || !com.cinematv.DrunkConfig.CAMERA.get()) return 0;
        float k = strength * com.cinematv.DrunkConfig.CAMERA_INTENSITY.get().floatValue();
        double t = (Minecraft.getInstance().player.tickCount + partialTick) / 20.0 * freq();
        // La vue penche du côté où le joueur dévie (même rythme que le zigzag)
        cam.setRotation((float) (cam.getYRot() + Math.sin(t * 0.43) * 4 * k), (float) (cam.getXRot() + Math.cos(t * 0.61) * 3 * k));
        return (float) (Math.sin(t * 0.9) * 7 * k);
    }

    /** Zigzag : quand on avance, le mouvement est dévié alternativement à gauche et à droite. */
    public static void move(net.minecraft.client.player.LocalPlayer player, net.minecraft.client.player.Input in) {
        if (strength < 0.005f || !com.cinematv.DrunkConfig.MOVEMENT.get()) return;
        if (Math.abs(in.forwardImpulse) < 0.01f && Math.abs(in.leftImpulse) < 0.01f) return;
        double t = player.tickCount / 20.0 * freq();
        float k = strength * com.cinematv.DrunkConfig.MOVEMENT_INTENSITY.get().floatValue();
        float side = (float) (Math.sin(t * 0.9) * 0.55 * k + Math.sin(t * 2.3) * 0.12 * k);
        in.leftImpulse = Math.max(-1f, Math.min(1f, in.leftImpulse + side * Math.max(0.4f, Math.abs(in.forwardImpulse))));
        // Petites hésitations : on ralentit par moments
        in.forwardImpulse *= (float) (1 - 0.15 * k * (0.5 + 0.5 * Math.sin(t * 1.7)));
    }

    public static double fov(double fov, float partialTick) {
        if (strength < 0.005f || !com.cinematv.DrunkConfig.CAMERA.get()) return fov;
        double t = (Minecraft.getInstance().player.tickCount + partialTick) / 20.0 * freq();
        return fov * (1 + Math.sin(t * 0.8) * 0.06 * strength);
    }
}
