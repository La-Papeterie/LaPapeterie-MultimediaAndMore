package com.cinematv;

import net.minecraft.nbt.CompoundTag;

/** Remplace getPersistentData() de Forge pour les joueurs. */
public interface PersistentData {
    CompoundTag cinematv_data();
}
