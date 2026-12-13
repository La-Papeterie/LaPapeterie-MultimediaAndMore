package com.cinematv.reg;

import java.util.function.Supplier;

public final class RegistryObject<T> implements Supplier<T> {
    private final Supplier<? extends T> factory;
    private T value;
    RegistryObject(Supplier<? extends T> f) { factory = f; }
    T create() { return value = factory.get(); }
    @Override public T get() {
        if (value == null) throw new IllegalStateException("Objet pas encore enregistré");
        return value;
    }
}
