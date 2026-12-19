package com.minephone.client;

import com.minephone.client.web.Web;
import com.minephone.client.web.WebBrowser;
import com.minephone.network.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/**
 * Bluetooth du téléphone : recherche des enceintes à 50 blocs, connexion, et diffusion de la musique du téléphone.
 * Chaque joueur proche d'une enceinte qui diffuse rejoue la même page dans un navigateur caché, synchronisé,
 * avec un volume qui baisse avec la distance.
 */
public final class ClientBt {
    /** Distance maximale d'écoute d'une enceinte. */
    public static final double HEAR = 40;

    public static final List<CompoundTag> FOUND = new ArrayList<>();
    public static boolean scanning;
    private static long scanAt;
    /** Enceinte connectée (x, y, z) ou null. */
    public static int[] connected;
    /** Appareil externe connecté (autoradio d'un véhicule...) : son id, sa portée et son volume. "" pour une enceinte. */
    public static String connectedId = "";
    private static double connectedHear = HEAR;
    private static float connectedGain = 1f;

    private static final class Listener {
        WebBrowser browser;
        String url = "";
        double pos;
        boolean paused;
        long at;
        int x, y, z;
        double hear = HEAR;
        float gain = 1f;
        /** Volume du téléphone du propriétaire (-1 : inconnu, on prend le nôtre). */
        float vol = -1f;
    }

    private static final Map<String, Listener> LISTEN = new HashMap<>();
    private static boolean hooked;
    private static String lastUrl = "";
    private static boolean lastPaused = true;
    private static float lastVol = -1f;
    private static long lastSent;
    private static int ticks;

    /** Connecté à ses propres AirPods (objet dans l'inventaire) : son privé, plus de haut-parleur. */
    public static boolean airpods;
    private static long speakerTry;

    private ClientBt() {}

