package com.cinematv.forge;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;

/** Remplaçant Fabric minimal de ForgeConfigSpec : valeurs lues dans config/<nom>.properties (créé avec les défauts). */
public final class ForgeConfigSpec {
    private final List<ConfigValue<?>> values;
    private ForgeConfigSpec(List<ConfigValue<?>> v) { values = v; }

    public void load(String fileName) {
        Path file = com.cinematv.Plat.config().resolve(fileName);
        Properties p = new Properties();
        try {
            if (Files.exists(file)) try (Reader r = Files.newBufferedReader(file)) { p.load(r); }
            boolean missing = false;
            for (ConfigValue<?> v : values) {
                String s = p.getProperty(v.key);
                if (s == null) { p.setProperty(v.key, String.valueOf(v.def)); missing = true; }
                else v.read(s.trim());
            }
            if (missing) try (Writer w = Files.newBufferedWriter(file)) { p.store(w, null); }
        } catch (IOException e) {
            com.cinematv.CinemaTV.LOGGER.warn("Config {} illisible", fileName, e);
        }
    }

    public static class ConfigValue<T> {
        final String key; final T def; final Function<String, T> parse; final T min, max; T value;
        ConfigValue(String k, T d, Function<String, T> p, T min, T max) { key = k; def = d; parse = p; this.min = min; this.max = max; value = d; }
        @SuppressWarnings({"unchecked", "rawtypes"})
        void read(String s) {
            try {
                T v = parse.apply(s);
                if (min != null && ((Comparable) v).compareTo(min) < 0) v = min;
                if (max != null && ((Comparable) v).compareTo(max) > 0) v = max;
                value = v;
            } catch (RuntimeException e) { value = def; }
        }
        public T get() { return value; }
        public void set(T v) { value = v; }
    }
    public static final class BooleanValue extends ConfigValue<Boolean> { BooleanValue(String k, boolean d) { super(k, d, Boolean::parseBoolean, null, null); } }
    public static final class IntValue extends ConfigValue<Integer> { IntValue(String k, int d, int a, int b) { super(k, d, Integer::parseInt, a, b); } }
    public static final class DoubleValue extends ConfigValue<Double> { DoubleValue(String k, double d, double a, double b) { super(k, d, Double::parseDouble, a, b); } }

    public static final class Builder {
        private final List<ConfigValue<?>> values = new ArrayList<>();
        private final List<String> path = new ArrayList<>();
        private String key(String n) { return path.isEmpty() ? n : String.join(".", path) + "." + n; }
        private <V extends ConfigValue<?>> V add(V v) { values.add(v); return v; }
        public Builder push(String s) { path.add(s); return this; }
        public Builder pop() { path.remove(path.size() - 1); return this; }
        public Builder comment(String... c) { return this; }
        public BooleanValue define(String n, boolean d) { return add(new BooleanValue(key(n), d)); }
        public IntValue defineInRange(String n, int d, int a, int b) { return add(new IntValue(key(n), d, a, b)); }
        public DoubleValue defineInRange(String n, double d, double a, double b) { return add(new DoubleValue(key(n), d, a, b)); }
        public ForgeConfigSpec build() { return new ForgeConfigSpec(values); }
    }
}
