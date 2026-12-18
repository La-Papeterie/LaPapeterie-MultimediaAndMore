package com.cinematv;

import com.cinematv.forge.ForgeConfigSpec;


/** Réglages de performance côté client (fichier config/cinematv-client.toml). */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue MAX_BROWSERS;
    public static final ForgeConfigSpec.IntValue LOAD_DISTANCE;
    public static final ForgeConfigSpec.IntValue RESOLUTION;
    public static final ForgeConfigSpec.IntValue HEARING_DISTANCE;
    public static final ForgeConfigSpec.IntValue UNLOAD_SECONDS;
    public static final ForgeConfigSpec.BooleanValue ECONOMY;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("performance");
        MAX_BROWSERS = b.comment("Nombre maximum d'écrans actifs en même temps (chaque écran = un navigateur).")
                .defineInRange("maxBrowsers", 3, 1, 16);
        LOAD_DISTANCE = b.comment("Distance (blocs) à partir de laquelle un écran allumé démarre son navigateur.")
                .defineInRange("loadDistance", 48, 8, 256);
        RESOLUTION = b.comment("Largeur en pixels du navigateur (la hauteur suit le format de l'écran).")
                .defineInRange("resolution", 1280, 320, 3840);
        HEARING_DISTANCE = b.comment("Distance (blocs) à laquelle le son de l'écran devient muet.")
                .defineInRange("hearingDistance", 32, 4, 256);
        UNLOAD_SECONDS = b.comment("Secondes sans être affiché avant de fermer le navigateur (libère la mémoire).")
                .defineInRange("unloadSeconds", 30, 2, 600);
        ECONOMY = b.comment("Mode économie (PC modestes) : images du navigateur à 15/s au lieu de 30, JPEG plus léger, un seul navigateur de fond (musique).")
                .define("modeEconomie", false);
        b.pop();
        SPEC = b.build();
    }

    private ClientConfig() {}
}
