package com.cinematv.client;

import com.minephone.client.web.WebBrowser;
import com.cinematv.block.ClubDeviceBlockEntity;

import java.util.Locale;

/**
 * Boucle (loop) d'une platine de la table DJ, jouée dans le navigateur du DJ (dont le son est diffusé à tous).
 * Un minuteur de page (4 ms) ramène la lecture au point de départ dès que la fin de la boucle est atteinte,
 * en gardant le dépassement pour ne pas décaler le rythme.
 * Point de départ : posé par LOOP IN, sinon l'endroit où la boucle est activée (comme sur un vrai contrôleur).
 * Marche/arrêt et longueur viennent de la table (synchronisés par le serveur) et sont réappliqués toutes les 0,5 s.
 */
public final class DeckLoop {
    public static final int CMD_NONE = 0, CMD_IN = 1, CMD_RESTART = 2;

    private static final String JS = """
            (function(on,len,cmd){
              var w = window;
              var M = function(){ return [...document.querySelectorAll('video,audio')].find(function(x){return x.duration>0;})
                  || document.querySelector('video,audio'); };
              var L = w.__ctvLoop = w.__ctvLoop || {on:false, s:null, len:2, armed:false};
              if (!w.__ctvLoopT) w.__ctvLoopT = setInterval(function(){
                var L = w.__ctvLoop, m;
                if (!L.on || L.s == null || !(m = M())) return;
                var t = m.currentTime, e = L.s + L.len;
                if (t >= e - 0.004 && t < e + 1.5) m.currentTime = L.s + Math.max(0, t - e);
              }, 4);
              var m = M();
              if (cmd == 1 && m) { L.s = m.currentTime; L.armed = true; }
              if (on && !L.on && !L.armed && m) L.s = m.currentTime;
              if (cmd == 2 && m && L.s != null) m.currentTime = L.s;
              if (!on && L.on) L.armed = false;
              L.on = on; L.len = len;
            })(%s,%.5f,%d);
            """;

    public static void apply(WebBrowser browser, ClubDeviceBlockEntity b, int d) {
        apply(browser, b, d, CMD_NONE);
    }

    public static void apply(WebBrowser browser, ClubDeviceBlockEntity b, int d, int cmd) {
        if (browser == null) return;
        browser.executeJavaScript(String.format(Locale.ROOT, JS, b.deckLoop[d], b.loopSeconds(d), cmd), browser.getURL(), 0);
    }

    private DeckLoop() {}
}
