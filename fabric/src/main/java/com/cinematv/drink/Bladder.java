package com.cinematv.drink;

import com.minephone.skills.ServerSkills;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Verres du bar et WC du décor, reliés à la vessie et à la soif du HUD (une seule jauge pour tout le mod). */
public final class Bladder {
    private Bladder() {}

    /** Boisson avalée : la vessie se remplit selon le volume ; sans alcool, elle désaltère aussi. */
    public static void drank(ServerPlayer p, GlassContents c) {
        float thirst = 0, bladder = 0;
        for (Drink d : c.doses) {
            bladder += Math.max(3, d.doseCl * 0.8f);
            if (!d.alcohol) thirst += d.doseCl;
        }
        ServerSkills.drink(p, thirst, bladder);
    }

    /** Toilettes ou urinoir : true si le joueur avait quelque chose à faire. */
    public static boolean relieve(ServerPlayer p) {
        if (!ServerSkills.relieve(p)) {
            p.displayClientMessage(Component.literal("§7Tu n'as pas envie"), true);
            return false;
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.6f, 1.4f);
        if (p.level() instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.FALLING_WATER, p.getX(), p.getY() + 0.6, p.getZ(), 12, 0.15, 0.1, 0.15, 0);
        p.displayClientMessage(Component.literal("§a🚻 Ouf, ça va mieux !"), true);
        return true;
    }
}
