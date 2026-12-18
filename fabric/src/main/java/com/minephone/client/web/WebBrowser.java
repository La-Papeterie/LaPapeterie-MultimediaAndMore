package com.minephone.client.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minephone.MinePhone;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.glfw.GLFW;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Un onglet du navigateur du joueur (voir {@link Web}), avec les mêmes méthodes que le navigateur MCEF d'avant :
 * l'image arrive par « screencast » (JPEG), les clics et touches partent en événements DevTools.
 */
public class WebBrowser implements Page {
    private final AtomicInteger ids = new AtomicInteger();
    private final Map<Integer, Consumer<JsonObject>> replies = new ConcurrentHashMap<>();
    private final List<String> queue = new ArrayList<>();
    private volatile WebSocket ws;
    private volatile String targetId, url;
    private volatile boolean closed, canBack;
    private int w, h;
    private final int port;
    private final Renderer renderer = new Renderer();
    private int buttons;

    WebBrowser(int port, String start, int w, int h) {
        this.port = port;
        this.w = w;
        this.h = h;
        this.url = start;
        String u = "http://127.0.0.1:" + port + "/json/new?" + URLEncoder.encode("about:blank", StandardCharsets.UTF_8); // l'adresse s'ouvre après l'UA (voir connected) : sinon YouTube Music voit « HeadlessChrome »
        Web.HTTP.sendAsync(HttpRequest.newBuilder(URI.create(u)).PUT(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString())
                .thenAccept(r -> {
                    JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
                    targetId = o.get("id").getAsString();
                    Web.HTTP.newWebSocketBuilder().buildAsync(URI.create(o.get("webSocketDebuggerUrl").getAsString()), new Listener())
                            .thenAccept(this::connected);
                }).exceptionally(t -> {
                    MinePhone.LOGGER.warn("MinePhone : onglet impossible à ouvrir", t);
                    return null;
                });
    }

    private void connected(WebSocket s) {
        if (closed) {
            s.abort();
            return;
        }
        send("Page.enable", null);
        send("Runtime.enable", null);
        // Masque les signes d'un navigateur piloté (navigator.webdriver…) avant toute page
        send("Page.addScriptToEvaluateOnNewDocument", o("source",
                "try{Object.defineProperty(navigator,'webdriver',{get:()=>false});}catch(e){}"
                        + "try{window.chrome=window.chrome||{runtime:{}};}catch(e){}"));
        pickUa(url);
        metrics();
        if (url != null && !url.isEmpty() && !url.equals("about:blank")) send("Page.navigate", o("url", url));
        synchronized (queue) {
            ws = s;
            for (String m : queue) s.sendText(m, true);
            queue.clear();
        }
        screencast();
    }

    // ------------------------------------------------------------ protocole

    private void send(String method, JsonObject params) {
        send(method, params, null);
    }

    private void send(String method, JsonObject params, Consumer<JsonObject> reply) {
        if (closed) return;
        int id = ids.incrementAndGet();
        if (reply != null) replies.put(id, reply);
        JsonObject m = new JsonObject();
        m.addProperty("id", id);
        m.addProperty("method", method);
        m.add("params", params == null ? new JsonObject() : params);
        String txt = m.toString();
        synchronized (queue) {
            if (ws == null) queue.add(txt);
            else ws.sendText(txt, true);
        }
    }

    private static JsonObject o(Object... kv) {
        JsonObject j = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) {
            Object v = kv[i + 1];
            if (v instanceof Number n) j.addProperty((String) kv[i], n);
            else if (v instanceof Boolean b) j.addProperty((String) kv[i], b);
            else j.addProperty((String) kv[i], String.valueOf(v));
        }
        return j;
    }

