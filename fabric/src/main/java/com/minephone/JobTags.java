package com.minephone;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Métier affiché devant le nom (« #Métier - pseudo ») : côté serveur et côté client (reçu du serveur). */
public final class JobTags {
    public static final Map<UUID, String> SERVER = new ConcurrentHashMap<>(), CLIENT = new ConcurrentHashMap<>();

    private JobTags() {}

    public static String get(UUID id, boolean client) {
        return (client ? CLIENT : SERVER).get(id);
    }
}
