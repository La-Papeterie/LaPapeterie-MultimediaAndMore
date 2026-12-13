package com.minephone.server;

import com.minephone.compat.EcoBridge;
import com.minephone.compat.Names;
import com.minephone.network.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * MineBusiness : entreprises des joueurs. Un joueur dépose une demande (nom, activité) ; un admin
 * (permission 2) ou un agent de la mairie l'accepte ou la refuse. Chaque entreprise acceptée a son
 * propre compte bancaire (UUID dédié, banque du mod Économie si présent, sinon CréditCraft).
 * Données dans PhoneData.eco.biz : { list: {id → entreprise}, mairie: [uuid…], next: long }.
 */
public final class ServerBusiness {
    public static final String PENDING = "pending", ACCEPTED = "accepted", REFUSED = "refused";

    private ServerBusiness() {}

    static CompoundTag root(PhoneData d) {
        if (!d.eco.contains("biz")) d.eco.put("biz", new CompoundTag());
        return d.eco.getCompound("biz");
    }

    public static CompoundTag list(PhoneData d) {
        CompoundTag r = root(d);
        if (!r.contains("list")) r.put("list", new CompoundTag());
        return r.getCompound("list");
    }

    public static CompoundTag get(PhoneData d, String id) {
        CompoundTag l = list(d);
        return l.contains(id) ? l.getCompound(id) : null;
    }

    /** UUID du compte bancaire d'une entreprise (stable, dérivé de son identifiant). */
    public static UUID accountId(String id) {
        return UUID.nameUUIDFromBytes(("multimedia:entreprise:" + id).getBytes(StandardCharsets.UTF_8));
    }

    /** Révocation d'identité : ses entreprises sont fermées (compte bancaire compris) ; elle quitte les autres. */
    static void removeOwnedBy(MinecraftServer s, PhoneData d, UUID player) {
        CompoundTag l = list(d);
        for (String id : new ArrayList<>(l.getAllKeys())) {
            CompoundTag b = l.getCompound(id);
            if (isOwner(b, player)) {
                UUID acc = accountId(id);
                if (EcoBridge.present()) EcoBridge.close(acc);
                else ServerEco.bankRoot(d).remove(acc.toString());
                l.remove(id);
            } else {
                Tag m = b.get("members");
                if (m instanceof ListTag ml) ml.removeIf(x -> x.getAsString().equals(player.toString())
                        || (x instanceof CompoundTag c && c.getString("uuid").equals(player.toString())));
            }
        }
        d.setDirty();
    }

    // ---------- Rôle « mairie » ----------

    private static ListTag mairie(PhoneData d) {
        CompoundTag r = root(d);
        if (!r.contains("mairie")) r.put("mairie", new ListTag());
        return r.getList("mairie", Tag.TAG_STRING);
    }

    public static boolean isMairie(MinecraftServer s, UUID id) {
        for (Tag t : mairie(PhoneData.get(s))) if (t.getAsString().equals(id.toString())) return true;
        return false;
    }

    public static boolean setMairie(MinecraftServer s, UUID id, boolean on) {
        PhoneData d = PhoneData.get(s);
        ListTag l = mairie(d);
        boolean had = l.removeIf(t -> t.getAsString().equals(id.toString()));
        if (on) l.add(StringTag.valueOf(id.toString()));
        root(d).put("mairie", l);
        d.setDirty();
        return on != had;
    }

    public static boolean canModerate(ServerPlayer p) {
        return p.hasPermissions(2) || isMairie(p.server, p.getUUID());
    }

    // ---------- Membres ----------

    public static boolean isMember(CompoundTag b, UUID id) {
        if (b.getString("owner").equals(id.toString())) return true;
        for (Tag t : b.getList("members", Tag.TAG_STRING)) if (t.getAsString().equals(id.toString())) return true;
        return false;
    }

    public static boolean isOwner(CompoundTag b, UUID id) {
        return b.getString("owner").equals(id.toString());
    }