    private class Listener implements WebSocket.Listener {
        private final StringBuilder buf = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket s, CharSequence data, boolean last) {
            buf.append(data);
            if (last) {
                String m = buf.toString();
                buf.setLength(0);
                try {
                    handle(JsonParser.parseString(m).getAsJsonObject());
                } catch (Throwable t) {
                    MinePhone.LOGGER.debug("message DevTools", t);
                }
            }
            s.request(1);
            return null;
        }
    }

    private void handle(JsonObject m) {
        if (m.has("id")) {
            var r = replies.remove(m.get("id").getAsInt());
            if (r != null) r.accept(m.has("result") ? m.getAsJsonObject("result") : new JsonObject());
            return;
        }
        String method = m.has("method") ? m.get("method").getAsString() : "";
        JsonObject p = m.has("params") ? m.getAsJsonObject("params") : new JsonObject();
        switch (method) {
            case "Page.screencastFrame" -> {
                send("Page.screencastFrameAck", o("sessionId", p.get("sessionId").getAsInt()));
                try {
                    renderer.frame(NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(p.get("data").getAsString()))));
                } catch (Exception ignored) {}
            }
            case "Page.frameNavigated" -> {
                JsonObject f = p.getAsJsonObject("frame");
                if (!f.has("parentId")) {
                    String nu = f.get("url").getAsString();
                    if (Web.wantsDesktop(nu) != lastDeskUa) pickUa(nu);
                    boolean change = nu.contains("netflix.com") != desk();
                    url = nu;
                    if (change) {
                        pickUa(nu);
                        metrics();
                        screencast();
                    }
                    history();
                }
            }
            case "Page.navigatedWithinDocument" -> {
                url = p.get("url").getAsString();
                history();
            }
            case "Runtime.bindingCalled" -> {
                var sink = audio;
                if (sink != null && "__mmAudio".equals(p.get("name").getAsString())) {
                    String v = p.get("payload").getAsString();
                    int bar = v.indexOf('|');
                    byte[] b = Base64.getDecoder().decode(v.substring(bar + 1));
                    int frames = b.length / 4;
                    float[] data = new float[frames * 2]; // planaire : gauche puis droite, comme le faisait MCEF
                    for (int i = 0; i < frames * 2; i++) data[i] = (short) ((b[i * 2] & 0xFF) | (b[i * 2 + 1] << 8)) / 32768f;
                    sink.accept(Integer.parseInt(v.substring(0, bar)), data, frames);
                }
            }
            case "Runtime.consoleAPICalled" -> {
                JsonArray args = p.getAsJsonArray("args");
                if (args != null && !args.isEmpty() && args.get(0).getAsJsonObject().has("value"))
                    Web.console(args.get(0).getAsJsonObject().get("value").getAsString());
            }
            default -> {}
        }
    }

    private void history() {
        send("Page.getNavigationHistory", null, r -> canBack = r.has("currentIndex") && r.get("currentIndex").getAsInt() > 0);
    }

    /** Clic à l'échelle de la page (plus large que l'image sur Netflix). */
    private int sc(int v) {
        return desk() ? v * Math.max(w, 1280) / w : v;
    }

    private boolean desk() {
        return url != null && url.contains("netflix.com");
    }

    /** Netflix : page large comme sur un PC (sinon il réclame son appli), réduite ensuite à la taille de l'écran. */
    private void metrics() {
        int vw = desk() ? Math.max(w, 1280) : w, vh = desk() ? h * vw / w : h;
        send("Emulation.setDeviceMetricsOverride", o("width", vw, "height", vh, "deviceScaleFactor", 1, "mobile", false));
    }

    private void screencast() {
        // Après un changement de taille, l'image ne repart qu'au prochain dessin de la page : on en force un
        java.util.concurrent.CompletableFuture.delayedExecutor(300, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() ->
                send("Runtime.evaluate", o("expression", "document.documentElement&&(document.documentElement.style.outline='1px solid transparent',requestAnimationFrame(()=>document.documentElement.style.outline=''))")));
        send("Page.stopScreencast", null);
        send("Page.startScreencast", o("format", "jpeg", "quality", 80, "maxWidth", w, "maxHeight", h, "everyNthFrame", 1));
    }

    // ------------------------------------------------------------ mêmes méthodes que MCEF

    @Override
    public String getURL() {
        return url;
    }

    @Override
    public void executeJavaScript(String js, String u, int line) {
        send("Runtime.evaluate", o("expression", js, "userGesture", true));
    }

    /** Netflix refuse sa version mobile (« c'est mieux avec l'application ») : là, on se présente en navigateur de PC. */
    private static final String DESKTOP = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/@V@.0.0.0 Safari/537.36";
    private String ua;
    private boolean lastDeskUa;

    /** UA de Chrome (PC pour les sites qui l'exigent ou sans UA imposé, sinon celui du téléphone), à la vraie version, avec ses brands. */
    private void pickUa(String u) {
        boolean desk = ua == null || Web.wantsDesktop(u);
        lastDeskUa = Web.wantsDesktop(u);
        String major = Web.chromeMajor();
        JsonObject brands = new JsonObject();
        JsonArray list = new JsonArray();
        for (String[] b : new String[][]{{"Chromium", major}, {"Google Chrome", major}, {"Not_A Brand", "24"}}) {
            JsonObject e = new JsonObject();
            e.addProperty("brand", b[0]);
            e.addProperty("version", b[1]);
            list.add(e);
        }
        JsonObject meta = new JsonObject();
        meta.add("brands", list);
        meta.addProperty("fullVersion", Web.chromeFull);
        meta.addProperty("platform", desk ? "Windows" : "Android");
        meta.addProperty("platformVersion", desk ? "10.0.0" : "14.0.0");
        meta.addProperty("architecture", desk ? "x86" : "");
        meta.addProperty("model", desk ? "" : "Pixel 8");
        meta.addProperty("mobile", !desk);
        JsonObject p = o("userAgent", desk ? DESKTOP.replace("@V@", major) : ua.replaceAll("Chrome/\\d+", "Chrome/" + major), "acceptLanguage", "fr-FR,fr");
        p.add("userAgentMetadata", meta);
        send("Emulation.setUserAgentOverride", p);
    }

    /** Reçoit le son capturé : fréquence, échantillons planaires (gauche puis droite), nombre d'images. */
    public interface AudioSink {
        void accept(int rate, float[] planar, int frames);
    }

    private volatile AudioSink audio;

    /** Récupère le son des vidéos de la page au lieu de le laisser sortir par le navigateur (l'appelant le joue où il veut). */
    private static final String AUDIO_JS = """
            (()=>{if(window.__mmA)return;window.__mmA=1;let ctx,dest;
            const W="class P extends AudioWorkletProcessor{constructor(){super();this.b=new Float32Array(1920);this.n=0}"
            +"process(i){const x=i[0];if(x&&x.length){const L=x[0],R=x[1]||x[0];for(let k=0;k<L.length;k++){this.b[this.n*2]=L[k];this.b[this.n*2+1]=R[k];"
            +"if(++this.n==960){this.port.postMessage(this.b.slice());this.n=0}}}return true}}registerProcessor('mm-tap',P)";
            function send(f){const n=f.length/2;let s=0;for(let i=0;i<f.length;i+=16)s+=Math.abs(f[i]);if(s===0)return;
            const b=new Int16Array(n*2);for(let i=0;i<n;i++){b[i]=Math.max(-1,Math.min(1,f[i*2]))*32767;b[n+i]=Math.max(-1,Math.min(1,f[i*2+1]))*32767}
            const u=new Uint8Array(b.buffer);let t='';for(let i=0;i<u.length;i+=8192)t+=String.fromCharCode.apply(null,u.subarray(i,i+8192));
            window.__mmAudio(ctx.sampleRate+'|'+btoa(t));}
            function setup(){if(ctx)return;ctx=new AudioContext({latencyHint:'interactive'});dest=ctx.createGain();
            ctx.audioWorklet.addModule(URL.createObjectURL(new Blob([W],{type:'application/javascript'}))).then(()=>{
            const t=new AudioWorkletNode(ctx,'mm-tap',{numberOfInputs:1,numberOfOutputs:1,outputChannelCount:[2]});
            t.port.onmessage=e=>send(e.data);dest.connect(t);t.connect(ctx.destination);});}
            function hook(m){if(!m||m.__mm)return;m.__mm=1;try{setup();ctx.resume();ctx.createMediaElementSource(m).connect(dest)}catch(e){}}
            const play=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){hook(this);return play.apply(this,arguments)};
            const scan=()=>document.querySelectorAll('video,audio').forEach(hook);
            const go=()=>{scan();new MutationObserver(scan).observe(document,{childList:true,subtree:true})};document.readyState==='loading'?document.addEventListener('DOMContentLoaded',go):go();})()
            """;


    public void captureAudio(AudioSink sink) {
        audio = sink;
        renderer.delayNanos = 60_000_000L; // l'image attend le son (≈ 60 ms de tampon audio) : les deux restent calés
        send("Page.setBypassCSP", o("enabled", true)); // YouTube interdit les modules « blob: » : la capture en a besoin
        send("Runtime.addBinding", o("name", "__mmAudio"));
        send("Page.addScriptToEvaluateOnNewDocument", o("source", AUDIO_JS));
        executeJavaScript(AUDIO_JS, "", 0);
    }

    public void loadURL(String u) {
        boolean change = u != null && u.contains("netflix.com") != desk();
        url = u;
        pickUa(u);
        if (change) {
            metrics();
            screencast();
        }
        send("Page.navigate", o("url", u));
    }

    public void setUserAgent(String ua) {
        this.ua = ua;
        pickUa(url);
    }

    public void goBack() {
        executeJavaScript("history.back()", "", 0);
    }

    public void goForward() {
        executeJavaScript("history.forward()", "", 0);
    }

    public boolean canGoBack() {
        return canBack;
    }

    public void reload() {
        send("Page.reload", null);
    }

    public void setFocus(boolean f) {
        if (f) send("Emulation.setFocusEmulationEnabled", o("enabled", true));
    }

    public void resize(int nw, int nh) {
        if (nw == w && nh == h) return;
        w = nw;
        h = nh;
        metrics();
        screencast();
    }

    public void close() {
        if (closed) return;
        closed = true;
        if (ws != null) ws.abort();
        if (targetId != null)
            Web.HTTP.sendAsync(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/close/" + targetId)).build(),
                    HttpResponse.BodyHandlers.discarding());
        renderer.release();
    }

    public Renderer getRenderer() {
        return renderer;
    }

    private static String button(int b) {
        return b == 1 ? "right" : b == 2 ? "middle" : "left";
    }

    private static int mask(int b) {
        return b == 1 ? 2 : b == 2 ? 4 : 1;
    }

    public void sendMouseMove(int x, int y) {
        send("Input.dispatchMouseEvent", o("type", "mouseMoved", "x", sc(x), "y", sc(y), "buttons", buttons,
                "button", buttons == 0 ? "none" : buttons == 2 ? "right" : buttons == 4 ? "middle" : "left"));
    }

    public void sendMousePress(int x, int y, int b) {
        buttons |= mask(b);
        send("Input.dispatchMouseEvent", o("type", "mousePressed", "x", sc(x), "y", sc(y), "button", button(b), "buttons", buttons, "clickCount", 1));
    }

    public void sendMouseRelease(int x, int y, int b) {
        buttons &= ~mask(b);
        send("Input.dispatchMouseEvent", o("type", "mouseReleased", "x", sc(x), "y", sc(y), "button", button(b), "buttons", buttons, "clickCount", 1));
    }

    public void sendMouseWheel(int x, int y, double amount, int mods) {
        send("Input.dispatchMouseEvent", o("type", "mouseWheel", "x", sc(x), "y", sc(y), "deltaX", 0, "deltaY", -amount * 100));
    }

    private static int cdpMods(int glfw) {
        return ((glfw & GLFW.GLFW_MOD_ALT) != 0 ? 1 : 0) | ((glfw & GLFW.GLFW_MOD_CONTROL) != 0 ? 2 : 0)
                | ((glfw & GLFW.GLFW_MOD_SUPER) != 0 ? 4 : 0) | ((glfw & GLFW.GLFW_MOD_SHIFT) != 0 ? 8 : 0);
    }

    /** Touche GLFW vers code Windows (celui qu'attend DevTools). */
    private static int vk(int k) {
        if (k >= GLFW.GLFW_KEY_A && k <= GLFW.GLFW_KEY_Z || k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9 || k == GLFW.GLFW_KEY_SPACE) return k;
        if (k >= GLFW.GLFW_KEY_F1 && k <= GLFW.GLFW_KEY_F12) return 112 + k - GLFW.GLFW_KEY_F1;
        return switch (k) {
            case GLFW.GLFW_KEY_BACKSPACE -> 8;
            case GLFW.GLFW_KEY_TAB -> 9;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> 13;
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> 16;
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> 17;
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> 18;
            case GLFW.GLFW_KEY_ESCAPE -> 27;
            case GLFW.GLFW_KEY_PAGE_UP -> 33;
            case GLFW.GLFW_KEY_PAGE_DOWN -> 34;
            case GLFW.GLFW_KEY_END -> 35;
            case GLFW.GLFW_KEY_HOME -> 36;
            case GLFW.GLFW_KEY_LEFT -> 37;
            case GLFW.GLFW_KEY_UP -> 38;
            case GLFW.GLFW_KEY_RIGHT -> 39;
            case GLFW.GLFW_KEY_DOWN -> 40;
            case GLFW.GLFW_KEY_INSERT -> 45;
            case GLFW.GLFW_KEY_DELETE -> 46;
            default -> 0;
        };
    }

    public void sendKeyPress(int key, long scan, int mods) {
        int v = vk(key);
        if (v == 0) return;
        JsonObject p = o("type", "rawKeyDown", "windowsVirtualKeyCode", v, "modifiers", cdpMods(mods));
        if (v == 13) {
            p.addProperty("type", "keyDown");
            p.addProperty("text", "\r");
        }
        send("Input.dispatchKeyEvent", p);
    }

    public void sendKeyRelease(int key, long scan, int mods) {
        int v = vk(key);
        if (v != 0) send("Input.dispatchKeyEvent", o("type", "keyUp", "windowsVirtualKeyCode", v, "modifiers", cdpMods(mods)));
    }

    public void sendKeyTyped(char c, long mods) {
        if (c < 32 || c == 127) return;
        send("Input.dispatchKeyEvent", o("type", "char", "text", String.valueOf(c)));
    }

    // ------------------------------------------------------------ image

    /** Texture OpenGL de la page : la dernière image reçue est envoyée à la carte graphique au moment du rendu. */
    public static class Renderer {
        private record Frame(long at, NativeImage img) {}

        private final java.util.concurrent.ConcurrentLinkedDeque<Frame> queue = new java.util.concurrent.ConcurrentLinkedDeque<>();
        volatile long delayNanos;
        private DynamicTexture tex;

        /** Image déjà décodée (fil réseau) : le rendu n'a plus qu'à l'envoyer à la carte graphique. */
        void frame(NativeImage img) {
            queue.add(new Frame(System.nanoTime(), img));
            while (queue.size() > 12) { // le jeu ne suit pas : on jette les plus vieilles
                Frame f = queue.pollFirst();
                if (f != null) f.img.close();
            }
        }

        /** Dernière image dont l'heure est venue (en retard de delayNanos pour rester calée sur le son). */
        private NativeImage due() {
            long limit = System.nanoTime() - delayNanos;
            NativeImage pick = null;
            for (Frame f = queue.peekFirst(); f != null && f.at <= limit; f = queue.peekFirst()) {
                queue.pollFirst();
                if (pick != null) pick.close();
                pick = f.img;
            }
            return pick;
        }

        public int getTextureID() {
            NativeImage img = due();
            if (img != null) {
                if (tex == null) tex = new DynamicTexture(img);
                else {
                    NativeImage cur = tex.getPixels();
                    if (cur == null || cur.getWidth() != img.getWidth() || cur.getHeight() != img.getHeight()) {
                        tex.setPixels(img); // nouvelle taille : réalloue la texture
                        com.mojang.blaze3d.platform.TextureUtil.prepareImage(tex.getId(), img.getWidth(), img.getHeight());
                    } else tex.setPixels(img); // setPixels ferme l'ancienne image
                }
                tex.upload();
            }
            if (tex == null) {
                tex = new DynamicTexture(1, 1, false);
                tex.getPixels().setPixelRGBA(0, 0, 0xFFFFFFFF);
                tex.upload();
            }
            return tex.getId();
        }

        void release() {
            for (Frame f; (f = queue.pollFirst()) != null; ) f.img.close();
            var t = tex;
            tex = null;
            if (t != null) com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(t::close);
        }
    }
}
