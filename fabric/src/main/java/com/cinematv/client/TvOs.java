package com.cinematv.client;

import com.cinematv.CinemaTV;
import com.cinematv.block.ScreenBlockEntity;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * OS des vraies télés : une page HTML locale (assets/multimedia/tvos/index.html) affichée sur la télé
 * et pilotée par la télécommande. La page demande une action en changeant son ancre :
 * #play=&lt;fichier&gt; (Papeflix) ou #open=&lt;adresse&gt; (applis web).
 */
public final class TvOs {
    private static String lastVideos = "";

    /** Copie la page dans le cache et renvoie son adresse file:, avec l'appli à ouvrir en ancre. */
    public static String pageUrl(String app) {
        try (InputStream in = TvOs.class.getResourceAsStream("/assets/multimedia/tvos/index.html")) {
            Path f = MediaCache.cacheDir().resolve("tvos.html");
            Files.write(f, in.readAllBytes());
            lastVideos = "";
            return f.toUri() + "#" + (app.isEmpty() ? "boot" : app);
        } catch (Exception e) {
            CinemaTV.LOGGER.warn("OS télé : {}", e.toString());
            return "about:blank";
        }
    }

    /** Toutes les 0,5 s chez le joueur qui contrôle la télé : catalogue Papeflix et actions demandées par la page. */
    static void poll(BrowserManager.Entry e, ScreenBlockEntity s) {
        String videos = videosJson();
        if (!videos.equals(lastVideos)) {
            lastVideos = videos;
            if (MediaCache.get().list().isEmpty()) MediaCache.get().refresh();
        }
        e.browser.executeJavaScript("window.tvSetVideos && tvSetVideos(" + videos + ");", e.browser.getURL(), 0);
        String u = e.browser.getURL();
        if (u == null) return;
        int i = u.indexOf("#play=");
        int j = u.indexOf("#open=");
        if (i >= 0) {
            ClientHooks.send(s, "media:" + URLDecoder.decode(u.substring(i + 6), StandardCharsets.UTF_8), s.getWidth(), s.getHeight(), s.getVolume(), true);
        } else if (j >= 0) {
            String url = ScreenBlockEntity.sanitizeUrl(URLDecoder.decode(u.substring(j + 6), StandardCharsets.UTF_8));
            if (url.isEmpty()) return;
            ClientHooks.send(s, url, s.getWidth(), s.getHeight(), s.getVolume(), true);
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.screen instanceof com.cinematv.client.gui.RemoteScreen) // clavier + souris pour la page web
                mc.setScreen(new com.cinematv.client.gui.BrowserControlScreen(mc.screen, s, true));
        }
    }

    /** Vidéos de la médiathèque : [{n: fichier, t: titre, u: fichier en cache ou ""}]. */
    private static String videosJson() {
        StringBuilder b = new StringBuilder("[");
        for (MediaCache.Item it : MediaCache.get().list()) {
            String n = it.name();
            if (!n.toLowerCase(Locale.ROOT).matches(".*[.](webm|mp4|mkv|mov)$")) continue;
            String uri = MediaCache.get().cachedUri(n);
            if (b.length() > 1) b.append(',');
            b.append("{\"n\":").append(js(n)).append(",\"t\":").append(js(n.replaceAll("[.][^.]+$", "").replace('_', ' ')))
                    .append(",\"u\":").append(js(uri == null ? "" : uri)).append('}');
        }
        return b.append(']').toString();
    }

    private static String js(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32 || c > 126 || c == '<' || c == '>') b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    /** Touche de la télécommande envoyée à l'OS (up, down, left, right, ok, back). */
    public static void key(BrowserManager.Entry e, String k) {
        e.browser.executeJavaScript("window.tvKey && tvKey('" + k + "');", e.browser.getURL(), 0);
    }

    /** Bandeau de volume affiché sur n'importe quelle page, comme une vraie télé. */
    public static void volumeOverlay(BrowserManager.Entry e, int vol) {
        e.browser.executeJavaScript("""
                (function(v){var o=document.getElementById('__ctv_vol');
                if(!o){o=document.createElement('div');o.id='__ctv_vol';o.style.cssText='position:fixed;left:50%;bottom:8%;transform:translateX(-50%);'
                +'z-index:2147483647;background:rgba(10,12,18,.82);border-radius:40px;padding:22px 40px;display:flex;align-items:center;gap:26px;'
                +'font:600 34px Segoe UI,Arial,sans-serif;color:#fff;transition:opacity .4s;box-shadow:0 10px 40px rgba(0,0,0,.6)';
                o.innerHTML='<span id=__ctv_vi></span><div style="width:420px;height:12px;border-radius:6px;background:#333;overflow:hidden">'
                +'<div id=__ctv_vb style="height:100%;background:linear-gradient(90deg,#4fa3ff,#9b6bff);transition:width .2s"></div></div><span id=__ctv_vn></span>';
                (document.body||document.documentElement).appendChild(o);}
                document.getElementById('__ctv_vi').textContent=String.fromCodePoint(v==0?0x1F507:0x1F50A);document.getElementById('__ctv_vb').style.width=v+'%';
                document.getElementById('__ctv_vn').textContent=v;o.style.opacity=1;clearTimeout(window.__ctvT);
                window.__ctvT=setTimeout(function(){o.style.opacity=0},1800);})(__V__);
                """.replace("__V__", Integer.toString(vol)), e.browser.getURL(), 0);
    }

    private TvOs() {}
}
