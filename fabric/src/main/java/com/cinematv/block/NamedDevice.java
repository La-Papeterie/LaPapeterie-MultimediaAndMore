package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/** Appareil renommable depuis l'ordinateur de gestion (nom vide = nom du bloc). */
public interface NamedDevice {
    int MAX_NAME = 32;

    String getDeviceName();

    void setDeviceName(String name);

    static String clean(String name) {
        if (name == null) return "";
        name = name.strip().replaceAll("[\\p{Cntrl}]", "");
        return name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name;
    }

    /** Nom personnalisé, ou nom du bloc s'il n'en a pas. */
    static String displayName(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof NamedDevice n && !n.getDeviceName().isEmpty()) return n.getDeviceName();
        return level.getBlockState(pos).getBlock().getName().getString();
    }
}