    /** Identifiants des entreprises acceptées dont le joueur est patron ou membre. */
    public static List<String> of(PhoneData d, UUID player) {
        List<String> out = new ArrayList<>();
        CompoundTag l = list(d);
        for (String k : l.getAllKeys()) {
            CompoundTag b = l.getCompound(k);
            if (b.getString("status").equals(ACCEPTED) && isMember(b, player)) out.add(k);
        }
        return out;
    }

    // ---------- Banque ----------

    static void ensureAccount(MinecraftServer s, String id) {
        CompoundTag b = get(PhoneData.get(s), id);
        if (b == null || !b.getString("status").equals(ACCEPTED)) return;
        if (EcoBridge.present()) EcoBridge.ensureBusiness(accountId(id), "Entreprise " + b.getString("name"));
        else ServerEco.account(PhoneData.get(s), accountId(id));
    }

    public static long balance(MinecraftServer s, String id) {
        ensureAccount(s, id);
        return ServerEco.balance(PhoneData.get(s), accountId(id));
    }

    /** Crédite (ou débite si négatif, sans contrôle de solde) le compte de l'entreprise. */
    public static boolean credit(MinecraftServer s, String id, long cents, String label) {
        CompoundTag b = get(PhoneData.get(s), id);
        if (b == null || !b.getString("status").equals(ACCEPTED)) return false;
        ensureAccount(s, id);
        ServerEco.credit(PhoneData.get(s), accountId(id), cents, label);
        return true;
    }

    /** Enregistre une vente (crédit + ligne dans l'onglet Ventes). */
    public static boolean sale(MinecraftServer s, String id, String source, long cents, String label) {
        if (cents <= 0 || !credit(s, id, cents, label)) return false;
        PhoneData d = PhoneData.get(s);
        CompoundTag b = get(d, id);
        ListTag sales = b.getList("sales", Tag.TAG_COMPOUND);
        CompoundTag x = new CompoundTag();
        x.putLong("ts", System.currentTimeMillis());
        x.putString("src", source == null ? "" : source);
        x.putLong("amt", cents);
        x.putString("label", label == null ? "" : label);
        sales.add(x);
        while (sales.size() > 200) sales.remove(0);
        b.put("sales", sales);
        d.setDirty();
        notifyMembers(s, b, null);
        return true;
    }

    // ---------- Réseau ----------

    private static void toast(ServerPlayer p, String text) {
        CompoundTag t = new CompoundTag();
        t.putString("a", "biz_msg");
        t.putString("text", text);
        Net.toPlayer(p, t);
    }

    private static void notifyMembers(MinecraftServer s, CompoundTag b, String text) {
        for (ServerPlayer o : s.getPlayerList().getPlayers()) {
            if (!isMember(b, o.getUUID())) continue;
            if (text != null) toast(o, text);
            sync(o);
        }
    }

    public static void sync(ServerPlayer p) {
        MinecraftServer s = p.server;
        PhoneData d = PhoneData.get(s);
        CompoundTag r = new CompoundTag();
        r.putString("a", "biz");
        boolean mod = canModerate(p);
        r.putBoolean("mod", mod);
        r.putBoolean("eco", EcoBridge.present());
        ListTag mine = new ListTag(), reqs = new ListTag(), pending = new ListTag();
        CompoundTag l = list(d);
        for (String k : l.getAllKeys()) {
            CompoundTag b = l.getCompound(k);
            String st = b.getString("status");
            if (st.equals(ACCEPTED) && isMember(b, p.getUUID())) {
                CompoundTag v = summary(s, k, b);
                UUID acc = accountId(k);
                ensureAccount(s, k);
                CompoundTag bank = ServerEco.view(d, acc);
                v.putLong("bal", bank.getLong("bal"));
                v.putString("iban", bank.getString("iban"));
                v.put("hist", bank.getList("hist", Tag.TAG_COMPOUND));
                ListTag members = new ListTag();
                members.add(member(s, UUID.fromString(b.getString("owner")), true));
                for (Tag t : b.getList("members", Tag.TAG_STRING)) members.add(member(s, UUID.fromString(t.getAsString()), false));
                v.put("members", members);
                v.put("sales", b.getList("sales", Tag.TAG_COMPOUND).copy());
                v.putBoolean("boss", isOwner(b, p.getUUID()));
                mine.add(v);
            } else if (isOwner(b, p.getUUID())) {
                reqs.add(summary(s, k, b));
            }
            if (mod && st.equals(PENDING)) pending.add(summary(s, k, b));
        }
        r.put("mine", mine);
        r.put("reqs", reqs);
        r.put("pending", pending);
        Net.toPlayer(p, r);
    }

