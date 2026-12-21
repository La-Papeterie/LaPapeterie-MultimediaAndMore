package com.minephone.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** Données MineTravail reçues du serveur (offres, mes candidatures, mon poste ; tout pour les agents de la ville). */
public final class ClientJobs {
    public static final List<CompoundTag> offers = new ArrayList<>(), myApps = new ArrayList<>(), apps = new ArrayList<>(), staff = new ArrayList<>();
    public static CompoundTag myJob = new CompoundTag();
    public static boolean loaded, admin, logged;

    private ClientJobs() {}

    public static void request() {
        send("job_sync", new CompoundTag());
    }

    public static void send(String a, CompoundTag t) {
        t.putString("a", a);
        com.minephone.network.Net.toServer(t);
    }

    static void update(CompoundTag t) {
        admin = t.getBoolean("admin");
        logged = t.getBoolean("logged");
        fill(offers, t, "offers");
        fill(myApps, t, "myApps");
        fill(apps, t, "apps");
        fill(staff, t, "staff");
        myJob = t.getCompound("myJob");
        loaded = true;
    }

    private static void fill(List<CompoundTag> l, CompoundTag t, String k) {
        l.clear();
        for (Tag x : t.getList(k, Tag.TAG_COMPOUND)) l.add((CompoundTag) x);
    }

    public static CompoundTag offer(long id) {
        for (CompoundTag o : offers) if (o.getLong("id") == id) return o;
        return null;
    }

    public static String status(String s) {
        return switch (s) {
            case "ok" -> "Acceptée";
            case "no" -> "Refusée";
            default -> "En attente";
        };
    }
}
