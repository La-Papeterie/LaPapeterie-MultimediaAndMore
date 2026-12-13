package com.minephone.api;

import com.minephone.server.PhoneData;
import com.minephone.server.ServerBusiness;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * API publique MineBusiness (côté serveur) pour les autres mods : entreprises des joueurs et leur compte
 * bancaire. Montants en centimes. Seules les entreprises <b>acceptées</b> (par un admin ou la mairie)
 * sont renvoyées ou créditables.
 *
 * <h2>Créditer une entreprise (ex. station-service de LaPapeterie-Vehicules)</h2>
 * Le mieux est {@link #recordSale} : il crédite le compte de l'entreprise ET ajoute la ligne dans l'onglet
 * « Ventes » de l'appli MineBusiness. La source commence par un type connu de l'appli
 * ({@code "station"} pour une station-service), suivi si besoin d'un détail :
 * <pre>{@code
 * // Le joueur vient de payer 45,30 € de carburant à la station reliée à l'entreprise "12" :
 * BusinessApi.recordSale(server, "12", "station:Total Ouest", 4530, "Carburant · 30 L SP95");
 * }</pre>
 * Sans dépendance de compilation sur MinePhone (mod optionnel), par réflexion :
 * <pre>{@code
 * if (com.minephone.Plat.loaded("multimedia")) {
 *     Class<?> api = Class.forName("com.minephone.api.BusinessApi");
 *     api.getMethod("recordSale", MinecraftServer.class, String.class, String.class, long.class, String.class)
 *        .invoke(null, server, bizId, "station:" + stationName, cents, label);
 * }
 * }</pre>
 * La station doit mémoriser l'identifiant d'entreprise ({@link Business#id()}), choisi par son propriétaire
 * parmi {@link #businessesOf}. Si le mod « La Papeterie - Économie » est présent, le compte de l'entreprise
 * est un vrai compte de sa banque ({@link #accountId}) : on peut aussi le créditer directement avec
 * {@code EconomyAPI.deposit(accountId, cents, label)}, mais la vente n'apparaîtra alors pas dans « Ventes ».
 */
public final class BusinessApi {
    /** Une entreprise acceptée. {@code account} : UUID de son compte bancaire. */
    public record Business(String id, String name, String activity, UUID owner, List<UUID> members, UUID account) {}

    private BusinessApi() {}

    private static Business of(String id, CompoundTag b) {
        List<UUID> m = new ArrayList<>();
        for (var t : b.getList("members", net.minecraft.nbt.Tag.TAG_STRING)) m.add(UUID.fromString(t.getAsString()));
        return new Business(id, b.getString("name"), b.getString("act"), UUID.fromString(b.getString("owner")), List.copyOf(m),
                ServerBusiness.accountId(id));
    }

    /** Entreprises dont le joueur est patron ou membre. */
    public static List<Business> businessesOf(MinecraftServer s, UUID player) {
        PhoneData d = PhoneData.get(s);
        List<Business> out = new ArrayList<>();
        for (String id : ServerBusiness.of(d, player)) out.add(of(id, ServerBusiness.get(d, id)));
        return out;
    }

    /** Entreprises dont le joueur est le patron. */
    public static List<Business> ownedBy(MinecraftServer s, UUID player) {
        List<Business> out = new ArrayList<>();
        for (Business b : businessesOf(s, player)) if (b.owner().equals(player)) out.add(b);
        return out;
    }

    /** Toutes les entreprises acceptées. */
    public static List<Business> all(MinecraftServer s) {
        PhoneData d = PhoneData.get(s);
        CompoundTag l = ServerBusiness.list(d);
        List<Business> out = new ArrayList<>();
        for (String id : l.getAllKeys())
            if (l.getCompound(id).getString("status").equals(ServerBusiness.ACCEPTED)) out.add(of(id, l.getCompound(id)));
        return out;
    }

    /** L'entreprise, ou null si inconnue / pas (encore) acceptée. */
    public static Business get(MinecraftServer s, String id) {
        CompoundTag b = ServerBusiness.get(PhoneData.get(s), id);
        return b == null || !b.getString("status").equals(ServerBusiness.ACCEPTED) ? null : of(id, b);
    }

    /** Nom de l'entreprise, ou chaîne vide. */
    public static String name(MinecraftServer s, String id) {
        Business b = get(s, id);
        return b == null ? "" : b.name();
    }

    /** UUID du compte bancaire de l'entreprise (même si elle n'existe pas : dérivé de l'id). */
    public static UUID accountId(String id) {
        return ServerBusiness.accountId(id);
    }

    public static long balance(MinecraftServer s, String id) {
        return get(s, id) == null ? 0 : ServerBusiness.balance(s, id);
    }

    /** Crédite le compte (sans ligne « Ventes »). False si l'entreprise n'existe pas ou montant ≤ 0. */
    public static boolean deposit(MinecraftServer s, String id, long cents, String label) {
        return cents > 0 && ServerBusiness.credit(s, id, cents, label);
    }

    /** Débite si le solde suffit. */
    public static boolean withdraw(MinecraftServer s, String id, long cents, String label) {
        if (cents <= 0 || balance(s, id) < cents) return false;
        return ServerBusiness.credit(s, id, -cents, label);
    }

    /** Vente : crédite le compte et l'inscrit dans l'onglet « Ventes ». Source : "station[:détail]"… */
    public static boolean recordSale(MinecraftServer s, String id, String source, long cents, String label) {
        return ServerBusiness.sale(s, id, source, cents, label);
    }
}
