package com.cinematv.client;

import com.cinematv.block.NamedDevice;

import com.minephone.client.web.Web;
import com.minephone.client.web.WebBrowser;
import com.cinematv.CinemaTV;
import com.cinematv.ClientConfig;
import com.cinematv.block.BrowserHost;
import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.client.audio.Adpcm;
import com.cinematv.client.audio.AudioEngine;
import com.cinematv.network.BroadcastChunkPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Navigateurs Chromium du mod. Principe de la diffusion partagée : pour chaque source (SmartScreen,
 * platines A/B/C d'une table DJ), SEUL le joueur qui la contrôle fait tourner un navigateur. Son image
 * et son son sont capturés et envoyés aux autres joueurs, qui voient et entendent exactement la même chose
 * (même compte, mêmes vidéos, mêmes pubs) ; aucun identifiant ne quitte la machine du contrôleur.
 */
public final class BrowserManager {
    private static final BrowserManager INSTANCE = new BrowserManager();

    public static BrowserManager get() { return INSTANCE; }

    /** Navigateur ouvert (et, pour les lumières, analyse du son d'une source). */
    public static final class Entry {
        public final WebBrowser browser;
        public final ResourceLocation texture;
        public String loadedUrl;
        public int resW, resH;
        long lastUsed;

        /** Analyse du son (remplie par le mixeur) : basses, voix, temps. */
        public volatile float bass, voice;
        public volatile long lastBeatMs, lastAudioMs;
        public volatile int beats;
        public volatile float mixGain = 1f;
        /** Passage calme (basses et rythme à plat, ex. avant un drop) : les lumières musicales s'éteignent. */
        public volatile boolean calm;
        /** Intervalle moyen entre deux temps (ms), 0 = inconnu. */
        public volatile float beatIntervalMs;

        Entry(WebBrowser browser, ResourceLocation texture, String url, int w, int h) {
            this.browser = browser;
            this.texture = texture;
            this.loadedUrl = url;
            this.resW = w;
            this.resH = h;
        }
    }

    /** Clé d'une source : position + emplacement (0 SmartScreen ; 1, 2, 3 = platines A, B, C). */
    public record Key(BlockPos pos, int slot) {}

    public static final int SLOT_SCREEN = 0, SLOT_VIDEO = 3;

    private final Map<Key, Entry> entries = new ConcurrentHashMap<>();
    private final Map<WebBrowser, Key> byBrowser = java.util.Collections.synchronizedMap(new IdentityHashMap<>());
    private long tick;
    private int textureCounter;
    /** Pourquoi le dernier navigateur demandé n'a pas pu s'ouvrir (affiché à l'écran). */
    public String lastRefusal = "";

    private static final Entry STATIC_ENTRY = new Entry(null, null, "", 0, 0);

    public static Entry blankEntry() {
        return new Entry(null, null, "", 0, 0);
    }

    /** Mode "Fixe" : source virtuelle à niveau constant, un "temps" toutes les 2 s. */
    public static Entry staticEntry(long now) {
        Entry e = STATIC_ENTRY;
        e.bass = 0.85f;
        e.voice = 0.85f;
        e.beats = (int) (now / 2000);
        e.lastBeatMs = now - now % 2000;
        e.lastAudioMs = now;
        return e;
    }

    private BrowserManager() {}

    // ================================================================= capture du son


    /** Format du son de chaque navigateur, et morceaux en attente d'envoi. */
    private static final class AudioOut {
        int rate = 48000, channels = 2;
        final float[] pending = new float[960 * 2];
        int pendingFrames;
        int seq;
        double resamplePos;
        float lastL, lastR;
        /** Mesure de la cadence réelle (Chromium annonce parfois une fréquence fausse -> son trop aigu/grave). */
        long measureStart;
        long measuredFrames;
        boolean rateChecked, warm;
    }

    private static final int[] STD_RATES = {16000, 22050, 24000, 32000, 44100, 48000, 88200, 96000};

    /** Après ~3 s de son continu, corrige la fréquence d'entrée si elle ne correspond pas à la cadence observée. */
    private static void measureRate(AudioOut o, int frames) {
        if (o.rateChecked) return;
        long now = System.nanoTime();
        if (o.measureStart == 0) {
            o.measureStart = now;
            o.measuredFrames = 0;
            return;
        }
        o.measuredFrames += frames;
        double sec = (now - o.measureStart) / 1e9;
        if (!o.warm) { // la première seconde arrive souvent en rafale : on ne la compte pas
            if (sec >= 1) {
                o.warm = true;
                o.measureStart = now;
                o.measuredFrames = 0;
            }
            return;
        }
        if (sec > 1.5 && o.measuredFrames / sec < 4000) { // pause / coupure : on recommence la mesure
            o.measureStart = 0;
            o.warm = false;
            return;
        }
        if (sec < 3) return;
        double rate = o.measuredFrames / sec;
        int best = o.rate;
        double bestErr = Double.MAX_VALUE;
        for (int r : STD_RATES) {
            double err = Math.abs(rate - r) / r;
            if (err < bestErr) {
                bestErr = err;
                best = r;
            }
        }
        o.rateChecked = true;
        if (bestErr < 0.04 && best != o.rate) {
            CinemaTV.LOGGER.info("Son : fréquence annoncée {} Hz, mesurée {} Hz -> correction", o.rate, (int) rate);
            o.rate = best;
        }
    }

    private final Map<WebBrowser, AudioOut> audioOut = java.util.Collections.synchronizedMap(new IdentityHashMap<>());

    /**
     * Le son de Chromium est récupéré ici au lieu de sortir directement par les haut-parleurs : il passe par
     * le mixeur du mod (enceintes, zones, effets) et il est envoyé aux autres joueurs.
     */
    /** Son d'un écran : la page le renvoie (voir WebBrowser.captureAudio) au lieu de le jouer dans Edge. */
    private static final float CAPTURE_GAIN = 0.25f;

    private void captureAudio(WebBrowser browser) {
        browser.captureAudio((rate, data, frames) -> {
            Key key = byBrowser.get(browser);
            if (key == null || key.slot() == SLOT_VIDEO) return; // la platine vidéo est muette
            AudioOut o = audioOut.computeIfAbsent(browser, b -> {
                AudioOut n = new AudioOut();
                n.rate = rate;
                n.channels = 2;
                n.rateChecked = true; // fréquence donnée par la page : la mesurer à l'arrivée (paquets irréguliers) la faussait
                return n;
            });
            // shortcut: gain réglé à l'oreille (le son d'Edge sortait ~4x plus fort que celui de MCEF), à mesurer si besoin
            for (int i = 0; i < frames * 2; i++) data[i] *= CAPTURE_GAIN;
            handleAudio(key, o, data, frames);
        });
    }

    /** Convertit (planaire -> stéréo, rééchantillonnage 48 kHz), joue localement et envoie aux autres. */
    private void handleAudio(Key key, AudioOut o, float[] data, int frames) {
        measureRate(o, frames);
        int ch = o.channels;
        if (data.length < frames * ch) ch = Math.max(1, data.length / Math.max(1, frames));
        double step = o.rate / (double) AudioEngine.RATE;
        int outFrames = (int) ((frames - o.resamplePos) / step) + 1;
        float[] out = new float[Math.max(0, outFrames) * 2];
        int n = 0;
        double pos = o.resamplePos;
        while (pos < frames && n < outFrames) {
            int i = (int) pos;
            double t = pos - i;
            float l0 = i == 0 ? o.lastL : data[i - 1], r0 = i == 0 ? o.lastR : (ch > 1 ? data[frames + i - 1] : data[i - 1]);
            float l1 = data[i], r1 = ch > 1 ? data[frames + i] : data[i];
            out[n * 2] = (float) (l0 + (l1 - l0) * t);
            out[n * 2 + 1] = (float) (r0 + (r1 - r0) * t);
            n++;
            pos += step;
        }
        o.resamplePos = pos - frames;
        o.lastL = data[frames - 1];
        o.lastR = ch > 1 ? data[frames * 2 - 1] : data[frames - 1];
        if (n == 0) return;
        AudioEngine.get().push(key, out, n, true);
        // Envoi réseau par blocs de 20 ms, compressés en ADPCM
        for (int i = 0; i < n; i++) {
            o.pending[o.pendingFrames * 2] = out[i * 2];
            o.pending[o.pendingFrames * 2 + 1] = out[i * 2 + 1];
            if (++o.pendingFrames == 960) {
                byte[] block = Adpcm.encode(o.pending, 960);
                ModNetwork.CHANNEL.sendToServer(new BroadcastChunkPacket(key.pos(), key.slot(), (byte) 1, o.seq++, 0, 1, block));
                o.pendingFrames = 0;
            }
        }
    }

    // ================================================================= navigateurs

    private static boolean isLocalController(BrowserHost h) {
        var mc = Minecraft.getInstance();
        return mc.player != null && h.playController() != null && mc.player.getUUID().equals(h.playController());
    }

    /** Appelé à chaque image où l'écran est dessiné. Renvoie null si pas de navigateur local. */
    public Entry request(ScreenBlockEntity be) {
        return request((BrowserHost) be);
    }

    /** Demande (ou crée) le navigateur d'une source — uniquement chez le joueur qui la contrôle. */
    public Entry request(BrowserHost h) {
        if (!h.browserActive()) {
            lastRefusal = "Aucune page";
            return null;
        }
        if (!isLocalController(h)) {
            lastRefusal = "Diffusé par un autre joueur";
            return null;
        }
        if (!Web.isInitialized()) {
            lastRefusal = "Navigateur en préparation";
            return null;
        }
        Key key = new Key(h.hostPos().immutable(), h.slot());
        Entry e = entries.get(key);
        if (e == null) {
            long screens = entries.keySet().stream().filter(k -> k.slot() == 0).count();
            long decks = entries.size() - screens;
            if (h.slot() == 0 ? screens >= ClientConfig.MAX_BROWSERS.get() : decks >= 6) {
                lastRefusal = h.slot() == 0 ? "Trop d'écrans actifs" : "Trop de platines actives";
                return null;
            }
            if (distanceTo(h) > ClientConfig.LOAD_DISTANCE.get()) {
                lastRefusal = "Trop loin";
                return null;
            }
            e = create(h, key);
            entries.put(key, e);
        }
        e.lastUsed = tick;
        sync(e, h);
        return e;
    }

    /** Un média vient d'être téléchargé : on recharge les navigateurs qui l'attendaient. */
    public void reloadMedia(String name) {
        for (Entry e : entries.values()) {
            if (("media:" + name).equals(e.loadedUrl)) e.browser.loadURL(MediaUrls.resolve(e.loadedUrl));
        }
    }

    /** Navigateur local d'une source (null si ce joueur ne la contrôle pas). */
    public Entry browser(BlockPos pos, int slot) {
        return entries.get(new Key(pos, slot));
    }

    /** Navigateur local d'une platine (deck 0, 1, 2 = A, B, C). */
    public Entry getDeck(BlockPos booth, int deck) {
        return entries.get(new Key(booth, deck + 1));
    }

    /** Toutes les clés des navigateurs ouverts localement (pour la capture d'image). */
    public Iterable<Map.Entry<Key, Entry>> localEntries() {
        return entries.entrySet();
    }

    /** Identifiant stable d'une télé : serveur (ou monde solo), dimension et position. */
    private static String tvProfile(ScreenBlockEntity s) {
        var mc = Minecraft.getInstance();
        String where = mc.getCurrentServer() != null ? mc.getCurrentServer().ip
                : mc.getSingleplayerServer() != null ? "solo_" + mc.getSingleplayerServer().getWorldData().getLevelName() : "inconnu";
        var p = s.getBlockPos();
        return where + "_" + s.getLevel().dimension().location().getPath() + "_" + p.getX() + "_" + p.getY() + "_" + p.getZ();
    }

    private Entry create(BrowserHost h, Key key) {
        int[] res = resolution(h);
        String url = MediaUrls.resolve(h.browserUrl());
        // Une télé = sa propre identité YouTube (association avec les téléphones), gardée d'une partie à l'autre
        WebBrowser browser = h instanceof ScreenBlockEntity s ? Web.createBrowser(url, res[0], res[1], tvProfile(s)) : Web.createBrowser(url, false, res[0], res[1]);
        browser.setDevice(WebBrowser.Device.TV); // télés et écrans de cinéma : identité « télé »
        if (h instanceof ScreenBlockEntity s) browser.setTvName(NamedDevice.displayName(s.getLevel(), s.getBlockPos()));
        ResourceLocation tex = new ResourceLocation(CinemaTV.MODID, "browser/" + textureCounter++);
        Minecraft.getInstance().getTextureManager().register(tex, new BrowserTexture(browser.getRenderer()));
        captureAudio(browser);
        byBrowser.put(browser, key);
        return new Entry(browser, tex, h.browserUrl(), res[0], res[1]);
    }

    private void sync(Entry e, BrowserHost h) {
        if (h instanceof ScreenBlockEntity s && tick % 40 == 0) e.browser.setTvName(NamedDevice.displayName(s.getLevel(), s.getBlockPos())); // renommée
        if (!h.browserUrl().equals(e.loadedUrl)) {
            e.loadedUrl = h.browserUrl();
            e.browser.loadURL(MediaUrls.resolve(e.loadedUrl));
        }
        int[] res = resolution(h);
        if (res[0] != e.resW || res[1] != e.resH) {
            e.resW = res[0];
            e.resH = res[1];
            e.browser.resize(res[0], res[1]);
        }
    }

    /** Retrouve la source d'une clé dans le monde (null si elle n'existe plus). */
    public static BrowserHost resolve(Key k) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        var be = level.getBlockEntity(k.pos());
        if (k.slot() == 0 && be instanceof ScreenBlockEntity s) return s;
        if (k.slot() > 0 && be instanceof ClubDeviceBlockEntity c && c.kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            return c.decks[Math.min(k.slot() - 1, 2)];
        }
        return null;
    }

    public void tick() {
        tick++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            closeAll();
            return;
        }
        long grace = ClientConfig.UNLOAD_SECONDS.get() * 20L;
        int unloadDist = ClientConfig.LOAD_DISTANCE.get() + 16;

        // Les platines jouent même quand personne ne regarde la table (chez le DJ qui les contrôle)
        for (BlockPos dj : ClubDeviceBlockEntity.CLIENT_DJ) {
            if (mc.level.getBlockEntity(dj) instanceof ClubDeviceBlockEntity c && c.kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
                for (ClubDeviceBlockEntity.DeckHost d : c.decks) {
                    if (isLocalController(d)) request(d);
                }
            }
        }

        Iterator<Map.Entry<Key, Entry>> it = entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, Entry> me = it.next();
            Entry e = me.getValue();
            BrowserHost h = resolve(me.getKey());
            boolean keep = h != null && h.browserActive() && isLocalController(h)
                    && tick - e.lastUsed <= grace && distanceTo(h) <= unloadDist;
            if (!keep) {
                close(e);
                it.remove();
            } else if (tick % 10 == 0) {
                e.browser.executeJavaScript(String.format(Locale.ROOT, PAGE_JS, h.fxSpeed() / 100.0), e.browser.getURL(), 0);
                e.browser.executeJavaScript(String.format(Locale.ROOT, CLEAN_JS, h.cleanVideo()), e.browser.getURL(), 0);
                if (h instanceof ClubDeviceBlockEntity.DeckHost d) DeckLoop.apply(e.browser, d.booth(), d.index);
                if (tick % 40 == 0) followUrl(e, h);
                if (e.loadedUrl.startsWith("tvos:") && h instanceof ScreenBlockEntity s) TvOs.poll(e, s);
            }
        }
    }

    /**
     * Script de page (relancé toutes les 0,5 s) : volume du média à fond (le volume est géré par le mixeur),
     * vitesse / pitch, et clic automatique sur "Passer la pub".
     */
    private static final String PAGE_JS = """
            (function(spd){
              document.querySelectorAll('video,audio').forEach(function(m){
                if (m.volume !== 1) m.volume = 1;
                if (m.muted) m.muted = false;
                if (Math.abs(m.playbackRate - spd) > 0.001) { m.preservesPitch = false; m.playbackRate = spd; }
              });
              var sk = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
              if (sk) sk.click();
            })(%.3f);
            """;

    /** Affiche uniquement la vidéo principale, en plein écran dans la page (ou annule). */
    private static final String CLEAN_JS = """
            (function(on){
              var id = '__ctv_clean', st = document.getElementById(id);
              if (!on) { if (st) st.remove(); return; }
              var best = null, area = 0;
              document.querySelectorAll('video').forEach(function(v){
                var a = v.offsetWidth * v.offsetHeight;
                if (a >= area) { best = v; area = a; }
              });
              document.querySelectorAll('video[data-ctv-main]').forEach(function(o){ if (o !== best) o.removeAttribute('data-ctv-main'); });
              if (best) best.setAttribute('data-ctv-main', '1');
              if (!st) { st = document.createElement('style'); st.id = id; (document.head || document.documentElement).appendChild(st); }
              st.textContent = 'html,body{overflow:hidden!important;background:#000!important}'
                + 'body *{visibility:hidden!important}'
                + 'video[data-ctv-main],img[data-ctv-main]{visibility:visible!important;position:fixed!important;top:0!important;left:0!important;'
                + 'width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;'
                + 'z-index:2147483647!important;object-fit:contain!important;background:#000!important;transform:none!important;margin:0!important}';
            })(%s);
            """;

    /** Bascule lecture / pause de la vidéo ou du son principal. */
    public static final String TOGGLE_JS = """
            (function(){
              var v = document.querySelector('video[data-ctv-main]') || document.querySelector('video') || document.querySelector('audio');
              if (!v) return;
              if (v.paused) { var r = v.play(); if (r && r.catch) r.catch(function(){}); } else v.pause();
            })();
            """;

    /** Le contrôleur a navigué : l'adresse est enregistrée, pour reprendre la même page si un autre prend la main. */
    private static void followUrl(Entry e, BrowserHost h) {
        String cur = e.browser.getURL();
        if (cur == null || cur.isEmpty() || cur.equals(h.browserUrl()) || cur.startsWith("file:")
                || ScreenBlockEntity.sanitizeUrl(cur).isEmpty()) return;
        e.loadedUrl = cur;
        if (h instanceof ScreenBlockEntity s) {
            ClientHooks.send(s, cur, s.getWidth(), s.getHeight(), s.getVolume(), s.isPowered());
        } else if (h instanceof ClubDeviceBlockEntity.DeckHost d) {
            ClubDeviceBlockEntity b = d.booth();
            b.deckUrl[d.index] = cur;
            ModNetwork.CHANNEL.sendToServer(new com.cinematv.network.DjUpdatePacket(
                    b.getBlockPos(), d.index, cur, b.deckVolume[d.index], b.deckClean[d.index], b.crossfader,
                    b.deckSpeed[d.index], b.deckFx[d.index]));
        }
    }

    private static double distanceTo(BrowserHost h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return Double.MAX_VALUE;
        Vec3 c = Vec3.atBottomCenterOf(h.hostPos());
        if (h instanceof ScreenBlockEntity s) c = c.add(0, s.getHeight() / 2.0, 0);
        return mc.player.position().distanceTo(c);
    }

    private static int[] resolution(BrowserHost h) {
        // Vraie télé : toujours en 1920×1080, une vidéo Full HD s'affiche pixel pour pixel
        if (h instanceof ScreenBlockEntity s && s.getBlockState().getBlock() instanceof com.cinematv.block.TvBlock) return new int[]{1920, 1080};
        int base = ClientConfig.RESOLUTION.get();
        double ratio = (double) h.aspectH() / h.aspectW();
        int w, rh;
        if (ratio <= 1) {
            w = base;
            rh = (int) Math.round(base * ratio);
        } else {
            rh = base;
            w = (int) Math.round(base / ratio);
        }
        return new int[]{Math.max(w, 64), Math.max(rh, 64)};
    }

    private void close(Entry e) {
        byBrowser.remove(e.browser);
        audioOut.remove(e.browser);
        Minecraft.getInstance().getTextureManager().release(e.texture);
        e.browser.setFocus(false);
        e.browser.close();
        // Chromium qui se ferme rend le curseur de la souris visible : on la recapture si aucun menu n'est ouvert
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.screen == null && mc.level != null && mc.isWindowActive()) {
                mc.mouseHandler.releaseMouse();
                mc.mouseHandler.grabMouse();
            }
        });
    }

    public void closeAll() {
        entries.values().forEach(this::close);
        entries.clear();
    }
}
