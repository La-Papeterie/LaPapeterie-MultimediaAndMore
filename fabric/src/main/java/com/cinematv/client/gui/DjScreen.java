package com.cinematv.client.gui;

import com.minephone.client.web.WebBrowser;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.NamedDevice;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.block.SoundFx;
import com.cinematv.client.BrowserManager;
import com.cinematv.client.audio.AudioEngine;
import com.cinematv.client.audio.Samples;
import com.cinematv.network.DjActionPacket;
import com.cinematv.network.DjSendPacket;
import com.cinematv.network.DjUpdatePacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.lwjgl.glfw.GLFW;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Table de mixage façon contrôleur DJ : deux platines (les fenêtres de navigateur remplacent les jog wheels),
 * mixeur au centre (trim, EQ 3 bandes avec "kill", filtre, écho, réverbe, faders de voie, crossfader),
 * pads (hot cues ou sons d'ambiance), pitch, et bandeau d'effets (fumée, confettis, flammes, pyro, CO2, strobos, UV).
 * Le bouton "DECK C" de gauche remplace la platine A par la fenêtre VIDÉO (muette) envoyée aux écrans.
 */
public class DjScreen extends Screen {
    private static final String[] NAMES = {"DECK A", "DECK B", "DECK C · VIDÉO"};
    private static final int[] COLORS = {0xFF29B6F6, 0xFFFF7043, 0xFF66BB6A};
    private static final String[][] MUSIC_SITES = {
            {"YouTube", "https://www.youtube.com"}, {"Music", "https://music.youtube.com"},
            {"SoundCloud", "https://soundcloud.com"}, {"Radio", ""}};
    private static final String[][] VIDEO_SITES = {
            {"YouTube", "https://www.youtube.com"}, {"Twitch", "https://www.twitch.tv"},
            {"Vimeo", "https://vimeo.com"}, {"Médias", ""}};
    /** Radios (flux directs quand ils existent, sinon le lecteur du site). */
    public static final String[][] RADIOS = {
            {"Skyrock", "http://icecast.skyrock.net/s/natio_mp3_128k"},
            {"Fun Radio", "https://www.funradio.fr/direct"},
            {"NRJ", "https://scdn.nrjaudio.fm/adwz2/fr/30001/mp3_128.mp3"},
            {"RFM", "https://stream.rfm.fr/rfm.mp3"},
            {"Mouv'", "https://icecast.radiofrance.fr/mouv-midfi.mp3"},
            {"France Inter", "https://icecast.radiofrance.fr/franceinter-midfi.mp3"}};
    private static final int[] ECHO_TIMES = {125, 250, 375, 500, 750};
    private static final String[] ECHO_NAMES = {"1/4", "1/2", "3/4", "1", "3/2"};

    private static final String MEDIA_JS = "var m=[...document.querySelectorAll('video,audio')].find(function(x){return x.duration>0;})"
            + "||document.querySelector('video,audio');";
    private static final String SEEK_JS = "(function(d){" + MEDIA_JS + "if(m)m.currentTime=Math.max(0,m.currentTime+d);})(%d);";
    private static final String CUE_JS = "(function(){" + MEDIA_JS + "if(m){m.pause();m.currentTime=0;}})();";
    private static final String HOTCUE_SET_JS = "(function(i){" + MEDIA_JS + "if(!m)return;window.__ctvCue=window.__ctvCue||{};"
            + "window.__ctvCue[i]=m.currentTime;})(%d);";
    private static final String HOTCUE_GO_JS = "(function(i){" + MEDIA_JS + "if(m&&window.__ctvCue&&window.__ctvCue[i]!=null)"
            + "{m.currentTime=window.__ctvCue[i];m.play();}})(%d);";

    private final BlockPos pos;
    private final EditBox[] urlBox = new EditBox[ClubDeviceBlockEntity.DECKS];
    private final int[][] preview = new int[ClubDeviceBlockEntity.DECKS][4]; // x, y, w, h
    private int activeDeck = -1;
    /** Fenêtre agrandie (-1 = vue contrôleur). */
    private int zoom = -1;
    /** Platine affichée à gauche : A (0) ou C (2). */
    private int leftDeck = 0;
    /** Pads : true = sons d'ambiance, false = hot cues (par côté). */
    private final boolean[] samplerMode = {false, true};
    private final boolean[][] cueSet = new boolean[ClubDeviceBlockEntity.DECKS][4];
    /** Menu de choix (radios / médias) ouvert pour une platine. */
    private int radioMenu = -1;
    private final boolean[] deckDirty = new boolean[ClubDeviceBlockEntity.DECKS];
    private boolean mixerDirty, smokeDirty, uvDirty, smokeRangeDirty;
    private int ticks;
    /** Frappes du bouton TAP (tempo), par platine. */
    private final long[][] taps = new long[ClubDeviceBlockEntity.DECKS][8];
    private final int[] tapCount = new int[ClubDeviceBlockEntity.DECKS];
    private BlockPos target; // SmartScreen le plus proche

    public DjScreen(BlockPos pos) {
        super(Component.literal("Table de mixage"));
        this.pos = pos;
    }

    private ClubDeviceBlockEntity dj() {
        return minecraft.level.getBlockEntity(pos) instanceof ClubDeviceBlockEntity b ? b : null;
    }

    private ScreenBlockEntity targetScreen() {
        return target != null && minecraft.level.getBlockEntity(target) instanceof ScreenBlockEntity s ? s : null;
    }

    private void findTarget() {
        target = null;
        double best = 48 * 48;
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (!minecraft.level.hasChunk(cx + dx, cz + dz)) continue;
                for (BlockEntity be : minecraft.level.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    if (be instanceof ScreenBlockEntity s && s.getBlockPos().distSqr(pos) < best) {
                        best = s.getBlockPos().distSqr(pos);
                        target = s.getBlockPos();
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ envoi au serveur

    private void sendDeck(int d) {
        ClubDeviceBlockEntity b = dj();
        if (b != null) ModNetwork.CHANNEL.sendToServer(new DjUpdatePacket(pos, d, b.deckUrl[d], b.deckVolume[d], b.deckClean[d],
                b.crossfader, b.deckSpeed[d], b.deckFx[d]));
    }

    private void sendMixer() {
        ClubDeviceBlockEntity b = dj();
        if (b != null) ModNetwork.CHANNEL.sendToServer(new DjUpdatePacket(pos, -1, "", 0, false, b.crossfader));
    }

    private void action(int action, int value) {
        ModNetwork.CHANNEL.sendToServer(new DjActionPacket(pos, action, value));
    }

    // ------------------------------------------------------------------ actions des platines

    private void open(int d, String url) {
        ClubDeviceBlockEntity b = dj();
        if (b == null || url.isEmpty()) return;
        b.deckUrl[d] = url; // aperçu immédiat
        b.deckClean[d] = false;
        cueSet[d] = new boolean[4];
        if (b.deckLoop[d]) { b.deckLoop[d] = false; sendLoop(b, d, com.cinematv.client.DeckLoop.CMD_NONE); }
        sendDeck(d);
        BrowserManager.Entry e = BrowserManager.get().getDeck(pos, d);
        if (e != null && !url.equals(e.loadedUrl)) {
            e.loadedUrl = url;
            e.browser.loadURL(com.cinematv.client.MediaUrls.resolve(url));
        }
        activeDeck = d;
        radioMenu = -1;
    }

    private void load(int d) {
        String in = urlBox[d].getValue().trim();
        if (in.isEmpty()) return;
        String low = in.toLowerCase(Locale.ROOT);
        String url = low.startsWith("http://") || low.startsWith("https://") || low.startsWith("media:") ? in
                : !in.contains(" ") && in.contains(".") ? "https://" + in
                : (d == 2 ? "https://www.youtube.com/results?search_query=" : "https://music.youtube.com/search?q=")
                + URLEncoder.encode(in, StandardCharsets.UTF_8);
        urlBox[d].setFocused(false);
        setFocused(null);
        open(d, url);
    }

    // ------------------------------------------------------------------ boucles

    private void sendLoop(ClubDeviceBlockEntity b, int d, int cmd) {
        action(DjActionPacket.LOOP, d | (b.deckLoop[d] ? 4 : 0) | b.deckLoopBeats[d] << 3);
        com.cinematv.client.DeckLoop.apply(browser(d), b, d, cmd); // effet immédiat chez le DJ
    }

    private void loopToggle(int d) {
        ClubDeviceBlockEntity b = dj();
        if (b == null) return;
        b.deckLoop[d] = !b.deckLoop[d];
        sendLoop(b, d, com.cinematv.client.DeckLoop.CMD_NONE);
    }

    private void loopLength(int d, int delta) {
        ClubDeviceBlockEntity b = dj();
        if (b == null) return;
        b.deckLoopBeats[d] = Mth.clamp(b.deckLoopBeats[d] + delta, 0, ClubDeviceBlockEntity.LOOP_BEATS.length - 1);
        sendLoop(b, d, com.cinematv.client.DeckLoop.CMD_NONE);
    }

    private void loopIn(int d) {
        ClubDeviceBlockEntity b = dj();
        if (b != null) sendLoop(b, d, com.cinematv.client.DeckLoop.CMD_IN);
    }

    private void setBpm(int d, int bpm10) {
        ClubDeviceBlockEntity b = dj();
        if (b == null) return;
        b.deckBpm[d] = Mth.clamp(bpm10, 400, 2500);
        action(DjActionPacket.BPM, d | b.deckBpm[d] << 2);
        com.cinematv.client.DeckLoop.apply(browser(d), b, d);
    }

    /** TAP : le tempo entendu (pitch compris) est ramené au tempo d'origine du morceau. */
    private void tap(int d) {
        ClubDeviceBlockEntity b = dj();
        if (b == null) return;
        long now = System.currentTimeMillis();
        long[] t = taps[d];
        if (tapCount[d] > 0 && now - t[(tapCount[d] - 1) % t.length] > 2000) tapCount[d] = 0;
        t[tapCount[d] % t.length] = now;
        tapCount[d]++;
        int n = Math.min(tapCount[d], t.length);
        if (n < 2) return;
        long first = t[(tapCount[d] - n) % t.length];
        double heard = 60000.0 * (n - 1) / (now - first);
        setBpm(d, (int) Math.round(heard * 1000.0 / b.deckSpeed[d]));
    }

    private void js(int d, String code) {
        BrowserManager.Entry e = BrowserManager.get().getDeck(pos, d);
        if (e != null) e.browser.executeJavaScript(code, e.browser.getURL(), 0);
    }

    private void pad(int side, int d, int i) {
        if (samplerMode[side]) {
            int id = side * 4 + i;
            action(DjActionPacket.SAMPLE, id);
            return;
        }
        if (!cueSet[d][i]) {
            js(d, String.format(Locale.ROOT, HOTCUE_SET_JS, i));
            cueSet[d][i] = true;
        } else {
            js(d, String.format(Locale.ROOT, HOTCUE_GO_JS, i));
        }
    }

    private void sendToScreen(int d) {
        ClubDeviceBlockEntity b = dj();
        ScreenBlockEntity s = targetScreen();
        if (b == null || s == null) return;
        if (!b.deckClean[d]) {
            b.deckClean[d] = true;
            sendDeck(d);
        }
        ModNetwork.CHANNEL.sendToServer(new DjSendPacket(pos, d, s.getBlockPos()));
        s.sourceBooth = pos;
        s.sourceDeck = d;
        rebuildWidgets();
    }

    private void stopScreen() {
        ScreenBlockEntity s = targetScreen();
        if (s == null) return;
        ModNetwork.CHANNEL.sendToServer(new DjSendPacket(pos, -1, s.getBlockPos()));
        s.sourceBooth = null;
        s.sourceDeck = -1;
        rebuildWidgets();
    }

    // ------------------------------------------------------------------ EQ 3 bandes -> égaliseur 5 bandes

    private static int low(SoundFx f) { return f.eq[0]; }
    private static int mid(SoundFx f) { return f.eq[2]; }
    private static int high(SoundFx f) { return f.eq[4]; }

    private static void setLow(SoundFx f, int v) { f.eq[0] = v; f.eq[1] = (v + f.eq[2]) / 2; }
    private static void setMid(SoundFx f, int v) { f.eq[2] = v; f.eq[1] = (f.eq[0] + v) / 2; f.eq[3] = (v + f.eq[4]) / 2; }
    private static void setHigh(SoundFx f, int v) { f.eq[4] = v; f.eq[3] = (f.eq[2] + v) / 2; }

    // ------------------------------------------------------------------ mise en page

    @Override
    protected void init() {
        ClubDeviceBlockEntity b = dj();
        if (b == null) {
            onClose();
            return;
        }
        var me = minecraft.player;
        if (me != null && !me.getUUID().equals(b.djController)) {
            b.djController = me.getUUID();
            sendMixer(); // ouvrir la table = en devenir le DJ
        }
        findTarget();
        for (int[] r : preview) r[2] = 0;
        int m = 6;
        if (zoom >= 0) {
            layoutBig(b, zoom, m);
            return;
        }
        int mixW = Math.min(176, width / 3);
        int deckW = (width - mixW - 4 * m) / 2;
        int top = 22, bottom = 46;
        layoutDeck(b, leftDeck, 0, m, top, deckW, height - top - bottom);
        layoutDeck(b, 1, 1, width - m - deckW, top, deckW, height - top - bottom);
        layoutMixer(b, m + deckW + m, top, mixW, height - top - bottom);
        layoutEffects(b, m, height - bottom + 4, width - 2 * m);
    }

    private void layoutBig(ClubDeviceBlockEntity b, int d, int m) {
        addRenderableWidget(Button.builder(Component.literal("← Contrôleur"), bt -> { zoom = -1; rebuildWidgets(); })
                .bounds(m, 24, 80, 18).build());
        sites(d, m + 84, 24, width - 2 * m - 84 - 200);
        searchBox(d, width - m - 196, 25, 196);
        int y = 46, maxH = height - y - 30, pw = width - 2 * m, ph = pw * 9 / 16;
        if (ph > maxH) {
            ph = maxH;
            pw = ph * 16 / 9;
        }
        preview[d] = new int[]{(width - pw) / 2, y, pw, ph};
        int by = y + ph + 6, bw = 90;
        addRenderableWidget(Button.builder(Component.literal("▶❚❚ Lecture"), bt -> js(d, BrowserManager.TOGGLE_JS))
                .bounds(width / 2 - bw * 3 / 2 - 4, by, bw, 18).build());
        addRenderableWidget(Button.builder(Component.literal(b.deckClean[d] ? "Vidéo seule : OUI" : "Vidéo seule : NON"), bt -> {
            b.deckClean[d] = !b.deckClean[d];
            sendDeck(d);
            rebuildWidgets();
        }).bounds(width / 2 - bw / 2, by, bw, 18).build());
        sendButton(d, width / 2 + bw / 2 + 4, by, bw);
    }

    private void sites(int d, int x, int y, int w) {
        String[][] sites = d == 2 ? VIDEO_SITES : MUSIC_SITES;
        int sw = (w - 3 * 2) / 4;
        for (int i = 0; i < sites.length; i++) {
            String url = sites[i][1];
            String name = sites[i][0];
            addRenderableWidget(Button.builder(Component.literal(name), bt -> {
                if (url.isEmpty()) {
                    if (name.equals("Médias")) minecraft.setScreen(new MediaLibraryScreen(this, path -> open(d, path)));
                    else { radioMenu = radioMenu == d ? -1 : d; rebuildWidgets(); }
                } else {
                    open(d, url);
                }
            }).bounds(x + i * (sw + 2), y, sw, 16).build());
        }
    }

    private void searchBox(int d, int x, int y, int w) {
        String prev = urlBox[d] != null ? urlBox[d].getValue() : "";
        urlBox[d] = new EditBox(font, x, y, w - 26, 14, Component.literal("Recherche"));
        urlBox[d].setMaxLength(ScreenBlockEntity.MAX_URL);
        urlBox[d].setHint(Component.literal(d == 2 ? "Chercher une vidéo…" : "Titre, artiste ou adresse…"));
        urlBox[d].setValue(prev);
        addRenderableWidget(urlBox[d]);
        addRenderableWidget(Button.builder(Component.literal("OK"), bt -> load(d)).bounds(x + w - 24, y - 1, 24, 16).build());
    }

    /** Envoie la vidéo de cette platine sur les blocs Screen de la table (re-clic : retour au DECK C). */
    private void sendButton(int d, int x, int y, int w) {
        ClubDeviceBlockEntity b = dj();
        if (b == null) return;
        boolean onScreen = b.screenDeck == d;
        Button send = addRenderableWidget(Button.builder(Component.literal(onScreen ? "● Sur les Screens" : "→ Screen"), bt -> {
            int target = onScreen && d != 2 ? 2 : d;
            b.screenDeck = target;
            if (target == d && !b.deckClean[d]) {
                b.deckClean[d] = true; // les Screens ne montrent que la vidéo
                sendDeck(d);
            }
            action(DjActionPacket.SCREEN_DECK, target);
            rebuildWidgets();
        }).bounds(x, y, w, 16).build());
        send.setTooltip(Tooltip.create(Component.literal(onScreen
                ? (d == 2 ? "Les blocs Screen affichent ce DECK C" : "Clique pour remettre le DECK C sur les Screens")
                : "Afficher cette vidéo (seule) sur les blocs Screen liés à cette table")));
    }

    /** Une platine : sites, recherche, fenêtre (jog), pitch, transport, pads. */
    private void layoutDeck(ClubDeviceBlockEntity b, int d, int side, int x, int y, int w, int h) {
        int accent = COLORS[d];
        int pitchW = 14;
        boolean pitchLeft = side == 0;
        int innerX = pitchLeft ? x + pitchW + 4 : x, innerW = w - pitchW - 4;
        int yy = y + 12;
        sites(d, innerX, yy, innerW);
        yy += 18;
        searchBox(d, innerX, yy + 1, innerW);
        yy += 18;
        // Fenêtre 16:9 (à la place du jog wheel)
        int controls = 18 + 4 + 16 + 4 + 18 + 4 + 18 + 4; // transport + boucle + pads + mode
        int maxH = y + h - yy - controls;
        int pw = innerW, ph = pw * 9 / 16;
        if (ph > maxH) {
            ph = Math.max(30, maxH);
            pw = ph * 16 / 9;
        }
        preview[d] = new int[]{innerX + (innerW - pw) / 2, yy, pw, ph};
        // Pitch (tempo ±16 %), vertical, à l'extérieur
        int px = pitchLeft ? x : x + w - pitchW;
        addRenderableWidget(new DjWidgets.Fader(px, yy, pitchW, ph, true, "TEMPO %", 84, 116, 100, true, accent,
                () -> b.deckSpeed[d], v -> { b.deckSpeed[d] = v; deckDirty[d] = true; }));
        yy += ph + 4;
        // Transport
        int n = 6, bw = (innerW - (n - 1) * 2) / n;
        int tx = innerX;
        addRenderableWidget(new DjWidgets.Pad(tx, yy, bw, 18, () -> "CUE", () -> 0xFFFFB300, () -> false,
                () -> js(d, CUE_JS), null));
        addRenderableWidget(new DjWidgets.Pad(tx += bw + 2, yy, bw, 18, () -> "▶❚❚", () -> 0xFF66BB6A, () -> false,
                () -> js(d, BrowserManager.TOGGLE_JS), null));
        addRenderableWidget(new DjWidgets.Pad(tx += bw + 2, yy, bw, 18, () -> "◀◀ 10", () -> 0xFF78909C, () -> false,
                () -> js(d, String.format(Locale.ROOT, SEEK_JS, -10)), null));
        addRenderableWidget(new DjWidgets.Pad(tx += bw + 2, yy, bw, 18, () -> "10 ▶▶", () -> 0xFF78909C, () -> false,
                () -> js(d, String.format(Locale.ROOT, SEEK_JS, 10)), null));
        addRenderableWidget(new DjWidgets.Pad(tx += bw + 2, yy, bw, 18, () -> "⛶", () -> 0xFF78909C, () -> false,
                () -> { zoom = d; activeDeck = d; rebuildWidgets(); }, null));
        if (side == 0) {
            addRenderableWidget(new DjWidgets.Pad(tx + bw + 2, yy, bw, 18, () -> leftDeck == 2 ? "DECK A" : "DECK C",
                    () -> leftDeck == 2 ? COLORS[0] : COLORS[2], () -> leftDeck == 2,
                    () -> { leftDeck = leftDeck == 2 ? 0 : 2; activeDeck = leftDeck; rebuildWidgets(); }, null))
                    .setTooltip(Tooltip.create(Component.literal("Basculer cette platine entre DECK A (musique) et DECK C (vidéo des écrans)")));
        } else {
            addRenderableWidget(new DjWidgets.Pad(tx + bw + 2, yy, bw, 18, () -> b.deckClean[d] ? "VIDÉO✓" : "VIDÉO",
                    () -> 0xFF26C6DA, () -> b.deckClean[d],
                    () -> { b.deckClean[d] = !b.deckClean[d]; sendDeck(d); }, null))
                    .setTooltip(Tooltip.create(Component.literal("Afficher seulement la vidéo (sans le site autour)")));
        }
        yy += 22;
        // Boucle : IN, ÷2, LOOP (marche/arrêt), ×2, BPM (TAP)
        int lw = (innerW - 5 * 2) / 6;
        int lx = innerX;
        addRenderableWidget(new DjWidgets.Pad(lx, yy, lw, 16, () -> "IN", () -> 0xFF8BC34A, () -> false,
                () -> loopIn(d), null))
                .setTooltip(Tooltip.create(Component.literal("LOOP IN : pose le départ de la boucle ici.\n"
                        + "Sans IN, la boucle part de l'endroit où tu l'actives.")));
        addRenderableWidget(new DjWidgets.Pad(lx += lw + 2, yy, lw, 16, () -> "÷2", () -> 0xFF8BC34A, () -> false,
                () -> loopLength(d, -1), null));
        addRenderableWidget(new DjWidgets.Pad(lx += lw + 2, yy, lw * 2 + 2, 16,
                () -> (b.deckLoop[d] ? "⟳ LOOP " : "LOOP ") + ClubDeviceBlockEntity.LOOP_NAMES[b.deckLoopBeats[d]],
                () -> 0xFF8BC34A, () -> b.deckLoop[d], () -> loopToggle(d),
                () -> { if (b.deckLoop[d]) sendLoop(b, d, com.cinematv.client.DeckLoop.CMD_RESTART); }) {
            @Override
            public boolean mouseScrolled(double mx, double my, double delta) {
                loopLength(d, delta > 0 ? 1 : -1);
                return true;
            }
        }).setTooltip(Tooltip.create(Component.literal("Boucle de N temps : clic = activer / couper en direct,\n"
                + "clic droit = revenir au départ, molette = longueur (1/4 à 32 temps).")));
        lx += lw * 2 + 4;
        addRenderableWidget(new DjWidgets.Pad(lx, yy, lw, 16, () -> "×2", () -> 0xFF8BC34A, () -> false,
                () -> loopLength(d, 1), null));
        addRenderableWidget(new DjWidgets.Pad(lx += lw + 2, yy, innerX + innerW - lx, 16,
                () -> String.format(Locale.ROOT, "%.1f", b.deckBpm[d] * b.deckSpeed[d] / 1000.0),
                () -> 0xFFFFB300, () -> false, () -> tap(d), () -> setBpm(d, 1200)) {
            @Override
            public boolean mouseScrolled(double mx, double my, double delta) {
                setBpm(d, b.deckBpm[d] + (int) Math.signum(delta) * (hasShiftDown() ? 1 : 10));
                return true;
            }
        }).setTooltip(Tooltip.create(Component.literal("BPM du morceau (pitch compris) : tape en rythme (TAP),\n"
                + "molette = ±1 (Maj : ±0,1), clic droit = 120.")));
        yy += 20;
        // Pads : hot cues ou sons d'ambiance
        int pbw = (innerW - 3 * 2) / 4;
        for (int i = 0; i < 4; i++) {
            final int k = i;
            addRenderableWidget(new DjWidgets.Pad(innerX + i * (pbw + 2), yy, pbw, 18,
                    () -> samplerMode[side] ? Samples.NAMES[side * 4 + k] : "CUE " + (k + 1),
                    () -> samplerMode[side] ? 0xFFAB47BC : 0xFFE53935,
                    () -> !samplerMode[side] && cueSet[d][k],
                    () -> pad(side, d, k),
                    () -> { if (!samplerMode[side]) cueSet[d][k] = false; })); // clic droit : effacer le cue
        }
        yy += 20;
        addRenderableWidget(new DjWidgets.Pad(innerX, yy, pbw * 2 + 2, 14, () -> samplerMode[side] ? "PADS : SAMPLER" : "PADS : HOT CUES",
                () -> 0xFF455A64, () -> false, () -> samplerMode[side] = !samplerMode[side], null))
                .setTooltip(Tooltip.create(Component.literal("Hot cues : 1er clic = poser, ensuite = sauter (clic droit = effacer).\n"
                        + "Sampler : sons d'ambiance joués sur les enceintes de la table.")));
        sendButton(d, innerX + pbw * 2 + 4, yy - 1, innerW - pbw * 2 - 4);
    }

    /** Mixeur central : trim, EQ, filtre, FX, faders, crossfader. */
    private void layoutMixer(ClubDeviceBlockEntity b, int x, int y, int w, int h) {
        int col = w / 2, k = Math.min(22, Math.max(14, (h - 150) / 8));
        int[] cx = {x + col / 2 - k / 2, x + col + col / 2 - k / 2};
        int yy = y + 12;
        for (int s = 0; s < 2; s++) {
            int d = s; // voies A et B
            SoundFx f = b.deckFx[d];
            int acc = COLORS[d];
            int ky = yy;
            addRenderableWidget(new DjWidgets.Knob(cx[s], ky, k, "TRIM", 0, 200, 100, acc, () -> f.gain, v -> { f.gain = v; deckDirty[d] = true; }));
            ky += k + 11;
            addRenderableWidget(new DjWidgets.Knob(cx[s], ky, k, "HI", -24, 6, 0, acc, () -> high(f), v -> { setHigh(f, v); deckDirty[d] = true; }));
            ky += k + 11;
            addRenderableWidget(new DjWidgets.Knob(cx[s], ky, k, "MID", -24, 6, 0, acc, () -> mid(f), v -> { setMid(f, v); deckDirty[d] = true; }));
            ky += k + 11;
            addRenderableWidget(new DjWidgets.Knob(cx[s], ky, k, "LOW", -24, 6, 0, acc, () -> low(f), v -> { setLow(f, v); deckDirty[d] = true; }));
            ky += k + 11;
            addRenderableWidget(new DjWidgets.Knob(cx[s], ky, k, "FILTER", -100, 100, 0, 0xFFFFD54F, () -> f.filter, v -> { f.filter = v; deckDirty[d] = true; }));
            ky += k + 11;
            int sk = k - 4;
            addRenderableWidget(new DjWidgets.Knob(cx[s] - sk / 2 - 2, ky, sk, "ECHO", 0, 90, 0, 0xFF26C6DA, () -> f.echo, v -> { f.echo = v; deckDirty[d] = true; }));
            addRenderableWidget(new DjWidgets.Knob(cx[s] + sk / 2 + 6, ky, sk, "REVERB", 0, 100, 0, 0xFF26C6DA, () -> f.reverb, v -> { f.reverb = v; deckDirty[d] = true; }));
            ky += sk + 11;
            int ei = 0;
            for (int i = 0; i < ECHO_TIMES.length; i++) if (ECHO_TIMES[i] == f.echoMs) ei = i;
            final int cur = ei;
            addRenderableWidget(new DjWidgets.Pad(x + s * col + 4, ky, col - 8, 12, () -> "ÉCHO " + ECHO_NAMES[cur] + " temps",
                    () -> 0xFF26C6DA, () -> false, () -> {
                f.echoMs = ECHO_TIMES[(cur + 1) % ECHO_TIMES.length];
                deckDirty[d] = true;
                rebuildWidgets();
            }, null));
            ky += 16;
            int fh = y + h - ky - 26;
            if (fh > 24) {
                addRenderableWidget(new DjWidgets.Fader(x + s * col + col / 2 - 7, ky, 14, fh, true, "VOLUME " + (d == 0 ? "A" : "B"),
                        0, 100, 100, false, acc, () -> b.deckVolume[d], v -> { b.deckVolume[d] = v; deckDirty[d] = true; }));
            }
        }
        addRenderableWidget(new DjWidgets.Fader(x + 6, y + h - 20, w - 12, 16, false, "CROSSFADER", 0, 100, 50, false, 0xFFFFFFFF,
                () -> b.crossfader, v -> { b.crossfader = v; mixerDirty = true; }));
    }

    /** Bandeau d'effets : machines pilotées à la main. */
    private void layoutEffects(ClubDeviceBlockEntity b, int x, int y, int w) {
        int n = 10, gap = 3, bw = (w - (n - 1) * gap) / n, h = 18;
        int i = 0;
        addRenderableWidget(new DjWidgets.Knob(x + 2, y + 2, 16, "DENSITÉ", 0, 100, 50, 0xFFB0BEC5,
                () -> b.smokeLevel, v -> { b.smokeLevel = v; smokeDirty = true; }));
        addRenderableWidget(new DjWidgets.Knob(x + 22, y + 2, 16, "PORTÉE", 2, 32, 10, 0xFFB0BEC5,
                () -> b.smokeRange, v -> { b.smokeRange = v; smokeRangeDirty = true; }));
        addRenderableWidget(new DjWidgets.Pad(x + 44, y + 4, bw * 2 + gap - 44, h, () -> "BOUFFÉE", () -> 0xFFB0BEC5, () -> false,
                () -> action(DjActionPacket.SMOKE_BURST, 0), null));
        i += 2;
        String[] names = {"CONFETTIS", "FLAMMES", "PYRO", "CO2", "STROBO"};
        int[] acts = {DjActionPacket.CONFETTI, DjActionPacket.FLAMES, DjActionPacket.PYRO, DjActionPacket.CO2, DjActionPacket.STROBE_BLAST};
        int[] cols = {0xFFEC407A, 0xFFFF7043, 0xFFFFCA28, 0xFFE0F7FA, 0xFFFFFFFF};
        for (int k = 0; k < names.length; k++, i++) {
            int a = acts[k];
            addRenderableWidget(new DjWidgets.Pad(x + i * (bw + gap), y + 4, bw, h, () -> names[a == acts[0] ? 0 : indexOf(acts, a)],
                    () -> cols[indexOf(acts, a)], () -> a == DjActionPacket.STROBE_BLAST && b.strobeHold, () -> {
                if (a == DjActionPacket.STROBE_BLAST) {
                    b.strobeHold = !b.strobeHold; // aperçu immédiat
                    action(a, b.strobeHold ? 1 : 0);
                } else {
                    action(a, 0);
                }
            }, null));
        }
        addRenderableWidget(new DjWidgets.Knob(x + i * (bw + gap) + 2, y + 2, 16, "UV", 0, 100, 0, 0xFF7E57C2,
                () -> b.uvLevel, v -> { b.uvLevel = v; uvDirty = true; }));
        i++;
        addRenderableWidget(new DjWidgets.Pad(x + i * (bw + gap), y + 4, bw * 2 + gap, h, () -> "Quitter", () -> 0xFF546E7A,
                () -> false, this::onClose, null));
        // Liste des radios
        if (radioMenu >= 0) {
            int[] r = preview[radioMenu];
            int rw = Math.min(r[2] - 8, 160), rx = r[0] + 4, ry = r[1] + 4;
            for (int k = 0; k < RADIOS.length; k++) {
                String url = RADIOS[k][1];
                int d = radioMenu;
                addRenderableWidget(Button.builder(Component.literal("📻 " + RADIOS[k][0]), bt -> open(d, url))
                        .bounds(rx, ry + k * 17, rw, 16).build());
            }
        }
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }

    @Override
    public void tick() {
        ++ticks;
        if (ticks % 3 != 0) return;
        for (int d = 0; d < deckDirty.length; d++) {
            if (deckDirty[d]) {
                deckDirty[d] = false;
                sendDeck(d);
            }
        }
        if (mixerDirty) {
            mixerDirty = false;
            sendMixer();
        }
        ClubDeviceBlockEntity b = dj();
        if (b != null && smokeDirty) {
            smokeDirty = false;
            action(DjActionPacket.SMOKE_LEVEL, b.smokeLevel);
        }
        if (b != null && smokeRangeDirty) {
            smokeRangeDirty = false;
            action(DjActionPacket.SMOKE_RANGE, b.smokeRange);
        }
        if (b != null && uvDirty) {
            uvDirty = false;
            action(DjActionPacket.UV, b.uvLevel);
        }
    }

    // ------------------------------------------------------------------ rendu

    private float vu(int d) {
        BrowserManager.Entry e = AudioEngine.get().analysis(new BrowserManager.Key(pos, d + 1));
        if (e == null || System.currentTimeMillis() - e.lastAudioMs > 400) return 0;
        return Mth.clamp(Math.max(e.bass, e.voice), 0, 1);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        ClubDeviceBlockEntity b = dj();
        // Châssis du contrôleur
        Look.brushed(g, 0, 0, width, height, 0xFF20242C, 0xFF0E1014);
        g.fillGradient(0, 0, width, 18, 0xFF2C313B, 0xFF0B0D11);
        g.fill(0, 18, width, 19, 0xFF000000);
        g.fill(0, 19, width, 20, 0x22FFFFFF);
        g.drawString(font, "CTV-DJ 2000 · " + (zoom >= 0 ? NAMES[zoom] : "4 DECKS PERFORMANCE CONTROLLER"), 8, 5, 0xFFCFD8DC);
        if (b == null) {
            super.render(g, mouseX, mouseY, pt);
            return;
        }
        if (zoom < 0) {
            int m = 6, mixW = Math.min(176, width / 3), deckW = (width - mixW - 4 * m) / 2;
            int top = 22, bottom = 46, mx0 = m + deckW + m;
            // panneaux
            panel(g, m - 2, top - 2, m + deckW + 2, height - bottom);
            panel(g, width - m - deckW - 2, top - 2, width - m + 2, height - bottom);
            panel(g, mx0 - 2, top - 2, mx0 + mixW + 2, height - bottom);
            panel(g, m - 2, height - bottom + 2, width - m + 2, height - 4);
            g.drawString(font, NAMES[leftDeck], m + 20, top, COLORS[leftDeck]);
            g.drawString(font, NAMES[1], width - m - deckW, top, COLORS[1]);
            String tl = String.format(Locale.ROOT, "%+.1f %%", b.deckSpeed[leftDeck] - 100f);
            String tr = String.format(Locale.ROOT, "%+.1f %%", b.deckSpeed[1] - 100f);
            g.drawString(font, tl, m + deckW - font.width(tl), top, 0xFF9AA3B5);
            g.drawString(font, tr, width - m - 18 - font.width(tr), top, 0xFF9AA3B5);
            g.drawCenteredString(font, "MIXER", mx0 + mixW / 2, top, 0xFFCFD8DC);
            // VU-mètres de voie
            int col = mixW / 2;
            for (int s = 0; s < 2; s++) {
                float v = vu(s);
                int vx = mx0 + s * col + col / 2 + 11, vy0 = height - bottom - 26, vh = 60;
                for (int i = 0; i < 12; i++) {
                    int ly = vy0 - i * (vh / 12);
                    boolean lit = v * 12 > i;
                    int c = i >= 10 ? 0xFFE53935 : i >= 7 ? 0xFFFFCA28 : 0xFF66BB6A;
                    if (lit) g.fill(vx - 1, ly - 4, vx + 5, ly + 1, Look.alpha(c, 60));
                    g.fill(vx, ly - 3, vx + 4, ly, lit ? c : 0xFF22262E);
                }
            }
            g.drawString(font, "A", mx0 + 4, height - bottom - 16, COLORS[0]);
            g.drawString(font, "B", mx0 + mixW - 9, height - bottom - 16, COLORS[1]);
        }
        for (int d = 0; d < ClubDeviceBlockEntity.DECKS; d++) {
            BrowserManager.Entry e = BrowserManager.get().request(b.decks[d]); // garde les platines ouvertes
            int[] r = preview[d];
            if (r[2] == 0) continue;
            int border = d == activeDeck ? 0xFFFFFFFF : COLORS[d];
            if (d == activeDeck) Look.glow(g, r[0] - 2, r[1] - 2, r[0] + r[2] + 2, r[1] + r[3] + 2, 3, COLORS[d], 3);
            Look.round(g, r[0] - 2, r[1] - 2, r[0] + r[2] + 2, r[1] + r[3] + 2, 3, border);
            g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0xFF000000);
            if (e != null) {
                g.blit(e.texture, r[0], r[1], r[2], r[3], 0f, 0f, e.resW, e.resH, e.resW, e.resH);
                // Google refuse les navigateurs pilotés : connexion dans une vraie fenêtre (même profil), comme sur le téléphone
                if (com.minephone.client.web.Web.loggingIn()) loginBar(g, r, "Connecte-toi dans la fenêtre, puis ferme-la", 0xEE1C1C1E);
                else if (isLogin(e)) loginBar(g, r, "Connexion bloquée ? Ouvrir dans le navigateur", 0xFF0A84FF);
            } else {
                String why = b.deckUrl[d].isEmpty() ? "Choisis un site ou une radio" : BrowserManager.get().lastRefusal;
                g.drawCenteredString(font, why.isEmpty() ? "Chargement…" : why, r[0] + r[2] / 2, r[1] + r[3] / 2 - 4, 0xFF777777);
            }
            if (d < 2 && zoom < 0) { // anneau de niveau autour de la fenêtre (comme l'anneau LED d'un jog)
                float v = vu(d) * b.decks[d].crossGain();
                int lit = (int) ((r[2] + 4) * v);
                g.fill(r[0] - 2, r[1] + r[3] + 2, r[0] - 2 + lit, r[1] + r[3] + 3, COLORS[d]);
            }
        }
        super.render(g, mouseX, mouseY, pt);
    }

    private static boolean isLogin(BrowserManager.Entry e) {
        String u = e == null ? null : e.browser.getURL();
        return u != null && u.contains("accounts.google.com");
    }

    /** Bandeau en bas de la fenêtre d'une platine. */
    private static int[] loginRect(int[] r) {
        return new int[]{r[0] + 4, r[1] + r[3] - 18, r[2] - 8, 14};
    }

    private void loginBar(GuiGraphics g, int[] r, String text, int color) {
        int[] b = loginRect(r);
        Look.round(g, b[0], b[1], b[0] + b[2], b[1] + b[3], 4, color);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, b[2] - 6), b[0] + b[2] / 2, b[1] + 3, 0xFFFFFFFF);
    }

    private static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Look.panel(g, x0, y0, x1, y1, 5, 0xFF1C2028);
    }

    // ------------------------------------------------------------------ souris / clavier vers les fenêtres

    private int deckAt(double mx, double my) {
        if (radioMenu >= 0) return -1; // la liste des radios est par-dessus
        for (int d = 0; d < ClubDeviceBlockEntity.DECKS; d++) {
            int[] r = preview[d];
            if (r[2] > 0 && mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) return d;
        }
        return -1;
    }

    private WebBrowser browser(int d) {
        BrowserManager.Entry e = BrowserManager.get().getDeck(pos, d);
        return e == null ? null : e.browser;
    }

    private int bx(int d, double mx) {
        BrowserManager.Entry e = BrowserManager.get().getDeck(pos, d);
        return e == null ? 0 : (int) ((mx - preview[d][0]) * e.resW / preview[d][2]);
    }

    private int by(int d, double my) {
        BrowserManager.Entry e = BrowserManager.get().getDeck(pos, d);
        return e == null ? 0 : (int) ((my - preview[d][1]) * e.resH / preview[d][3]);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (radioMenu >= 0) {
            radioMenu = -1;
            rebuildWidgets();
            return true;
        }
        int d = deckAt(mx, my);
        WebBrowser br = d < 0 ? null : browser(d);
        BrowserManager.Entry le = d < 0 ? null : BrowserManager.get().getDeck(pos, d);
        if (br != null && isLogin(le) && !com.minephone.client.web.Web.loggingIn()) {
            int[] lb = loginRect(preview[d]);
            if (mx >= lb[0] && mx < lb[0] + lb[2] && my >= lb[1] && my < lb[1] + lb[3]) {
                com.minephone.client.web.Web.login(br.getURL());
                return true;
            }
        }
        if (br != null) {
            activeDeck = d;
            for (EditBox u : urlBox) if (u != null) u.setFocused(false);
            setFocused(null);
            br.setFocus(true);
            br.sendMousePress(bx(d, mx), by(d, my), button);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        int d = deckAt(mx, my);
        WebBrowser br = d < 0 ? null : browser(d);
        BrowserManager.Entry le = d < 0 ? null : BrowserManager.get().getDeck(pos, d);
        if (br != null && isLogin(le) && !com.minephone.client.web.Web.loggingIn()) {
            int[] lb = loginRect(preview[d]);
            if (mx >= lb[0] && mx < lb[0] + lb[2] && my >= lb[1] && my < lb[1] + lb[3]) {
                com.minephone.client.web.Web.login(br.getURL());
                return true;
            }
        }
        if (br != null) {
            br.sendMouseRelease(bx(d, mx), by(d, my), button);
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        int d = deckAt(mx, my);
        WebBrowser br = d < 0 ? null : browser(d);
        if (br != null) br.sendMouseMove(bx(d, mx), by(d, my));
        super.mouseMoved(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (getFocused() != null && isDragging() && super.mouseDragged(mx, my, button, dx, dy)) return true;
        int d = deckAt(mx, my);
        WebBrowser br = d < 0 ? null : browser(d);
        BrowserManager.Entry le = d < 0 ? null : BrowserManager.get().getDeck(pos, d);
        if (br != null && isLogin(le) && !com.minephone.client.web.Web.loggingIn()) {
            int[] lb = loginRect(preview[d]);
            if (mx >= lb[0] && mx < lb[0] + lb[2] && my >= lb[1] && my < lb[1] + lb[3]) {
                com.minephone.client.web.Web.login(br.getURL());
                return true;
            }
        }
        if (br != null) {
            br.sendMouseMove(bx(d, mx), by(d, my));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int d = deckAt(mx, my);
        WebBrowser br = d < 0 ? null : browser(d);
        BrowserManager.Entry le = d < 0 ? null : BrowserManager.get().getDeck(pos, d);
        if (br != null && isLogin(le) && !com.minephone.client.web.Web.loggingIn()) {
            int[] lb = loginRect(preview[d]);
            if (mx >= lb[0] && mx < lb[0] + lb[2] && my >= lb[1] && my < lb[1] + lb[3]) {
                com.minephone.client.web.Web.login(br.getURL());
                return true;
            }
        }
        if (br != null) {
            br.sendMouseWheel(bx(d, mx), by(d, my), delta, 0);
            return true;
        }
        for (var c : children()) if (c.isMouseOver(mx, my) && c.mouseScrolled(mx, my, delta)) return true;
        return false;
    }

    private boolean typingUrl() {
        for (EditBox u : urlBox) if (u != null && u.isFocused()) return true;
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (radioMenu >= 0) {
                radioMenu = -1;
                rebuildWidgets();
            } else if (zoom >= 0) {
                zoom = -1;
                rebuildWidgets();
            } else {
                onClose();
            }
            return true;
        }
        for (int d = 0; d < ClubDeviceBlockEntity.DECKS; d++) {
            if (urlBox[d] != null && urlBox[d].isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
                load(d);
                return true;
            }
        }
        WebBrowser br = activeDeck < 0 || typingUrl() ? null : browser(activeDeck);
        if (br != null) {
            br.sendKeyPress(Numpad.key(key), Numpad.scan(key, scan), mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        WebBrowser br = activeDeck < 0 || typingUrl() ? null : browser(activeDeck);
        if (br != null) {
            br.sendKeyRelease(Numpad.key(key), Numpad.scan(key, scan), mods);
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c == 0) return false;
        WebBrowser br = activeDeck < 0 || typingUrl() ? null : browser(activeDeck);
        if (br != null) {
            br.sendKeyTyped(c, mods);
            return true;
        }
        return super.charTyped(c, mods);
    }

    @Override
    public void removed() {
        for (int d = 0; d < deckDirty.length; d++) if (deckDirty[d]) sendDeck(d);
        if (mixerDirty) sendMixer();
        ClubDeviceBlockEntity b = dj();
        if (b != null && smokeDirty) action(DjActionPacket.SMOKE_LEVEL, b.smokeLevel);
        if (b != null && uvDirty) action(DjActionPacket.UV, b.uvLevel);
        if (b != null && smokeRangeDirty) action(DjActionPacket.SMOKE_RANGE, b.smokeRange);
        for (int d = 0; d < ClubDeviceBlockEntity.DECKS; d++) {
            WebBrowser br = browser(d);
            if (br != null) br.setFocus(false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
