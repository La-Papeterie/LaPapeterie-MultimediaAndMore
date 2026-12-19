package com.minephone.server;

import com.minephone.MinePhone;
import com.minephone.compat.FinesBridge;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Permis de conduire : demandé sur l'ANTS (250 €), 12 points, -3 points par tranche de 5 km/h d'excès
 * une fois l'amende réglée (mod Véhicules), annulé à 0 point. Sans permis valide : pas de conduite ni de carte grise.
 */
public final class ServerPermit {
    public static final long PRICE = 250_00;
    public static final int POINTS = 12;

    private ServerPermit() {}

    static CompoundTag root(PhoneData d) {
        if (!d.eco.contains("permits")) d.eco.put("permits", new CompoundTag());
        return d.eco.getCompound("permits");
    }

    public static CompoundTag permit(PhoneData d, UUID player) {
        return root(d).getCompound(player.toString());
    }

    public static boolean valid(MinecraftServer s, UUID player) {
        CompoundTag p = permit(PhoneData.get(s), player);
        return !p.isEmpty() && p.getBoolean("valid") && p.getInt("points") > 0;
    }

    /** Demande de permis depuis l'ANTS. */
    public static void request(ServerPlayer p) {
        PhoneData d = PhoneData.get(p.server);
        CompoundTag id = ServerEco.identity(d, p.getUUID());
        if (id.getString("nom").isEmpty()) {
            ServerMail.msg(p, "ants", "Il faut d'abord une carte d'identité (Info.gouv)");
            return;
        }
        if (valid(p.server, p.getUUID())) {
            ServerMail.msg(p, "ants", "Tu as déjà un permis valide");
            return;
        }
        if (ServerEco.balance(d, p.getUUID()) < PRICE) {
            ServerMail.msg(p, "ants", "Solde insuffisant : le permis coûte " + ServerEco.money(PRICE));
            return;
        }
        ServerEco.credit(d, p.getUUID(), -PRICE, "ANTS · Permis de conduire");
        CompoundTag pm = new CompoundTag();
        pm.putString("nom", id.getString("nom"));
        pm.putString("prenom", id.getString("prenom"));
        pm.putString("naissance", id.getString("naissance"));
        pm.putString("lieu", id.getString("lieu"));
        StringBuilder num = new StringBuilder();
        java.util.Random r = new java.util.Random();
        for (int i = 0; i < 12; i++) num.append(r.nextInt(10));
        pm.putString("numero", num.toString());
        pm.putLong("delivre", System.currentTimeMillis());
        pm.putInt("points", POINTS);
        pm.putBoolean("valid", true);
        pm.put("log", new ListTag());
        root(d).put(p.getUUID().toString(), pm);
        d.setDirty();
        giveCard(p, pm);
        ServerMail.toPlayer(p.server, p.getUUID(), "permis@ants.gouv.fr", "Votre permis de conduire",
                "Votre permis de conduire n° " + pm.getString("numero") + " est délivré avec 12 points.\nBonne route !");
        ServerMail.msg(p, "ants", "Permis délivré (12 points) : la carte t'a été remise");
        ServerEco.sync(p);
    }

    public static void giveCard(ServerPlayer p, CompoundTag pm) {
        var item = com.minephone.item.LicenseItem.create(p.getUUID(), pm);
        if (!p.getInventory().add(item)) p.drop(item, false);
    }

    /** Retrait de points (flash) ; annulation à 0. */
    public static void removePoints(MinecraftServer s, UUID player, int pts, String reason) {
        PhoneData d = PhoneData.get(s);
        CompoundTag pm = permit(d, player);
        if (pm.isEmpty() || !pm.getBoolean("valid")) return;
        int left = Math.max(0, pm.getInt("points") - pts);
        pm.putInt("points", left);
        CompoundTag e = new CompoundTag();
        e.putLong("ts", System.currentTimeMillis());
        e.putInt("pts", -pts);
        e.putString("reason", reason);
        ListTag log = pm.getList("log", Tag.TAG_COMPOUND);
        log.add(e);
        pm.put("log", log);
        String body = "Retrait de " + pts + " point(s) : " + reason + ".\nPoints restants : " + left + "/12.";
        if (left == 0) {
            pm.putBoolean("valid", false);
            pm.putLong("annule", System.currentTimeMillis());
            body += "\n\nVotre permis est ANNULÉ. Vous devez repasser votre permis sur ants.gouv.fr.";
        }
        d.setDirty();
        ServerMail.toPlayer(s, player, "points@ants.gouv.fr", left == 0 ? "Permis annulé" : "Retrait de points", body);
        ServerPlayer o = s.getPlayerList().getPlayer(player);
        if (o != null) {
            o.sendSystemMessage(Component.literal("Permis : -" + pts + " point(s), il t'en reste " + left + "/12"
                    + (left == 0 ? " · PERMIS ANNULÉ" : "")).withStyle(left == 0 ? ChatFormatting.RED : ChatFormatting.GOLD));
            ServerEco.sync(o);
            refreshCards(o);
        }
    }

