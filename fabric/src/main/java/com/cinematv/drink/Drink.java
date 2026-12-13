package com.cinematv.drink;

/** Boissons du bar : alcools et diluants. Une bouteille sert {@link #servings} doses. */
public enum Drink {
    VODKA("vodka", "Vodka", 0xE8F2FF, true, 12, 40, 4),
    WHISKY("whisky", "Whisky", 0xB8651B, true, 12, 40, 4),
    RHUM("rhum", "Rhum", 0x8A4A1C, true, 12, 40, 4),
    PASTIS("pastis", "Pastis", 0xE6D35A, true, 12, 45, 4),
    BIERE("biere", "Bière", 0xE0A526, true, 4, 5, 25),
    CHAMPAGNE("champagne", "Champagne", 0xF3E3A0, true, 6, 12, 12),
    JUS_ORANGE("jus_orange", "Jus d'orange", 0xFF9A1F, false, 6, 0, 10),
    JUS_POMME("jus_pomme", "Jus de pomme", 0xE8C45A, false, 6, 0, 10),
    COLA("cola", "Cola", 0x3B1E10, false, 6, 0, 10),
    SODA_ORANGE("soda_orange", "Soda à l'orange", 0xFF7A00, false, 6, 0, 10),
    LIMONADE("limonade", "Limonade", 0xF4F1C8, false, 6, 0, 10),
    GRENADINE("grenadine", "Sirop de grenadine", 0xC8102E, false, 12, 0, 10);

    public final String id, name;
    public final int color, servings;
    public final boolean alcohol;
    /** Degré d'alcool (% vol.) et volume d'une dose (cl). */
    public final int degree, doseCl;

    Drink(String id, String name, int color, boolean alcohol, int servings, int degree, int doseCl) {
        this.degree = degree;
        this.doseCl = doseCl;
        this.id = id;
        this.name = name;
        this.color = color;
        this.alcohol = alcohol;
        this.servings = servings;
    }

    /** Alcool pur d'une dose, en « unités » (1 unité = 4 cl à 40°, soit 16 ml d'alcool). */
    public float units() {
        // Bière : une bouteille entière ≈ 0,8 unité → il en faut 2 ou 3 pour sentir l'effet.
        if (this == BIERE) return 0.2f;
        return doseCl * degree / 10f / 16f;
    }

    public static Drink byId(String id) {
        for (Drink d : values()) if (d.id.equals(id)) return d;
        return null;
    }
}