    /** Le joueur porte des AirPods : slot Trinkets « écouteur » si Trinkets est là, sinon dans l'inventaire. */
    /** AirPods dans l'emplacement « écouteurs » (Trinkets, synchronisé pour tous les joueurs) ; false sans Trinkets. */
    static boolean trinketAirPods(net.minecraft.world.entity.LivingEntity p) {
        try {
            Class<?> api = Class.forName("dev.emi.trinkets.api.TrinketsApi");
            var comp = (java.util.Optional<?>) api.getMethod("getTrinketComponent", net.minecraft.world.entity.LivingEntity.class).invoke(null, p);
            return comp.isPresent() && (boolean) comp.get().getClass().getMethod("isEquipped", net.minecraft.world.item.Item.class)
                    .invoke(comp.get(), com.minephone.MinePhone.AIRPODS.get());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    public static boolean hasAirPods() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        try {
            Class<?> api = Class.forName("dev.emi.trinkets.api.TrinketsApi");
            var comp = (java.util.Optional<?>) api.getMethod("getTrinketComponent", net.minecraft.world.entity.LivingEntity.class).invoke(null, p);
            if (comp.isEmpty()) return false;
            return (boolean) comp.get().getClass().getMethod("isEquipped", net.minecraft.world.item.Item.class)
                    .invoke(comp.get(), com.minephone.MinePhone.AIRPODS.get());
        } catch (ClassNotFoundException e) {
            // Pas de Trinkets (Forge) : il suffit de les avoir sur soi.
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
        for (var st : p.getInventory().items) if (st.is(com.minephone.MinePhone.AIRPODS.get())) return true;
        for (var st : p.getInventory().offhand) if (st.is(com.minephone.MinePhone.AIRPODS.get())) return true;
        for (var st : p.getInventory().armor) if (st.is(com.minephone.MinePhone.AIRPODS.get())) return true;
        return false;
    }

    /** Le téléphone joue sur son propre haut-parleur (pas une vraie enceinte). */
    public static boolean onPhoneSpeaker() {
        return connected != null && connectedId.startsWith("phone:");
    }

    private static Boolean sentSpeaker;

    /** Envoie au serveur l'état du haut-parleur d'appel s'il a changé. */
    private static void callSpeaker() {
        boolean on = ClientPhone.callState.equals("active") && VoiceClient.speaker && !airpods;
        if (sentSpeaker != null && sentSpeaker == on) return;
        sentSpeaker = on;
        CompoundTag t = ClientPhone.action("call_speaker");
        t.putBoolean("on", on);
        Net.toServer(t);
    }

    /** Haut-parleur d'appel activé / coupé. */
    public static void speakerChanged() {
        callSpeaker();
    }

    private static String key(CompoundTag t) {
        // Appareil externe : il bouge, la clé ne dépend donc pas de sa position.
        if (t.contains("id")) return t.getString("dim") + "|id|" + t.getString("id");
        return t.getString("dim") + "|" + t.getInt("x") + "|" + t.getInt("y") + "|" + t.getInt("z");
    }

    // ------------------------------------------------------------ actions

    public static void scan() {
        FOUND.clear();
        scanning = true;
        scanAt = System.currentTimeMillis();
        Net.toServer(ClientPhone.action("bt_scan"));
    }

    public static void connect(CompoundTag sp) {
        if (sp.getString("id").equals("airpods")) {
            airpods = true;
            if (connected != null) disconnect();
            ClientPhone.notify("settings", "Bluetooth", "AirPods connectés : son privé");
            callSpeaker();
            BackgroundMedia.applyVolumeAll();
            return;
        }
        airpods = false;
        CompoundTag t = ClientPhone.action("bt_connect");
        t.putInt("x", sp.getInt("x"));
        t.putInt("y", sp.getInt("y"));
        t.putInt("z", sp.getInt("z"));
        if (sp.contains("id")) t.putString("id", sp.getString("id"));
        Net.toServer(t);
    }

    private static double hearOf(CompoundTag t) {
        return t.contains("hear") ? t.getDouble("hear") : HEAR;
    }

    private static float gainOf(CompoundTag t) {
        return t.contains("gain") ? t.getFloat("gain") : 1f;
    }

    public static void disconnect() {
        if (airpods) {
            airpods = false;
            ClientPhone.notify("settings", "Bluetooth", "AirPods déconnectés : le téléphone joue sur son haut-parleur");
            callSpeaker();
            if (connected == null) return;
        }
        Net.toServer(ClientPhone.action("bt_disconnect"));
    }

    public static boolean isConnected(CompoundTag sp) {
        if (sp.getString("id").equals("airpods")) return airpods;
        if (sp.contains("id")) return connected != null && connectedId.equals(sp.getString("id"));
        return connected != null && connectedId.isEmpty() && connected[0] == sp.getInt("x") && connected[1] == sp.getInt("y") && connected[2] == sp.getInt("z");
    }

    /** Facteur de volume de la musique du propriétaire (il l'entend depuis l'enceinte). */
    public static float hostFactor() {
        if (connected == null || onPhoneSpeaker()) return 1f;
        var p = Minecraft.getInstance().player;
        if (p == null) return 1f;
        double d = Math.sqrt(p.distanceToSqr(connected[0] + 0.5, connected[1] + 0.5, connected[2] + 0.5));
        return (float) Math.max(0, 1 - d / connectedHear) * connectedGain;
    }

    // ------------------------------------------------------------ paquets

    public static void handle(String a, CompoundTag t) {
        switch (a) {
            case "bt_list" -> {
                FOUND.clear();
                for (Tag x : t.getList("l", Tag.TAG_COMPOUND)) FOUND.add((CompoundTag) x);
                FOUND.sort(Comparator.comparingInt(c -> c.getInt("d")));
                if (hasAirPods()) {
                    CompoundTag ap = new CompoundTag();
                    ap.putString("id", "airpods");
                    ap.putString("name", "Mes AirPods");
                    ap.putInt("d", 0);
                    FOUND.add(0, ap);
                }
                scanning = false;
            }
            case "bt_state" -> {
                boolean was = connected != null;
                connected = t.getBoolean("on") ? new int[]{t.getInt("x"), t.getInt("y"), t.getInt("z")} : null;
                connectedId = connected == null ? "" : t.getString("id");
                connectedHear = hearOf(t);
                connectedGain = gainOf(t);
                lastUrl = "";
                lastSent = 0;
                String name = t.contains("name") ? t.getString("name") : "l'enceinte";
                if (t.getString("id").startsWith("phone:")) {
                    BackgroundMedia.applyVolumeAll();
                    return; // haut-parleur du téléphone : pas de notification
                }
                if (connected != null) ClientPhone.notify("settings", "Bluetooth", "Connecté à " + name);
                else if (was) ClientPhone.notify("settings", "Bluetooth", "Appareil déconnecté");
                BackgroundMedia.applyVolumeAll();
            }
            case "bt_play" -> {
                var mc = Minecraft.getInstance();
                if (mc.player != null && t.getString("ownerId").equals(mc.player.getUUID().toString())) {
                    // Propriétaire d'un appareil qui bouge (véhicule) : on suit sa position, sa portée et son volume.
                    if (connected != null && t.contains("id") && connectedId.equals(t.getString("id"))) {
                        connected = new int[]{t.getInt("x"), t.getInt("y"), t.getInt("z")};
                        connectedHear = hearOf(t);
                        connectedGain = gainOf(t);
                    }
                    return;
                }
                String k = key(t);
                Listener l = LISTEN.computeIfAbsent(k, kk -> new Listener());
                l.x = t.getInt("x");
                l.y = t.getInt("y");
                l.z = t.getInt("z");
                l.hear = hearOf(t);
                l.gain = gainOf(t);
                l.vol = t.contains("vol") ? t.getFloat("vol") : -1f;
                l.pos = t.getDouble("pos");
                l.paused = t.getBoolean("paused");
                l.at = System.currentTimeMillis();
                String url = listenUrl(t.getString("url"));
                if (!url.equals(l.url)) {
                    l.url = url;
                    close(l);
                }
            }
            case "bt_stop" -> {
                Listener l = LISTEN.remove(key(t));
                if (l != null) close(l);
            }
            default -> {}
        }
    }

    /**
     * YouTube Music ne laisse jouer qu'un seul onglet à la fois par profil de navigateur : la page cachée de
     * l'enceinte et la musique du téléphone de l'auditeur se mettaient mutuellement en pause. L'auditeur rejoue
     * donc le même titre sur youtube.com (autre site, pas de conflit).
     */
    static String listenUrl(String url) {
        // Identifiant exact de la vidéo lue par le téléphone (lecteur YouTube / YouTube Music)
        if (url.startsWith("yt:")) return "https://www.youtube.com/watch?v=" + url.substring(3);
        if (!url.contains("music.youtube.com")) return url;
        var m = java.util.regex.Pattern.compile("[?&]v=([A-Za-z0-9_-]{6,})").matcher(url);
        return m.find() ? "https://www.youtube.com/watch?v=" + m.group(1) : url;
    }

    private static void close(Listener l) {
        if (l.browser != null) {
            try {
                l.browser.close();
            } catch (Throwable ignored) {}
            l.browser = null;
        }
    }

    public static void reset() {
        for (Listener l : LISTEN.values()) close(l);
        LISTEN.clear();
        connected = null;
        connectedId = "";
        airpods = false;
        FOUND.clear();
    }

    // ------------------------------------------------------------ boucle

    private static void hook() {
        if (hooked || !Web.isInitialized()) return;
        hooked = true;
        Web.onConsole(msg -> {
            {
                if (msg != null && msg.startsWith("MPNOW|")) {
                    String m = msg;
                    Minecraft.getInstance().execute(() -> BackgroundMedia.now(m));
                    return;
                }
                if (msg != null && msg.startsWith("MPTV|")) {
                    String m = msg.substring(5);
                    Minecraft.getInstance().execute(() -> Cast.state(m));
                    return;
                }
                if (msg != null && msg.startsWith("MPCAST|")) {
                    String m = msg.substring(7);
                    Minecraft.getInstance().execute(() -> Cast.time(m));
                    return;
                }
                if (msg != null && msg.startsWith("MPFOCUS|")) {
                    com.minephone.client.gui.apps.BrowserApp.webInput = msg.endsWith("1");
                    return;
                }
                if (msg != null && msg.startsWith("MPOWN|")) {
                    if (msg.equals("MPOWN|1")) ownAt = System.currentTimeMillis();
                    return;
                }
                if (msg != null && msg.startsWith("MPBT|")) {
                    String[] p = msg.split("\\|", 4);
                    if (p.length == 4) Minecraft.getInstance().execute(() -> report(p[3], Double.parseDouble(p[1]), p[2].equals("1")));
                    return;
                }
            }
        });
    }

    /** Ce que joue le téléphone du propriétaire : envoyé au serveur s'il y a du changement (ou toutes les 8 s). */
    private static long lastPlayingAt;

    private static void report(String url, double pos, boolean paused) {
        if (connected == null) return;
        long now = System.currentTimeMillis();
        // Plusieurs pages sondées : celle qui joue l'emporte sur une page en pause.
        if (paused && now - lastPlayingAt < 2500) return;
        if (!paused) lastPlayingAt = now;
        // Page sans lecteur identifiable (ex. accueil YouTube Music) : rien à diffuser plutôt qu'une autre musique.
        if (url.contains("music.youtube.com") && !url.contains("v=")) return;
        float vol = ClientPhone.mediaGain();
        if (url.equals(lastUrl) && paused == lastPaused && vol == lastVol && now - lastSent < 8000) return;
        lastUrl = url;
        lastVol = vol;
        lastPaused = paused;
        lastSent = now;
        CompoundTag t = ClientPhone.action("bt_media");
        t.putString("url", url);
        t.putDouble("pos", pos);
        t.putBoolean("paused", paused);
        t.putFloat("vol", vol);
        Net.toServer(t);
    }

    /** Dernière fois que la musique du téléphone du joueur jouait (sonde 1 fois par seconde). */
    private static volatile long ownAt;
    private static final String OWN_PROBE = "(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++)"
            + "{if(!m[i].paused&&!m[i].ended&&m[i].currentTime>0){console.log('MPOWN|1');return;}}})();";

    /**
     * Le joueur écoute sa propre musique : les enceintes des autres se taisent pour lui (pas de superposition),
     * et reprennent, synchronisées, dès qu'il la met en pause ou l'arrête.
     */
    public static boolean ownPlaying() {
        return System.currentTimeMillis() - ownAt < 3000;
    }

    private static final String PROBE = "(function(){var m=document.querySelector('video,audio');"
            + "if(!m)return;var id='';try{var mp=document.getElementById('movie_player');"
            + "if(mp&&mp.getVideoData){id=mp.getVideoData().video_id||'';}}catch(e){}"
            + "console.log('MPBT|'+m.currentTime+'|'+(m.paused?1:0)+'|'+(id?'yt:'+id:location.href));})();";

    /** Appelé à chaque tick client. */
    public static void tick() {
        // Volume du téléphone réimposé 4 fois par seconde (une page qui se recharge perd son réglage).
        if (++ticks % 5 == 0 && Minecraft.getInstance().player != null) BackgroundMedia.applyVolumeAll();
        if (ticks % 20 != 0) return;
        if (scanning && System.currentTimeMillis() - scanAt > 4000) scanning = false;
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        hook();
        // Musique du téléphone du joueur : joue-t-elle ?
        for (var e : BackgroundMedia.all().values()) e.browser.executeJavaScript(OWN_PROBE, "", 0);
        var cur = com.minephone.client.gui.apps.BrowserApp.currentBrowser();
        if (cur != null) cur.executeJavaScript(OWN_PROBE, "", 0);
        var pcb = com.minephone.client.pc.ChromeWin.currentBrowser();
        if (pcb != null) pcb.executeJavaScript(OWN_PROBE, "", 0);
        boolean own = ownPlaying();
        callSpeaker();
        // AirPods rangés : déconnectés. Sans AirPods ni enceinte, la musique sort du haut-parleur du téléphone.
        if (airpods && !hasAirPods()) disconnect();
        if (airpods && onPhoneSpeaker()) Net.toServer(ClientPhone.action("bt_disconnect"));
        if (!airpods && connected == null && own && System.currentTimeMillis() - speakerTry > 5000) {
            speakerTry = System.currentTimeMillis();
            CompoundTag t = ClientPhone.action("bt_connect");
            t.putString("id", "phone:" + mc.player.getUUID());
            Net.toServer(t);
        }
        // Propriétaire : on sonde le navigateur qui joue la musique.
        if (connected != null) {
            for (var e : BackgroundMedia.all().values()) e.browser.executeJavaScript(PROBE, "", 0);
            var open = com.minephone.client.gui.apps.BrowserApp.currentBrowser();
            if (open != null) open.executeJavaScript(PROBE, "", 0);
            var pc = com.minephone.client.pc.ChromeWin.currentBrowser();
            if (pc != null && Minecraft.getInstance().screen instanceof com.minephone.client.pc.ComputerScreen) pc.executeJavaScript(PROBE, "", 0);
        }
        // Auditeurs : un navigateur caché par enceinte proche.
        String dim = mc.level == null ? "" : mc.level.dimension().location().toString();
        float base = ClientPhone.mediaGain();
        for (var it = LISTEN.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Listener l = e.getValue();
            double d = Math.sqrt(mc.player.distanceToSqr(l.x + 0.5, l.y + 0.5, l.z + 0.5));
            boolean here = e.getKey().startsWith(dim + "|");
            if (!here || d > l.hear + 8 || l.url.isEmpty()) {
                close(l);
                if (!here) it.remove();
                continue;
            }
            if (l.browser == null) {
                if (!Web.isInitialized()) continue;
                try {
                    l.browser = Web.createBrowser(l.url, false, 64, 64);
                    l.browser.setDevice(com.minephone.client.web.WebBrowser.Device.PHONE);
                } catch (Throwable t) {
                    continue;
                }
            }
            double target = l.paused ? l.pos : l.pos + (System.currentTimeMillis() - l.at) / 1000.0;
            float vol = (float) ((l.vol >= 0 ? l.vol : base) * l.gain * Math.max(0, 1 - d / l.hear));
            l.browser.executeJavaScript(BackgroundMedia.volumeJs(vol), "", 0);
            l.browser.executeJavaScript("(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){var v=m[i];"
                    + "if(Math.abs(v.currentTime-" + target + ")>3)v.currentTime=" + target + ";"
                    + (l.paused || own ? "v.pause();" : "if(v.paused)v.play();") + "}})();", "", 0);
        }
    }
}