    /** Barème français : <20 km/h → 1 pt, 20-29 → 2, 30-39 → 3, 40-49 → 4, ≥50 → 6. */
    public static int pointsFor(int excess) {
        if (excess < 20) return 1;
        if (excess < 30) return 2;
        if (excess < 40) return 3;
        if (excess < 50) return 4;
        return 6;
    }

    /** Met à jour les cartes de permis physiques du joueur (points, annulation). */
    public static void refreshCards(ServerPlayer p) {
        CompoundTag pm = permit(PhoneData.get(p.server), p.getUUID());
        if (pm.isEmpty()) return;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var st = inv.getItem(i);
            if (!(st.getItem() instanceof com.minephone.item.LicenseItem)) continue;
            CompoundTag d = com.minephone.item.LicenseItem.data(st);
            if (!d.hasUUID("owner") || !d.getUUID("owner").equals(p.getUUID()) || !d.getString("numero").equals(pm.getString("numero"))) continue;
            d.putInt("points", pm.getInt("points"));
            d.putBoolean("valid", pm.getBoolean("valid"));
            if (!pm.getBoolean("valid")) st.setHoverName(Component.literal("Permis de conduire · ANNULÉ").withStyle(x -> x.withItalic(false).withColor(ChatFormatting.RED)));
        }
    }

    // ---------- Liaison avec le mod Véhicules ----------

    private static int tick;

    public static void tick(MinecraftServer s) {
        if (!FinesBridge.present() || ++tick % 10 != 0) return;
        PhoneData d = PhoneData.get(s);
        // 1) Avis de contravention : points retirés seulement quand l'amende est réglée (payée ou prélevée), y compris
        //    après une désignation de conducteur. Rien si l'avis est annulé, ni jamais pour un véhicule non immatriculé
        //    au flash (avis « à identifier »), même si la police identifie ensuite le conducteur.
        //    permitSeen = avis définitivement traités (les anciens, déjà retirés au flash, y sont : jamais deux fois).
        if (tick % 40 == 0) {
            ListTag fines = FinesBridge.list(s, null);
            boolean first = !d.eco.contains("permitSeen");
            Set<Long> done = new HashSet<>();
            for (long v : d.eco.getLongArray("permitSeen")) done.add(v);
            boolean changed = false;
            for (Tag t0 : fines) {
                CompoundTag f = (CompoundTag) t0;
                long id = f.getLong("id");
                if (done.contains(id)) continue;
                String status = f.getString("status");
                boolean paid = status.equals("PAYEE") || status.equals("PRELEVEE");
                boolean unregistered = f.getString("plate").isEmpty(); // non immatriculé au flash : jamais de point
                if (!first && !unregistered && !paid && !status.equals("ANNULEE")) continue; // en attente de paiement
                done.add(id);
                changed = true;
                if (first || unregistered || !paid || !f.hasUUID("driverId")) continue;
                int excess = f.getInt("speed") - f.getInt("limit");
                if (excess <= 0) continue;
                removePoints(s, f.getUUID("driverId"), pointsFor(excess), "excès de vitesse de " + excess + " km/h (" + f.getString("plate") + ")");
            }
            if (changed || first) {
                d.eco.putLongArray("permitSeen", done.stream().mapToLong(Long::longValue).toArray());
                d.setDirty();
            }
        }
        // 2) Conducteurs sans permis : on les fait descendre
        for (ServerLevel level : s.getAllLevels()) {
            for (UUID driver : FinesBridge.drivers(level)) {
                if (valid(s, driver)) continue;
                ServerPlayer p = s.getPlayerList().getPlayer(driver);
                if (p == null || p.isCreative()) continue;
                p.stopRiding();
                p.displayClientMessage(Component.literal("Tu n'as pas de permis de conduire valide (demande-le sur ants.gouv.fr)")
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }

    @SuppressWarnings("unused")
    private static void unused(List<?> l) {
        MinePhone.LOGGER.debug("");
    }
}