    private static CompoundTag summary(MinecraftServer s, String id, CompoundTag b) {
        CompoundTag v = new CompoundTag();
        v.putString("id", id);
        v.putString("name", b.getString("name"));
        v.putString("act", b.getString("act"));
        v.putString("status", b.getString("status"));
        v.putString("reason", b.getString("reason"));
        v.putLong("ts", b.getLong("ts"));
        v.putString("owner", Names.of(s, UUID.fromString(b.getString("owner")), "?"));
        return v;
    }

    private static CompoundTag member(MinecraftServer s, UUID id, boolean boss) {
        CompoundTag m = new CompoundTag();
        m.putUUID("id", id);
        m.putString("name", Names.of(s, id, "?"));
        m.putBoolean("boss", boss);
        return m;
    }

    public static void handle(ServerPlayer p, CompoundTag t) {
        MinecraftServer s = p.server;
        PhoneData d = PhoneData.get(s);
        String a = t.getString("a");
        if (a.equals("biz_sync")) {
            sync(p);
            return;
        }
        if (a.equals("biz_request")) {
            String name = t.getString("name").trim(), act = t.getString("act").trim();
            if (name.length() < 2 || name.length() > 32 || act.length() < 2 || act.length() > 48) {
                toast(p, "Nom (2-32) et activité (2-48) obligatoires");
                return;
            }
            for (String k : list(d).getAllKeys()) {
                CompoundTag o = list(d).getCompound(k);
                if (!o.getString("status").equals(REFUSED) && o.getString("name").equalsIgnoreCase(name)) {
                    toast(p, "Ce nom d'entreprise est déjà pris");
                    return;
                }
            }
            int open = 0;
            for (String k : list(d).getAllKeys()) {
                CompoundTag o = list(d).getCompound(k);
                if (o.getString("status").equals(PENDING) && isOwner(o, p.getUUID())) open++;
            }
            if (open >= 3) {
                toast(p, "Tu as déjà 3 demandes en attente");
                return;
            }
            String id = Long.toString(d.id());
            CompoundTag b = new CompoundTag();
            b.putString("name", name);
            b.putString("act", act);
            b.putString("owner", p.getUUID().toString());
            b.putString("status", PENDING);
            b.putLong("ts", System.currentTimeMillis());
            b.put("members", new ListTag());
            b.put("sales", new ListTag());
            list(d).put(id, b);
            d.setDirty();
            toast(p, "Demande envoyée à la mairie");
            sync(p);
            for (ServerPlayer o : s.getPlayerList().getPlayers()) {
                if (o != p && canModerate(o)) {
                    toast(o, "Nouvelle demande d'entreprise : " + name);
                    sync(o);
                }
            }
            return;
        }
        CompoundTag b = get(d, t.getString("id"));
        if (b == null) return;
        String id = t.getString("id");
        switch (a) {
            case "biz_decide" -> {
                if (!canModerate(p) || !b.getString("status").equals(PENDING)) return;
                boolean ok = t.getBoolean("ok");
                String reason = t.getString("reason").trim();
                if (reason.length() > 80) reason = reason.substring(0, 80);
                b.putString("status", ok ? ACCEPTED : REFUSED);
                b.putString("reason", reason);
                b.putString("by", Names.of(p));
                b.putLong("decided", System.currentTimeMillis());
                d.setDirty();
                if (ok) ensureAccount(s, id);
                toast(p, (ok ? "Entreprise acceptée : " : "Demande refusée : ") + b.getString("name"));
                ServerPlayer owner = s.getPlayerList().getPlayer(UUID.fromString(b.getString("owner")));
                if (owner != null) {
                    toast(owner, ok ? "« " + b.getString("name") + " » est créée ! Son compte est ouvert."
                            : "Demande « " + b.getString("name") + " » refusée" + (reason.isEmpty() ? "" : " : " + reason));
                    sync(owner);
                }
                for (ServerPlayer o : s.getPlayerList().getPlayers()) if (canModerate(o)) sync(o);
            }
            case "biz_withdraw" -> {
                // Virement entreprise → compte perso (patron uniquement).
                if (!isOwner(b, p.getUUID()) || !b.getString("status").equals(ACCEPTED)) return;
                long amt = t.getLong("amt");
                if (amt <= 0 || amt > balance(s, id)) {
                    toast(p, "Solde de l'entreprise insuffisant");
                    return;
                }
                String who = Names.of(p);
                if (EcoBridge.present()) {
                    if (!EcoBridge.transfer(accountId(id), p.getUUID(), amt, "Virement vers " + who)) {
                        toast(p, "Virement refusé par la banque");
                        return;
                    }
                } else {
                    ServerEco.credit(d, accountId(id), -amt, "Virement vers " + who);
                    ServerEco.credit(d, p.getUUID(), amt, "Virement de " + b.getString("name"));
                }
                toast(p, "Virement effectué : " + ServerEco.money(amt));
                ServerEco.sync(p);
                notifyMembers(s, b, null);
            }
            case "biz_deposit" -> {
                // Compte perso → entreprise (tout membre).
                if (!isMember(b, p.getUUID()) || !b.getString("status").equals(ACCEPTED)) return;
                long amt = t.getLong("amt");
                if (amt <= 0 || amt > ServerEco.balance(d, p.getUUID())) {
                    toast(p, "Solde personnel insuffisant");
                    return;
                }
                ensureAccount(s, id);
                String who = Names.of(p);
                if (EcoBridge.present()) {
                    if (!EcoBridge.transfer(p.getUUID(), accountId(id), amt, "Apport de " + who)) {
                        toast(p, "Virement refusé par la banque");
                        return;
                    }
                } else {
                    ServerEco.credit(d, p.getUUID(), -amt, "Apport à " + b.getString("name"));
                    ServerEco.credit(d, accountId(id), amt, "Apport de " + who);
                }
                toast(p, "Apport effectué : " + ServerEco.money(amt));
                ServerEco.sync(p);
                notifyMembers(s, b, null);
            }
            case "biz_member_add" -> {
                if (!isOwner(b, p.getUUID())) return;
                ServerPlayer o = s.getPlayerList().getPlayerByName(t.getString("player").trim());
                if (o == null) {
                    toast(p, "Joueur introuvable (il doit être connecté)");
                    return;
                }
                if (isMember(b, o.getUUID())) {
                    toast(p, "Déjà membre");
                    return;
                }
                ListTag m = b.getList("members", Tag.TAG_STRING);
                m.add(StringTag.valueOf(o.getUUID().toString()));
                b.put("members", m);
                d.setDirty();
                toast(o, "Tu as rejoint l'entreprise « " + b.getString("name") + " »");
                notifyMembers(s, b, null);
            }
            case "biz_member_remove" -> {
                UUID who = t.getUUID("who");
                boolean self = who.equals(p.getUUID());
                if (!isOwner(b, p.getUUID()) && !self) return;
                if (isOwner(b, who)) return;
                ListTag m = b.getList("members", Tag.TAG_STRING);
                m.removeIf(x -> x.getAsString().equals(who.toString()));
                b.put("members", m);
                d.setDirty();
                notifyMembers(s, b, null);
                ServerPlayer o = s.getPlayerList().getPlayer(who);
                if (o != null) {
                    toast(o, "Tu ne fais plus partie de « " + b.getString("name") + " »");
                    sync(o);
                }
            }
            default -> {}
        }
    }
}
