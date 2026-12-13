package com.cinematv.client;

/**
 * Adresses spéciales du mod : "media:&lt;id&gt;" désigne un fichier importé sur le serveur (musique, vidéo, image).
 * Chez le joueur qui le lit, le fichier est récupéré puis ouvert depuis son cache local.
 */
public final class MediaUrls {
    public static String resolve(String url) {
        if (url != null && url.startsWith("tvos:")) return TvOs.pageUrl(url.substring(5));
        if (url != null && url.startsWith("media:")) return MediaCache.get().localUrl(url.substring(6));
        return url;
    }

    private MediaUrls() {}
}
