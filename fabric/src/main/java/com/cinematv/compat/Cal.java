package com.cinematv.compat;

import java.lang.reflect.Method;

/**
 * Date et heure du monde : calendrier de MinePhone (s'il est installé), sinon « Jour N ».
 * Les heures suivent le cycle du jeu (0 tick = 6 h).
 */
public final class Cal {
    private static Method ofTime;
    private static boolean tried;

    private Cal() {}

    /** « Lundi 3 Mars 2026 » (ou « Jour 12 »). */
    public static String date(long dayTime) {
        if (!tried) {
            tried = true;
            try {
                ofTime = Class.forName("com.minephone.WorldCalendar").getMethod("ofTime", long.class);
            } catch (Exception ignored) {
            }
        }
        if (ofTime != null) {
            try {
                Object d = ofTime.invoke(null, dayTime);
                return (String) d.getClass().getMethod("full").invoke(d);
            } catch (Exception ignored) {
            }
        }
        return "Jour " + (Math.floorDiv(dayTime, 24000) + 1);
    }

    public static String time(long dayTime) {
        long t = Math.floorMod(dayTime + 6000, 24000);
        return String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000);
    }

    public static String full(long dayTime) {
        return date(dayTime) + " à " + time(dayTime);
    }

    /** Durée en jours de jeu, lisible. */
    public static String span(int days) {
        if (days % 30 == 0 && days >= 30) return days / 30 == 1 ? "1 mois" : days / 30 + " mois";
        if (days % 7 == 0) return days / 7 == 1 ? "1 semaine" : days / 7 + " semaines";
        return days == 1 ? "1 jour" : days + " jours";
    }
}
