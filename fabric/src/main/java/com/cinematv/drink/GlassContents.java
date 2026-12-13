package com.cinematv.drink;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** Contenu d'un verre : jusqu'à {@link #MAX} doses, chacune d'une boisson. */
public final class GlassContents {
    public static final int MAX = 4;
    public final List<Drink> doses = new ArrayList<>();

    public boolean empty() {
        return doses.isEmpty();
    }

    public boolean full() {
        return doses.size() >= MAX;
    }

    public int alcohol() {
        return (int) doses.stream().filter(d -> d.alcohol).count();
    }

    /** Couleur mélangée (0xRRGGBB). */
    public int color() {
        if (doses.isEmpty()) return 0xFFFFFF;
        int r = 0, g = 0, b = 0;
        for (Drink d : doses) {
            r += d.color >> 16 & 0xFF;
            g += d.color >> 8 & 0xFF;
            b += d.color & 0xFF;
        }
        int n = doses.size();
        return (r / n) << 16 | (g / n) << 8 | (b / n);
    }

    /** Nom du mélange : « Vodka + Cola ». */
    public String label() {
        List<String> names = new ArrayList<>();
        for (Drink d : doses) if (!names.contains(d.name)) names.add(d.name);
        return String.join(" + ", names);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (Drink d : doses) l.add(StringTag.valueOf(d.id));
        t.put("d", l);
        return t;
    }

    public static GlassContents load(CompoundTag t) {
        GlassContents c = new GlassContents();
        if (t == null) return c;
        for (Tag x : t.getList("d", Tag.TAG_STRING)) {
            Drink d = Drink.byId(x.getAsString());
            if (d != null && c.doses.size() < MAX) c.doses.add(d);
        }
        return c;
    }
}
