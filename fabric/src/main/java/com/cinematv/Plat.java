package com.cinematv;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Path;
import java.util.function.Supplier;

/** Petits remplaçants Fabric des utilitaires Forge. */
public final class Plat {
    private Plat() {}
    public static boolean loaded(String id) { return FabricLoader.getInstance().isModLoaded(id); }
    public static Path config() { return FabricLoader.getInstance().getConfigDir(); }
    public static boolean isClient() { return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT; }
    public static void client(Supplier<Runnable> r) { if (isClient()) r.get().run(); }
    public static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("0.0.0");
    }
}
