package com.cinematv.drink;

import com.cinematv.network.BladderPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.cinematv.forge.PacketDistributor;

/**
 * Vessie : chaque boisson la remplit selon son volume. Pleine, le joueur doit aller aux toilettes ou à l'urinoir,
 * sinon il prend de légers dégâts régulièrement. Il peut y aller avant. Après, la jauge se cache jusqu'au prochain verre.
 */
public final class Bladder {
    private static final String LEVEL = "cinematv_bladder", ACTIVE = "cinematv_bladderOn";
    public static final float FULL = 100;

    private Bladder() {}

    public static float level(ServerPlayer p) {
        return ((com.cinematv.PersistentData) p).cinematv_data().getFloat(LEVEL);
    }

    public static boolean active(ServerPlayer p) {
        return ((com.cinematv.PersistentData) p).cinematv_data().getBoolean(ACTIVE);
    }

    private static void sync(ServerPlayer p) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new BladderPacket(level(p), active(p)));
    }

    /** Boisson avalée. */
    public static void drank(ServerPlayer p, GlassContents c) {
        float add = 0;
        for (Drink d : c.doses) add += Math.max(3, d.doseCl * 0.8f);
        var t = ((com.cinematv.PersistentData) p).cinematv_data();
        float before = t.getFloat(LEVEL), now = Math.min(FULL, before + add);
        t.putFloat(LEVEL, now);
        t.putBoolean(ACTIVE, true);
        if (before < 70 && now >= 70) p.displayClientMessage(Component.literal("§e🚻 Tu commences à avoir envie de faire pipi…"), true);
        if (before < FULL && now >= FULL) p.displayClientMessage(Component.literal("§c🚻 Vessie pleine ! Trouve vite des toilettes."), true);
        sync(p);
    }

    /** Toilettes ou urinoir : true si le joueur avait quelque chose à faire. */
    public static boolean relieve(ServerPlayer p) {
        var t = ((com.cinematv.PersistentData) p).cinematv_data();
        if (!t.getBoolean(ACTIVE) || t.getFloat(LEVEL) <= 0) {
            p.displayClientMessage(Component.literal("§7Tu n'as pas envie"), true);
            return false;
        }
        t.putFloat(LEVEL, 0);
        t.putBoolean(ACTIVE, false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.6f, 1.4f);
        if (p.level() instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.FALLING_WATER, p.getX(), p.getY() + 0.6, p.getZ(), 12, 0.15, 0.1, 0.15, 0);
        p.displayClientMessage(Component.literal("§a🚻 Ouf, ça va mieux !"), true);
        sync(p);
        return true;
    }

    /** Chaque seconde : vessie pleine = petits dégâts toutes les 8 s. */
    public static void tick(ServerPlayer p) {
        if (p.tickCount % 20 != 0 || !active(p)) return;
        if (p.tickCount % 200 == 0) sync(p); // reconnexion, changement de dimension…
        if (level(p) >= FULL && p.tickCount % 160 == 0 && !p.getAbilities().invulnerable) {
            p.hurt(p.damageSources().generic(), 1f);
            p.displayClientMessage(Component.literal("§c🚻 Tu ne tiens plus… va aux toilettes !"), true);
        }
    }
}
