package com.cinematv.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Method;
import java.util.function.Function;

/**
 * Pont facultatif vers PersoManager (par réflexion) : les PNJ de la boîte reçoivent un visage généré,
 * des cheveux 3D, la poitrine et les vêtements Curios, comme les joueurs. Sans PersoManager, rien ne change.
 */
public final class Perso {
    private Perso() {}

    private static Boolean loaded;
    private static Method random, register, skin;

    public static boolean loaded() {
        if (loaded == null) {
            loaded = false;
            if (com.cinematv.Plat.loaded("persomanager")) {
                try {
                    Class<?> api = Class.forName("com.persomanager.api.PersoApi");
                    random = api.getMethod("randomLook", boolean.class, long.class);
                    register = api.getMethod("registerLookProvider", Function.class);
                    loaded = true;
                } catch (Throwable ignored) {
                }
            }
        }
        return loaded;
    }

    /** Apparence aléatoire au format PersoManager, ou un tag vide. */
    public static CompoundTag randomLook(boolean female, long seed) {
        if (!loaded()) return new CompoundTag();
        try {
            return (CompoundTag) random.invoke(null, female, seed);
        } catch (Throwable t) {
            return new CompoundTag();
        }
    }

    public static void registerProvider(Function<LivingEntity, CompoundTag> f) {
        if (!loaded()) return;
        try {
            register.invoke(null, f);
        } catch (Throwable ignored) {
        }
    }

    /** Côté client : ouvre l'éditeur PersoManager sur le PNJ ; {@code onSave} reçoit l'apparence. */
    public static void openEditor(LivingEntity e, java.util.function.Consumer<CompoundTag> onSave) {
        if (!loaded()) return;
        try {
            Class.forName("com.persomanager.client.PersoClientApi").getMethod("openEditor", LivingEntity.class, java.util.function.Consumer.class)
                    .invoke(null, e, onSave);
        } catch (Throwable ignored) {
        }
    }

    /** Côté client : texture générée du PNJ, ou null pour garder la texture d'origine. */
    public static ResourceLocation skin(LivingEntity e, boolean slim) {
        if (!loaded()) return null;
        try {
            if (skin == null) skin = Class.forName("com.persomanager.client.PersoClientApi").getMethod("skin", LivingEntity.class, boolean.class);
            return (ResourceLocation) skin.invoke(null, e, slim);
        } catch (Throwable t) {
            return null;
        }
    }
}
