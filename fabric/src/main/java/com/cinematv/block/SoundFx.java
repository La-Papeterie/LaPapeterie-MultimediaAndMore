package com.cinematv.block;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;

/**
 * Réglages d'effets sonores d'une source ou d'une enceinte (synchronisés pour tous les joueurs).
 * Appliqués par le mixeur audio du mod, côté client.
 */
public final class SoundFx {
    /** Égaliseur 5 bandes (dB, -24..+12) : 60 Hz, 250 Hz, 1 kHz, 4 kHz, 12 kHz. */
    public final int[] eq = new int[5];
    /** Filtre DJ : -100 (passe-bas fermé) .. 0 (neutre) .. +100 (passe-haut fermé). */
    public int filter;
    /** Écho : quantité 0..100 (retour) ; temps en ms. */
    public int echo, echoMs = 375;
    /** Réverbération 0..100. */
    public int reverb;
    /** "Étouffé" (son derrière un mur) 0..100. */
    public int muffle;
    /** Gain 0..200 %. */
    public int gain = 100;
    /** Autotune (0 = coupé .. 100 = correction instantanée). */
    public int autotune;
    /** Hauteur de la voix en demi-tons (-12..+12). */
    public int pitch;

    public boolean isNeutral() {
        for (int v : eq) if (v != 0) return false;
        return filter == 0 && echo == 0 && reverb == 0 && muffle == 0 && gain == 100 && autotune == 0 && pitch == 0;
    }

    public void copyFrom(SoundFx o) {
        System.arraycopy(o.eq, 0, eq, 0, eq.length);
        filter = o.filter;
        echo = o.echo;
        echoMs = o.echoMs;
        reverb = o.reverb;
        muffle = o.muffle;
        gain = o.gain;
        autotune = o.autotune;
        pitch = o.pitch;
    }

    public void clamp() {
        for (int i = 0; i < eq.length; i++) eq[i] = Mth.clamp(eq[i], -24, 12);
        filter = Mth.clamp(filter, -100, 100);
        echo = Mth.clamp(echo, 0, 100);
        echoMs = Mth.clamp(echoMs, 60, 1000);
        reverb = Mth.clamp(reverb, 0, 100);
        muffle = Mth.clamp(muffle, 0, 100);
        gain = Mth.clamp(gain, 0, 200);
        autotune = Mth.clamp(autotune, 0, 100);
        pitch = Mth.clamp(pitch, -12, 12);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putIntArray("Eq", eq);
        t.putInt("Flt", filter);
        t.putInt("Echo", echo);
        t.putInt("EchoMs", echoMs);
        t.putInt("Rev", reverb);
        t.putInt("Muf", muffle);
        t.putInt("Gain", gain);
        t.putInt("Tune", autotune);
        t.putInt("Pitch", pitch);
        return t;
    }

    public void load(CompoundTag t) {
        int[] e = t.getIntArray("Eq");
        for (int i = 0; i < eq.length; i++) eq[i] = i < e.length ? e[i] : 0;
        filter = t.getInt("Flt");
        echo = t.getInt("Echo");
        echoMs = t.contains("EchoMs") ? t.getInt("EchoMs") : 375;
        reverb = t.getInt("Rev");
        muffle = t.getInt("Muf");
        gain = t.contains("Gain") ? t.getInt("Gain") : 100;
        autotune = t.getInt("Tune");
        pitch = t.getInt("Pitch");
        clamp();
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarIntArray(eq);
        buf.writeVarInt(filter + 100);
        buf.writeVarInt(echo);
        buf.writeVarInt(echoMs);
        buf.writeVarInt(reverb);
        buf.writeVarInt(muffle);
        buf.writeVarInt(gain);
        buf.writeVarInt(autotune);
        buf.writeVarInt(pitch + 12);
    }

    public static SoundFx read(FriendlyByteBuf buf) {
        SoundFx f = new SoundFx();
        int[] e = buf.readVarIntArray(8);
        for (int i = 0; i < f.eq.length; i++) f.eq[i] = i < e.length ? e[i] : 0;
        f.filter = buf.readVarInt() - 100;
        f.echo = buf.readVarInt();
        f.echoMs = buf.readVarInt();
        f.reverb = buf.readVarInt();
        f.muffle = buf.readVarInt();
        f.gain = buf.readVarInt();
        f.autotune = buf.readVarInt();
        f.pitch = buf.readVarInt() - 12;
        f.clamp();
        return f;
    }
}
