package com.minephone.client;

import com.minephone.network.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Côté client du « cast » : liste des écrans CinemaTV proches et envoi de la vidéo YouTube en cours. */
public final class Cast {
    private Cast() {}

    public static boolean open, loading;
    public static final List<CompoundTag> screens = new ArrayList<>();
    private static long pendingPos;
    private static String pendingUrl;
    /** Écran sur lequel on diffuse en ce moment (0 = aucun). */
    public static long castingTo;

    private static final Pattern ID = Pattern.compile("(?:[?&]v=|/shorts/|youtu[.]be/)([A-Za-z0-9_-]{6,})");

    /** Identifiant de la vidéo YouTube de cette page, ou null. */
    public static String videoId(String url) {
        if (url == null || !url.contains("youtu")) return null;
        Matcher m = ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    public static void ask() {
        open = true;
        loading = true;
        screens.clear();
        CompoundTag t = new CompoundTag();
        t.putString("a", "cast_list");
        Net.toServer(t);
    }

    public static void list(ListTag l) {
        screens.clear();
        for (int i = 0; i < l.size(); i++) screens.add(l.getCompound(i));
        screens.sort((a, b) -> Integer.compare(a.getInt("d"), b.getInt("d")));
        loading = false;
        if (auto != null) {
            var cb = auto;
            auto = null;
            open = false;
            cb.accept(screens.isEmpty() ? null : screens.get(0));
        }
    }

    private static java.util.function.Consumer<CompoundTag> auto;

    /** Pour Lumi : cherche les écrans proches et rappelle avec le plus proche (null = aucun). */
    public static void nearest(java.util.function.Consumer<CompoundTag> cb) {
        auto = cb;
        loading = true;
        screens.clear();
        CompoundTag t = new CompoundTag();
        t.putString("a", "cast_list");
        Net.toServer(t);
    }

    /** Le média du téléphone en cours (YouTube Music, YouTube…) : son navigateur, ou null. */
    public static com.minephone.client.web.Page playingBrowser() {
        for (var e : BackgroundMedia.all().values())
            if (e.browser != null && videoId(e.browser.getURL()) != null) return e.browser;
        // musique lancée par Lumi : elle joue depuis la page de recherche (pas d'identifiant dans l'adresse)
        for (var e : BackgroundMedia.all().values())
            if (e.browser != null && e.browser.getURL() != null && e.browser.getURL().contains("youtube.com")) return e.browser;
        return null;
    }

    /** Choix d'un écran : on demande d'abord à la page où en est la vidéo (réponse « MPCAST|secondes »). */
    public static void send(com.minephone.client.web.Page b, long pos) {
        String id = videoId(b.getURL());
        pendingPos = pos;
        pendingUrl = id == null ? null : "https://www.youtube.com/watch?v=" + id;
        pendingAsk = true;
        source = b;
        // le lecteur donne lui-même le morceau en cours (YouTube Music : la page reste sur la recherche)
        b.executeJavaScript("(function(){var v=document.querySelector('video');var t=v?Math.floor(v.currentTime||0):0;var id='';"
                + "try{var p=document.getElementById('movie_player');if(p&&p.getVideoData)id=p.getVideoData().video_id||'';}catch(e){}"
                + "if(v)v.pause();console.log('MPCAST|'+t+'|'+id);})();", b.getURL(), 0);
        open = false;
    }

    private static boolean pendingAsk;

    static void time(String msg) {
        if (!pendingAsk) return;
        pendingAsk = false;
        String[] parts = msg.split("[|]");
        String secs = parts[0];
        if (parts.length > 1 && parts[1].matches("[A-Za-z0-9_-]{6,}")) pendingUrl = "https://www.youtube.com/watch?v=" + parts[1];
        if (pendingUrl == null) {
            Lumi.say("Je ne trouve pas le morceau en cours.", null);
            return;
        }
        int s = 0;
        try {
            s = Integer.parseInt(secs.trim());
        } catch (Exception ignored) {}
        push(pendingPos, pendingUrl + (s > 2 ? "&t=" + s + "s" : ""));
        castingTo = pendingPos;
        castId = videoId(pendingUrl);
        pendingUrl = null;
    }

    public static void stop() {
        if (castingTo != 0) push(castingTo, "");
        castingTo = 0;
        source = null;
        castId = null;
        tvTitle = "";
        open = false;
    }

    private static void push(long pos, String url) {
        CompoundTag t = new CompoundTag();
        t.putString("a", "cast");
        t.putLong("pos", pos);
        t.putString("url", url);
        Net.toServer(t);
    }

    // ---------- Télécommande : le téléphone suit et pilote l'écran ----------

    /** Navigateur du téléphone d'où vient la diffusion, et vidéo envoyée. */
    private static com.minephone.client.web.Page source;
    private static String castId;
    public static double tvTime, tvDur;
    public static boolean tvPaused;
    public static String tvTitle = "";
    private static int tick;

    /** Entrée CinemaTV (navigateur + image) de l'écran diffusé : seul le diffuseur la fait tourner. */
    private static Object tvEntry() {
        if (castingTo == 0) return null;
        try {
            Class<?> bm = Class.forName("com.cinematv.client.BrowserManager");
            Object inst = bm.getMethod("get").invoke(null);
            return bm.getMethod("browser", net.minecraft.core.BlockPos.class, int.class).invoke(inst, net.minecraft.core.BlockPos.of(castingTo), 0);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object field(Object o, String f) {
        try {
            return o == null ? null : o.getClass().getField(f).get(o);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Navigateur de la télé CinemaTV (le sien, piloté par réflexion). */
    public static com.minephone.client.web.Page tvBrowser() {
        return (com.minephone.client.web.Page) field(tvEntry(), "browser"); // même mod : c'est un WebBrowser
    }

    /** Image de la télé (pour l'afficher en miniature sur le téléphone), avec sa résolution. */
    public static net.minecraft.resources.ResourceLocation tvTexture() {
        return (net.minecraft.resources.ResourceLocation) field(tvEntry(), "texture");
    }

    public static int[] tvRes() {
        Object e = tvEntry();
        Object w = field(e, "resW"), h = field(e, "resH");
        return w instanceof Integer a && h instanceof Integer b ? new int[]{a, b} : new int[]{16, 9};
    }

    private static final String MEDIA = "var v=document.querySelector('video[data-ctv-main]')||document.querySelector('video')||document.querySelector('audio');";

    public static void control(String js) {
        var b = tvBrowser();
        if (b != null) b.executeJavaScript("(function(){" + MEDIA + "if(!v)return;" + js + "})();", b.getURL(), 0);
        tick = 15; // état rafraîchi juste après
    }

    public static void togglePause() {
        tvPaused = !tvPaused;
        control("if(v.paused){var r=v.play();if(r&&r.catch)r.catch(function(){});}else v.pause();");
    }

    public static void seek(double d) {
        tvTime = Math.max(0, tvTime + d);
        control("v.currentTime=Math.max(0,v.currentTime+(" + d + "));");
    }

    public static void seekTo(double frac) {
        tvTime = frac * tvDur;
        control("if(v.duration)v.currentTime=v.duration*" + frac + ";");
    }

    static void state(String m) {
        String[] p = m.split("[|]", 4);
        if (p.length < 4) return;
        try {
            tvTime = Double.parseDouble(p[0]);
            tvDur = Double.parseDouble(p[1]);
        } catch (Exception ignored) {}
        tvPaused = p[2].equals("1");
        tvTitle = p[3].replaceFirst(" - YouTube( Music)?$", "").trim();
    }

    /** Chaque tick : état de la télé, et nouvelle vidéo choisie sur le téléphone → envoyée sur la télé. */
    public static void tick() {
        if (castingTo == 0 || ++tick < 20) return;
        tick = 0;
        var b = tvBrowser();
        if (b != null) b.executeJavaScript("(function(){" + MEDIA + "var t=document.title||'';try{var md=navigator.mediaSession&&navigator.mediaSession.metadata;if(md&&md.title)t=md.title+(md.artist?' · '+md.artist:'');}catch(e){}"
                + "console.log('MPTV|'+(v?v.currentTime:0)+'|'+(v&&isFinite(v.duration)?v.duration:0)+'|'+(v&&v.paused?1:0)+'|'+t.replace(/[|]/g,' '));})();", b.getURL(), 0);
        if (source != null && !pendingAsk) {
            String id = videoId(source.getURL());
            if (id != null && castId != null && !id.equals(castId)) {
                castId = id;
                send(source, castingTo); // vraie diffusion : une autre vidéo choisie sur le téléphone passe sur la télé
            }
        }
    }
}
