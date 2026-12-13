package com.cinematv.compat;

import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Pont (par réflexion) vers « La Papeterie - Économie » : paiement en espèces ou par carte (avec code),
 * versement sur le compte du gérant, prélèvements d'abonnement. Montants en centimes.
 */
public final class Eco {
    private static Boolean present;
    private static Class<?> api;

    private Eco() {}

    public static boolean present() {
        if (present == null) {
            present = false;
            if (com.cinematv.Plat.loaded("lapapeterie_economie")) {
                try {
                    api = Class.forName("fr.lapapeterie.economie.bank.EconomyAPI");
                    present = true;
                } catch (ClassNotFoundException ignored) {
                }
            }
        }
        return present;
    }

    private static Object call(String name, Class<?>[] types, Object... args) {
        if (!present()) return null;
        try {
            Method m = api.getMethod(name, types);
            return m.invoke(null, args);
        } catch (Exception e) {
            com.cinematv.CinemaTV.LOGGER.warn("Appel Économie {} impossible : {}", name, e.toString());
            return null;
        }
    }

    public static String format(long cents) {
        Object r = call("format", new Class[]{long.class}, cents);
        return r != null ? r.toString() : String.format("%d,%02d €", cents / 100, Math.abs(cents % 100));
    }

    /**
     * Paiement : {@code card} = carte bancaire (avec {@code pin}), sinon espèces. Renvoie null si payé,
     * sinon le message d'erreur à afficher.
     */
    public static String pay(ServerPlayer p, long cents, boolean card, String pin, String label) {
        if (cents <= 0 || p.getAbilities().instabuild) return null;
        if (!present()) return "Le mod La Papeterie - Économie est absent";
        Object r = card ? call("payByCard", new Class[]{ServerPlayer.class, long.class, String.class, String.class}, p, cents, label, pin == null ? "" : pin)
                : call("payInCash", new Class[]{ServerPlayer.class, long.class}, p, cents);
        if (r == null) return "Paiement impossible";
        if (r.toString().equals("OK")) return null;
        Object msg = call("describe", new Class[]{r.getClass(), ServerPlayer.class}, r, p);
        return msg != null ? msg.toString() : r.toString();
    }

    /** Recette versée au gérant (le joueur qui a posé l'appareil). */
    public static void credit(UUID owner, String ownerName, long cents, String label) {
        if (owner == null || cents <= 0 || !present()) return;
        call("ensureAccount", new Class[]{UUID.class, String.class}, owner, ownerName == null ? "" : ownerName);
        call("deposit", new Class[]{UUID.class, long.class, String.class}, owner, cents, label);
    }

    /** Prélèvement automatique sur le compte (abonnements). */
    public static boolean debit(UUID player, long cents, String label) {
        if (cents <= 0) return true;
        Object r = call("withdraw", new Class[]{UUID.class, long.class, String.class}, player, cents, label);
        return r instanceof Boolean b && b;
    }

    /** Montant saisi (« 12 », « 12,50 », « 12.5 ») en centimes, ou -1. */
    public static long parse(String s) {
        try {
            s = s.trim().replace("€", "").replace(" ", "").replace(',', '.');
            if (s.isEmpty()) return -1;
            return Math.max(0, Math.round(Double.parseDouble(s) * 100));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Centimes vers texte modifiable (« 12,50 »). */
    public static String edit(long cents) {
        return cents % 100 == 0 ? Long.toString(cents / 100) : String.format("%d,%02d", cents / 100, cents % 100);
    }
}
