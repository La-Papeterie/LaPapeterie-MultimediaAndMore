package com.cinematv.forge;

import net.minecraft.resources.ResourceLocation;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class NetworkRegistry {
    private NetworkRegistry() {}

    public static SimpleChannel newSimpleChannel(ResourceLocation name, Supplier<String> version, Predicate<String> client, Predicate<String> server) {
        return new SimpleChannel(name);
    }
}
