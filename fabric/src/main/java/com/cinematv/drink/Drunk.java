package com.cinematv.drink;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * Ivresse selon l'alcool réellement bu : chaque dose apporte des « unités » (degré × volume, voir
 * {@link Drink#units()}). Un verre de whisky pur (4 doses) compte 4 fois plus qu'une dose de whisky allongée au cola.
 * Le taux baisse d'une unité toutes les 2 minutes ; plus il est haut, plus l'effet est fort et long.
 */
public final class Drunk {
    private static final String KEY = "cinematv_bac", LAST = "cinematv_lastDrink";
    /** Ticks pour éliminer une unité. */
    public static final int DECAY = 20 * 120;

    private Drunk() {}

    public static class Effect extends net.minecraft.world.effect.MobEffect {
        public Effect() {
            super(MobEffectCategory.HARMFUL, 0xC77DFF);
        }
    }

    public static float units(GlassContents c) {
        float u = 0;
        for (Drink d : c.doses) u += d.units();
        return u;
    }

    /** Le joueur vient de boire (contenu déjà retiré). */
    public static void drank(ServerPlayer p, GlassContents c) {
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.8f, 1f);
        p.getFoodData().eat(1, 0.2f);
        Bladder.drank(p, c);
        float add = units(c);
        if (add <= 0) return;
        var data = ((com.cinematv.PersistentData) p).cinematv_data();
        var eff = com.cinematv.CinemaTV.DRUNK.get();
        long now = p.level().getGameTime();
        float before = Math.max(0, data.getFloat(KEY) - (now - data.getLong(LAST)) / (float) DECAY);
        float bac = before + add;
        data.putFloat(KEY, bac);
        data.putLong(LAST, now);
        if (bac < 1.2f) return; // un verre d'une seule dose (ou une petite bière) ne fait rien
        int amp = Math.min(4, (int) (bac / 2));
        p.addEffect(new MobEffectInstance(eff, (int) (bac * DECAY * com.cinematv.DrunkConfig.DURATION.get()), amp, false, false, true));
        int ampBefore = before < 1.2f ? -1 : Math.min(4, (int) (before / 2));
        if (amp != ampBefore) {
            String[] msg = {"§d🍸 Tu commences à être éméché…", "§d🍸 Tu es pompette !", "§d🍸 Tu es bien ivre !",
                    "§c🍸 Tu es complètement saoul…", "§c🍸 Tu devrais vraiment arrêter de boire…"};
            p.displayClientMessage(Component.literal(msg[amp]), true);
        }
    }
}
