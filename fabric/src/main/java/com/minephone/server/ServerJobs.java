package com.minephone.server;

import com.minephone.JobTags;
import com.minephone.network.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * MineTravail : offres d'emploi publiées par les agents de la ville (op), candidatures des joueurs connectés à
 * MineConnect, embauche (« #Métier - pseudo ») et salaire versé chaque jour de jeu travaillé sur le compte CréditCraft.
 */
public final class ServerJobs {
    private ServerJobs() {}

    /** offers : liste d'offres ; apps : candidatures ; staff : uuid → {job, since} ; seen : uuids ayant travaillé aujourd'hui. */
    static CompoundTag root(PhoneData d) {
        if (!d.eco.contains("jobs")) d.eco.put("jobs", new CompoundTag());
        return d.eco.getCompound("jobs");
    }

    static ListTag list(CompoundTag r, String k) {
        if (!r.contains(k)) r.put(k, new ListTag());
        return r.getList(k, Tag.TAG_COMPOUND);
    }

    static CompoundTag staff(CompoundTag r) {
        if (!r.contains("staff")) r.put("staff", new CompoundTag());
        return r.getCompound("staff");
    }

    static CompoundTag offer(CompoundTag r, long id) {
        for (Tag x : list(r, "offers")) if (((CompoundTag) x).getLong("id") == id) return (CompoundTag) x;
        return null;
    }

    static int employees(CompoundTag r, long job) {
        int n = 0;
        CompoundTag s = staff(r);
        for (String k : s.getAllKeys()) if (s.getCompound(k).getLong("job") == job) n++;
        return n;
    }

    /** Recharge les préfixes « #Métier » (démarrage, embauche, renvoi, renommage d'une offre). */
    public static void reloadTags(MinecraftServer server) {
        CompoundTag r = root(PhoneData.get(server)), s = staff(r);
        JobTags.SERVER.clear();
        for (String k : s.getAllKeys()) {
            CompoundTag o = offer(r, s.getCompound(k).getLong("job"));
            if (o != null) JobTags.SERVER.put(UUID.fromString(k), o.getString("tag"));
        }
        CompoundTag t = tagsPacket();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) Net.toPlayer(p, t.copy());
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), server.getPlayerList().getPlayers()));
    }

    static CompoundTag tagsPacket() {
        CompoundTag t = new CompoundTag(), m = new CompoundTag();
        JobTags.SERVER.forEach((id, tag) -> m.putString(id.toString(), tag));
        t.putString("a", "job_tags");
        t.put("tags", m);
        return t;
    }

    public static void join(ServerPlayer p) {
        if (JobTags.SERVER.isEmpty() && !staff(root(PhoneData.get(p.server))).isEmpty()) reloadTags(p.server);
        Net.toPlayer(p, tagsPacket());
    }

    private static void toast(ServerPlayer p, String text) {
        if (p == null) return;
        CompoundTag t = new CompoundTag();
        t.putString("a", "eco_msg");
        t.putString("app", "minetravail");
        t.putString("text", text);
        Net.toPlayer(p, t);
    }

    private static void mail(MinecraftServer s, String to, String subj, String body) {
        if (to != null && !to.isEmpty()) ServerMail.deliver(s, "recrutement@minetravail.fr", to, subj, body);
    }

    // ------------------------------------------------ salaire

    private static long lastDay = -1;

    /** Chaque seconde : note qui a travaillé ; au lever du jour, verse le salaire de la veille. */
    public static void tick(MinecraftServer s) {
        if (s.getTickCount() % 20 != 0) return;
        PhoneData d = PhoneData.get(s);
        CompoundTag r = root(d), st = staff(r);
        if (st.isEmpty()) return;
        CompoundTag seen = r.getCompound("seen");
        for (ServerPlayer p : s.getPlayerList().getPlayers())
            if (st.contains(p.getUUID().toString()) && !seen.contains(p.getUUID().toString())) seen.putBoolean(p.getUUID().toString(), true);
        r.put("seen", seen);
        long day = s.overworld().getDayTime() / 24000;
        if (lastDay < 0) lastDay = r.contains("day") ? r.getLong("day") : day;
        if (day <= lastDay) return;
        lastDay = day;
        r.putLong("day", day);
        // shortcut: un salaire par jour de jeu où le joueur s'est connecté, payé par la ville (argent créé) ; à relier à un compte « Mairie » si l'économie le demande
        for (String k : seen.getAllKeys()) {
            if (!st.contains(k)) continue;
            CompoundTag o = offer(r, st.getCompound(k).getLong("job"));
            if (o == null || o.getLong("salary") <= 0) continue;
            UUID id = UUID.fromString(k);
            ServerEco.credit(d, id, o.getLong("salary"), "Salaire MineTravail - " + o.getString("name"));
            toast(s.getPlayerList().getPlayer(id), "Salaire versé : " + ServerEco.money(o.getLong("salary")));
        }
        r.put("seen", new CompoundTag());
        d.setDirty();
    }

    // ------------------------------------------------ paquets « job_* »

    public static void handle(ServerPlayer p, CompoundTag t) {
        PhoneData d = PhoneData.get(p.server);
        CompoundTag r = root(d);
        boolean admin = p.hasPermissions(2);
        String a = t.getString("a");
        boolean logged = ServerMail.session(d, p) != null;
        switch (a) {
            case "job_sync" -> {}
            case "job_apply" -> {
                CompoundTag o = offer(r, t.getLong("job"));
                if (!logged) {
                    toast(p, "Connecte-toi à MineConnect pour postuler");
                    break;
                }
                if (o == null || !o.getBoolean("open")) {
                    toast(p, "Cette offre n'est plus disponible");
                    break;
                }
                for (Tag x : list(r, "apps")) {
                    CompoundTag ap = (CompoundTag) x;
                    if (ap.getUUID("player").equals(p.getUUID()) && ap.getLong("job") == o.getLong("id") && ap.getString("status").equals("wait")) {
                        toast(p, "Candidature déjà envoyée");
                        return;
                    }
                }
                CompoundTag ap = new CompoundTag();
                ap.putLong("id", d.id());
                ap.putLong("job", o.getLong("id"));
                ap.putUUID("player", p.getUUID());
                ap.putString("name", ServerEco.name(p.server, p.getUUID()));
                ap.putString("email", ServerMail.email(p));
                ap.putString("text", clip(t.getString("text"), 400));
                ap.putString("status", "wait");
                ap.putLong("ts", System.currentTimeMillis());
                list(r, "apps").add(ap);
                toast(p, "Candidature envoyée : " + o.getString("name"));
            }
            case "job_cancel" -> list(r, "apps").removeIf(x -> ((CompoundTag) x).getLong("id") == t.getLong("app")
                    && ((CompoundTag) x).getUUID("player").equals(p.getUUID()) && ((CompoundTag) x).getString("status").equals("wait"));
            case "job_quit" -> {
                if (staff(r).contains(p.getUUID().toString())) {
                    staff(r).remove(p.getUUID().toString());
                    reloadTags(p.server);
                    toast(p, "Tu as démissionné");
                }
            }
            default -> {
                if (!admin) return;
                admin(p, d, r, a, t);
            }
        }
        d.setDirty();
        send(p, d, r, admin, logged);
    }

    private static void admin(ServerPlayer p, PhoneData d, CompoundTag r, String a, CompoundTag t) {
        switch (a) {
            case "job_save" -> {
                CompoundTag o = t.getLong("id") == 0 ? null : offer(r, t.getLong("id"));
                if (o == null) {
                    o = new CompoundTag();
                    o.putLong("id", d.id());
                    o.putLong("created", System.currentTimeMillis());
                    list(r, "offers").add(o);
                }
                String name = clip(t.getString("name"), 32);
                if (name.isBlank()) return;
                o.putString("name", name);
                String tag = clip(t.getString("tag").replace("#", ""), 20);
                o.putString("tag", tag.isBlank() ? name : tag);
                o.putString("desc", clip(t.getString("desc"), 600));
                o.putString("place", clip(t.getString("place"), 40));
                o.putLong("salary", Math.max(0, Math.min(100_000_00L, t.getLong("salary"))));
                o.putInt("places", Math.max(0, Math.min(99, t.getInt("places"))));
                o.putBoolean("open", t.getBoolean("open"));
                reloadTags(p.server);
            }
            case "job_delete" -> {
                long id = t.getLong("id");
                list(r, "offers").removeIf(x -> ((CompoundTag) x).getLong("id") == id);
                CompoundTag st = staff(r);
                for (String k : List.copyOf(st.getAllKeys())) if (st.getCompound(k).getLong("job") == id) st.remove(k);
                reloadTags(p.server);
            }
            case "job_decide" -> {
                for (Tag x : list(r, "apps")) {
                    CompoundTag ap = (CompoundTag) x;
                    if (ap.getLong("id") != t.getLong("app") || !ap.getString("status").equals("wait")) continue;
                    CompoundTag o = offer(r, ap.getLong("job"));
                    if (o == null) return;
                    boolean yes = t.getBoolean("accept");
                    if (yes && o.getInt("places") > 0 && employees(r, o.getLong("id")) >= o.getInt("places")) {
                        toast(p, "Plus de poste libre pour " + o.getString("name"));
                        return;
                    }
                    ap.putString("status", yes ? "ok" : "no");
                    ap.putString("note", clip(t.getString("note"), 200));
                    ap.putString("by", p.getGameProfile().getName());
                    UUID who = ap.getUUID("player");
                    ServerPlayer target = p.server.getPlayerList().getPlayer(who);
                    if (yes) {
                        CompoundTag e = new CompoundTag();
                        e.putLong("job", o.getLong("id"));
                        e.putLong("since", System.currentTimeMillis());
                        staff(r).put(who.toString(), e);
                        reloadTags(p.server);
                    }
                    String msg = yes ? "Félicitations ! Tu es embauché(e) : " + o.getString("name") + " (" + ServerEco.money(o.getLong("salary")) + " par jour)."
                            : "Ta candidature pour « " + o.getString("name") + " » n'a pas été retenue.";
                    if (!ap.getString("note").isEmpty()) msg += "\n\nMessage de la mairie : " + ap.getString("note");
                    mail(p.server, ap.getString("email"), "MineTravail : " + o.getString("name"), msg);
                    toast(target, yes ? "Embauché(e) : " + o.getString("name") : "Candidature refusée : " + o.getString("name"));
                    return;
                }
            }
            case "job_fire" -> {
                String k = t.getUUID("player").toString();
                if (staff(r).contains(k)) {
                    staff(r).remove(k);
                    reloadTags(p.server);
                    toast(p.server.getPlayerList().getPlayer(t.getUUID("player")), "Tu as été retiré(e) de ton poste");
                }
            }
            default -> {}
        }
    }

    private static String clip(String s, int n) {
        s = s.replaceAll("[\\p{Cntrl}&&[^\n]]", "").trim();
        return s.length() > n ? s.substring(0, n) : s;
    }

    static void send(ServerPlayer p, PhoneData d, CompoundTag r, boolean admin, boolean logged) {
        CompoundTag out = new CompoundTag();
        out.putString("a", "jobs");
        out.putBoolean("admin", admin);
        out.putBoolean("logged", logged);
        ListTag offers = new ListTag();
        for (Tag x : list(r, "offers")) {
            CompoundTag o = ((CompoundTag) x).copy();
            if (!o.getBoolean("open") && !admin) continue;
            o.putInt("taken", employees(r, o.getLong("id")));
            offers.add(o);
        }
        out.put("offers", offers);
        ListTag mine = new ListTag(), all = new ListTag();
        for (Tag x : list(r, "apps")) {
            CompoundTag ap = (CompoundTag) x;
            if (ap.getUUID("player").equals(p.getUUID())) mine.add(ap.copy());
            if (admin) all.add(ap.copy());
        }
        out.put("myApps", mine);
        CompoundTag me = staff(r).getCompound(p.getUUID().toString());
        if (me.contains("job")) out.put("myJob", me.copy());
        if (admin) {
            out.put("apps", all);
            ListTag st = new ListTag();
            CompoundTag s = staff(r);
            for (String k : s.getAllKeys()) {
                CompoundTag e = s.getCompound(k).copy();
                e.putUUID("player", UUID.fromString(k));
                e.putString("name", ServerEco.name(p.server, UUID.fromString(k)));
                st.add(e);
            }
            out.put("staff", st);
        }
        Net.toPlayer(p, out);
    }
}
