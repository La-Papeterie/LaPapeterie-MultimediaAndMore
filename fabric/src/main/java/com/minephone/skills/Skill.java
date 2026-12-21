package com.minephone.skills;

/** Compétences du joueur : niveau 0 à 100, gagné en pratiquant. */
public enum Skill {
    FORCE("Force", 0xFFE05A47, "Miner, sac de frappe, banc, tractions et haltères."),
    ENDURANCE("Endurance", 0xFF43B581, "Courir (sprint) et s'entraîner sur le tapis de course."),
    INTELLIGENCE("Intelligence", 0xFF4F8EF7, "Lire des livres de savoir, en bibliothèque ou au pupitre."),
    SOCIABILITE("Sociabilité", 0xFFF0A63A, "Discuter dans le chat avec des joueurs proches de toi."),
    AGILITE("Agilité", 0xFFB06AE8, "Sauter, nager et faire des tractions.");

    public final String label, how;
    public final int color;

    Skill(String label, int color, String how) {
        this.label = label;
        this.color = color;
        this.how = how;
    }

    public String key() {
        return name().toLowerCase();
    }

    public static final int MAX = 100;

    /** Niveau pour un total d'XP (xp = 50 × niveau²). */
    public static int level(double xp) {
        return Math.min(MAX, (int) Math.floor(Math.sqrt(Math.max(0, xp) / 50)));
    }

    public static double xpFor(int level) {
        return 50.0 * level * level;
    }

    /** Avancement 0..1 vers le niveau suivant. */
    public static float progress(double xp) {
        int l = level(xp);
        if (l >= MAX) return 1;
        return (float) ((xp - xpFor(l)) / (xpFor(l + 1) - xpFor(l)));
    }
}
