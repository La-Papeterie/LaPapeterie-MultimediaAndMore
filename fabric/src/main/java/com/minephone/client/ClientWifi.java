package com.minephone.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** Réponses Wi-Fi du serveur : réseaux à portée, PC du réseau, administration de la box, photos du PC. */
public final class ClientWifi {
    public static final List<CompoundTag> networks = new ArrayList<>(), pcs = new ArrayList<>();
    public static boolean scanned;
    public static CompoundTag box = new CompoundTag();
    public static long boxAt;
    public static long[] pcPhotos = new long[0];
    public static final List<CompoundTag> printers = new ArrayList<>();
    public static boolean printersScanned;

    /** Imprime sur la première imprimante du réseau : depuis un PC (pc != 0) ou depuis le téléphone. */
    public static void print(long pc, String kind, String title, String text, long pid) {
        CompoundTag t = new CompoundTag();
        t.putString("kind", kind);
        t.putString("title", title);
        t.putString("text", text);
        t.putLong("pid", pid);
        if (pc == 0 && !ClientPhone.wifiConnected()) {
            ClientPhone.notify("settings", "Impression", "Connecte-toi au Wi-Fi d'une box");
            return;
        }
        if (pc != 0) t.putLong("pc", pc);
        else t.putLong("box", ClientPhone.settings().getLong("wifiBox"));
        PrintDialog.open(t); // menu : imprimante, couleur ou N&B, exemplaires
    }

    /** Envoi réel, depuis le menu d'impression. */
    static void sendPrint(long pc, String kind, String title, String text, long pid, long printer, boolean bw, int copies) {
        CompoundTag t = new CompoundTag();
        t.putLong("printer", printer);
        t.putBoolean("bw", bw);
        t.putInt("copies", copies);
        if (pc != 0) t.putLong("pc", pc);
        else {
            if (!ClientPhone.wifiConnected()) {
                ClientPhone.notify("settings", "Impression", "Connecte-toi au Wi-Fi d'une box");
                return;
            }
            t.putLong("box", ClientPhone.settings().getLong("wifiBox"));
        }
        t.putString("kind", kind);
        t.putString("title", title);
        t.putString("text", text);
        t.putLong("pid", pid);
        send("print", t);
    }

    private ClientWifi() {}

    static void receive(String a, CompoundTag t) {
        switch (a) {
            case "wifi_printers" -> {
                printers.clear();
                for (Tag x : t.getList("list", Tag.TAG_COMPOUND)) printers.add((CompoundTag) x);
                printersScanned = true;
            }
            case "wifi_list" -> {
                networks.clear();
                for (Tag x : t.getList("list", Tag.TAG_COMPOUND)) networks.add((CompoundTag) x);
                scanned = true;
            }
            case "wifi_pcs" -> {
                pcs.clear();
                for (Tag x : t.getList("list", Tag.TAG_COMPOUND)) pcs.add((CompoundTag) x);
            }
            case "box_info" -> {
                box = t;
                boxAt = System.currentTimeMillis();
            }
            case "pc_photos" -> pcPhotos = t.getLongArray("photos");
            case "pc_wall_photo" -> com.minephone.client.pc.ImageImport.wallReceived(t.getLong("pid"));
            default -> {}
        }
    }

    public static void send(String a, CompoundTag t) {
        t.putString("a", a);
        com.minephone.network.Net.toServer(t);
    }
}
