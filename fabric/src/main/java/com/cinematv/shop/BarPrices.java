package com.cinematv.shop;

import com.cinematv.drink.Drink;
import net.minecraft.core.BlockPos;

import java.util.UUID;

/**
 * Carte du bar d'une caisse Économie en mode « boîte de nuit » : prix de chaque verre et de chaque bouteille
 * (centimes, 0 = pas à la carte), lus dans la caisse.
 */
public final class BarPrices {
    public static final Drink[] MENU = Drink.values();
    /** Diluants proposés pour allonger un alcool fort. */
    public static final Drink[] MIXERS = {Drink.COLA, Drink.JUS_ORANGE, Drink.JUS_POMME, Drink.SODA_ORANGE, Drink.LIMONADE, Drink.GRENADINE};

    public final BlockPos pos;
    public final long[] glass = new long[MENU.length], bottle = new long[MENU.length];
    public String company = "Bar";
    public UUID owner;
    public String ownerName = "";

    public BarPrices(BlockPos pos) {
        this.pos = pos;
    }

    /** Alcool fort qu'on peut servir pur ou allongé. */
    public static boolean mixable(Drink d) {
        return d.alcohol && d != Drink.BIERE && d != Drink.CHAMPAGNE;
    }

    /** Nombre de doses d'un verre servi au comptoir. */
    public static int doses(Drink d) {
        return d.alcohol ? 2 : 4;
    }

    public static long defGlass(Drink d) {
        return d == Drink.BIERE ? 400 : d == Drink.CHAMPAGNE ? 1200 : d.alcohol ? 800 : 300;
    }

    public static long defBottle(Drink d) {
        return d == Drink.BIERE ? 500 : d == Drink.CHAMPAGNE ? 8000 : d.alcohol ? 4000 : 400;
    }
}
