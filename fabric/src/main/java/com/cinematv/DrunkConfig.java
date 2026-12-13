package com.cinematv;

import com.cinematv.forge.ForgeConfigSpec;


/** Ivresse (fichier config/cinematv-common.toml) : effets de caméra et de déplacement, durée, progression. */
public final class DrunkConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue CAMERA, MOVEMENT;
    public static final ForgeConfigSpec.DoubleValue CAMERA_INTENSITY, MOVEMENT_INTENSITY, FREQUENCY, DURATION, PROGRESSION;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("ivresse");
        CAMERA = b.comment("Effet de caméra (la vue tangue et penche).").define("cameraActive", true);
        MOVEMENT = b.comment("Effet de déplacement (le joueur zigzague en marchant droit).").define("deplacementActif", true);
        CAMERA_INTENSITY = b.comment("Intensité de l'inclinaison de la caméra (1 = normal, 0 = aucune).")
                .defineInRange("intensiteCamera", 1.0, 0.0, 5.0);
        MOVEMENT_INTENSITY = b.comment("Amplitude du zigzag pendant la marche (1 = normal, 0 = aucun).")
                .defineInRange("intensiteDeplacement", 1.0, 0.0, 5.0);
        FREQUENCY = b.comment("Vitesse de l'oscillation (caméra et zigzag ; 1 = normal, 2 = deux fois plus rapide).")
                .defineInRange("frequence", 1.0, 0.1, 5.0);
        DURATION = b.comment("Durée de l'ivresse (multiplicateur : 1 = normal, 0,5 = deux fois plus courte).")
                .defineInRange("duree", 1.0, 0.1, 10.0);
        PROGRESSION = b.comment("Renforcement par niveau d'ivresse (plus on boit, plus l'effet est fort ; 0 = toujours pareil).")
                .defineInRange("progression", 0.3, 0.0, 2.0);
        b.pop();
        SPEC = b.build();
    }

    private DrunkConfig() {}

    /** Force de l'effet pour un niveau (amplificateur 0 à 4) : 0,45 au premier niveau, puis + progression par niveau. */
    public static float strength(int amplifier) {
        return 0.45f + amplifier * PROGRESSION.get().floatValue();
    }
}
