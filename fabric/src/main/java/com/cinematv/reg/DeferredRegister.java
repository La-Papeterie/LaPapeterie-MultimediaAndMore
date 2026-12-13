package com.cinematv.reg;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Équivalent minimal du DeferredRegister de Forge : tout est enregistré à l'appel de register(). */
public final class DeferredRegister<T> {
    private final Registry<T> registry;
    private final String modid;
    private final Map<String, RegistryObject<T>> entries = new LinkedHashMap<>();

    private DeferredRegister(Registry<T> r, String modid) { registry = r; this.modid = modid; }

    public static <T> DeferredRegister<T> create(Registry<T> r, String modid) { return new DeferredRegister<>(r, modid); }

    @SuppressWarnings("unchecked")
    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> key, String modid) {
        return new DeferredRegister<>((Registry<T>) BuiltInRegistries.REGISTRY.get(key.location()), modid);
    }

    public <I extends T> RegistryObject<I> register(String name, Supplier<? extends I> s) {
        RegistryObject<I> o = new RegistryObject<>(s);
        entries.put(name, (RegistryObject<T>) (RegistryObject<?>) o);
        return o;
    }

    public void register() {
        for (var e : entries.entrySet()) Registry.register(registry, new ResourceLocation(modid, e.getKey()), e.getValue().create());
    }
}
