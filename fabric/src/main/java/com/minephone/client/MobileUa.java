package com.minephone.client;

/** Envoie un vrai user-agent Android (YouTube y sert des vidéos lisibles, pas le HLS d'iOS) : les sites servent leur version mobile. */
public final class MobileUa {
    public static final String UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    private MobileUa() {}

    public static void mark(com.minephone.client.web.WebBrowser b) {
        if (b != null) b.setUserAgent(UA);
    }
}
