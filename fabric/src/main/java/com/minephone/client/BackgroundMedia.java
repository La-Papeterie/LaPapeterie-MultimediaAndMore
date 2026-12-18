package com.minephone.client;

import com.minephone.client.web.WebBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Navigateurs qui continuent de tourner quand on quitte l'appli ou qu'on range le téléphone
 * (YouTube Music) : la musique ne se coupe pas. Fermés à la déconnexion ou avec ✕.
 */
public final class BackgroundMedia {
    public static final class Entry {
        public final WebBrowser browser;
        public final ResourceLocation tex;
        public int resW, resH;
        public final String app;
        public boolean paused;
        /** Morceau en cours (lu dans la page) : titre, artiste. */
        public String title = "", artist = "";

        Entry(WebBrowser browser, ResourceLocation tex, int resW, int resH, String app) {
            this.browser = browser;
            this.tex = tex;
            this.resW = resW;
            this.resH = resH;
            this.app = app;
        }
    }

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();

    private BackgroundMedia() {}

    public static Entry get(String key) {
        return ENTRIES.get(key);
    }

    public static void put(String key, WebBrowser b, ResourceLocation tex, int w, int h, String app) {
        if (com.cinematv.ClientConfig.ECONOMY.get()) for (String k : new java.util.ArrayList<>(ENTRIES.keySet())) if (!k.equals(key)) stop(k);
        ENTRIES.put(key, new Entry(b, tex, w, h, app));
    }

    public static boolean playing() {
        return !ENTRIES.isEmpty();
    }

    public static Map<String, Entry> all() {
        return ENTRIES;
    }

    /** Lecture / pause de la vidéo ou musique de la page. */
    public static void togglePause(String key) {
        Entry e = ENTRIES.get(key);
        if (e == null) return;
        e.paused = !e.paused;
        e.browser.executeJavaScript("(function(){var m=document.querySelectorAll('video,audio');"
                + "for(var i=0;i<m.length;i++){" + (e.paused ? "m[i].pause();" : "m[i].play();") + "}})();", "", 0);
    }

    /** Applique le volume « Médias » du téléphone à toutes les vidéos/musiques d'une page. */
    public static void applyVolume(WebBrowser b) {
        if (b == null) return;
        float v = ClientPhone.mediaGain() * ClientBt.hostFactor() * (Lumi.ducking() ? 0.2f : 1f);
        b.executeJavaScript(volumeJs(v), "", 0);
    }

    /**
     * Volume imposé par la page elle-même : chaque lecteur qui démarre, change de piste ou remonte son volume
     * (nouveau morceau, publicité, rechargement) est ramené tout de suite au volume du téléphone.
     */
    public static String volumeJs(float v) {
        return "(function(){window.__mpVol=" + v + ";"
                + "if(!window.__mpHook){window.__mpHook=1;"
                + "var f=function(e){var t=e.target;if(t&&(t.tagName==='VIDEO'||t.tagName==='AUDIO')&&Math.abs(t.volume-window.__mpVol)>0.005)t.volume=window.__mpVol;};"
                + "['play','playing','loadstart','loadeddata','canplay','volumechange','durationchange'].forEach(function(n){document.addEventListener(n,f,true);});"
                + "var p=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){try{this.volume=window.__mpVol;}catch(x){}return p.apply(this,arguments);};}"
                + "var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){m[i].volume=window.__mpVol;}})();";
    }

    public static void applyVolumeAll() {
        for (Entry e : ENTRIES.values()) applyVolume(e.browser);
        com.minephone.client.gui.apps.BrowserApp.applyVolumeCurrent();
    }

    public static void next(String key) {
        click(key, ".next-button", "^(titre |morceau |chanson )?(suivant|next)( song| track)?$", false);
    }

    public static void prev(String key) {
        click(key, ".previous-button", "^(titre |morceau |chanson )?(pr[eé]c[eé]dent|previous)( song| track)?$", true);
    }

    /** Clique le bouton du lecteur (classe YouTube Music, sinon libellé exact) ; « précédent » revient au début si le morceau a commencé. */
    private static void click(String key, String css, String re, boolean back) {
        Entry e = ENTRIES.get(key);
        if (e == null) return;
        e.browser.executeJavaScript("(function(){var v=document.querySelector('video');"
                + (back ? "if(v&&v.currentTime>4){v.currentTime=0;return;}" : "")
                + "var b=document.querySelector('ytmusic-player-bar " + css + "')||document.querySelector('" + css + "');"
                + "if(!b){var r=/" + re + "/i;var l=document.querySelectorAll('button,tp-yt-paper-icon-button,yt-icon-button,[role=button]');"
                + "for(var i=0;i<l.length;i++){var t=(l[i].getAttribute('aria-label')||l[i].getAttribute('title')||'').trim();if(r.test(t)){b=l[i];break;}}}"
                + "if(b){var i2=b.querySelector('button');(i2||b).click();}})();", "", 0);
    }

    /** Demande à chaque page le morceau en cours (réponse « MPNOW|clé|titre|artiste|lecture » dans la console). */
    public static void pollNow() {
        for (var en : ENTRIES.entrySet())
            en.getValue().browser.executeJavaScript("(function(){try{var m=navigator.mediaSession&&navigator.mediaSession.metadata;"
                    + "var v=document.querySelector('video,audio');var c=function(s){return (s||'').replace(/[|]/g,' ');};"
                    + "console.log('MPNOW|" + en.getKey() + "|'+c(m&&m.title)+'|'+c(m&&m.artist)+'|'+(v&&!v.paused?1:0));}catch(e){}})();", "", 0);
    }

    public static void now(String msg) {
        String[] p = msg.split("[|]", -1);
        if (p.length < 5) return;
        Entry e = ENTRIES.get(p[1]);
        if (e == null) return;
        e.title = p[2].trim();
        e.artist = p[3].trim();
        e.paused = !p[4].equals("1");
        if (!e.paused) Lumi.Music.started();
    }

    public static void stop(String key) {
        Entry e = ENTRIES.remove(key);
        if (e == null) return;
        e.browser.close();
        Minecraft.getInstance().getTextureManager().release(e.tex);
    }

    public static void stopAll() {
        for (String k : ENTRIES.keySet().toArray(new String[0])) stop(k);
    }
}
