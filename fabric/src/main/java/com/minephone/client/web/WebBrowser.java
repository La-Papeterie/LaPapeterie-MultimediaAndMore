package com.minephone.client.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minephone.MinePhone;
import com.minephone.client.MobileUa;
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
    private volatile boolean closed, closing, canBack;
    private int w, h;
    private final int port;
    private final Renderer renderer = new Renderer();
    private int buttons;

    // ------------------------------------------------------------ profil isolé (une télé = une identité YouTube)

    private final String profile;
    private volatile String contextId;
    private volatile Cdp browserLink;
    private volatile java.util.concurrent.ScheduledFuture<?> saver;
    private static final java.util.concurrent.ScheduledExecutorService TIMER = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "MinePhone-Web-Profils");
        t.setDaemon(true);
        return t;
    });

    /** Petite connexion DevTools au navigateur entier (création d'espaces isolés, cookies). */
    private static final class Cdp implements WebSocket.Listener {
        final AtomicInteger ids = new AtomicInteger();
        final Map<Integer, Consumer<JsonObject>> replies = new ConcurrentHashMap<>();
        final StringBuilder buf = new StringBuilder();
        volatile WebSocket ws;

        void send(String method, JsonObject params, Consumer<JsonObject> reply) {
            int id = ids.incrementAndGet();
            if (reply != null) replies.put(id, reply);
            JsonObject m = new JsonObject();
            m.addProperty("id", id);
            m.addProperty("method", method);
            m.add("params", params == null ? new JsonObject() : params);
            ws.sendText(m.toString(), true);
        }

        @Override
        public CompletionStage<?> onText(WebSocket s, CharSequence data, boolean last) {
            buf.append(data);
            if (last) {
                try {
                    JsonObject m = JsonParser.parseString(buf.toString()).getAsJsonObject();
                    if (m.has("id")) {
                        var r = replies.remove(m.get("id").getAsInt());
                        if (r != null) r.accept(m.has("result") ? m.getAsJsonObject("result") : new JsonObject());
                    }
                } catch (Throwable ignored) {}
                buf.setLength(0);
            }
            s.request(1);
            return null;
        }
    }

    private java.nio.file.Path profileFile() {
        return java.nio.file.Path.of(System.getProperty("user.home"), ".minephone", "web", "tv", profile.replaceAll("[^A-Za-z0-9_.-]", "_") + ".json");
    }

    private JsonObject readProfile() {
        try {
            return JsonParser.parseString(java.nio.file.Files.readString(profileFile())).getAsJsonObject();
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    /**
     * Sauve l'identité de la télé : stockage local de YouTube (association avec les téléphones) et cookies (compte).
     * L'espace isolé d'Edge s'efface à la fermeture : on le recrée à partir de ce fichier.
     */
    private void saveProfile(Runnable then) {
        Cdp b = browserLink;
        if (b == null || contextId == null) {
            if (then != null) then.run();
            return;
        }
        JsonObject data = readProfile();
        Runnable cookies = () -> b.send("Storage.getCookies", o("browserContextId", contextId), r -> {
            if (r.has("cookies")) data.add("cookies", r.get("cookies"));
            try {
                java.nio.file.Files.createDirectories(profileFile().getParent());
                java.nio.file.Files.writeString(profileFile(), data.toString());
            } catch (Exception e) {
                MinePhone.LOGGER.warn("MinePhone : profil de télé non sauvé", e);
            }
            if (then != null) then.run();
        });
        if (url != null && url.contains("youtube.com") && ws != null)
            send("Runtime.evaluate", o("expression", "JSON.stringify(Object.assign({},localStorage))", "returnByValue", true), r -> {
                try {
                    data.add("ls", JsonParser.parseString(r.getAsJsonObject("result").get("value").getAsString()));
                } catch (Exception ignored) {}
                cookies.run();
            });
        else cookies.run();
    }

    /** Remet le stockage local de YouTube avant que ses scripts ne démarrent. */
    private static String restoreJs(JsonObject ls) {
        return "(()=>{if(location.hostname!=='www.youtube.com'||sessionStorage.__mmR)return;sessionStorage.__mmR=1;const d=" + ls
                + ";for(const k in d)try{localStorage.setItem(k,d[k])}catch(e){}})()";
    }

    /** Télé : onglet dans son propre espace Edge (stockage et cookies à part), sous le nom du joueur pour YouTube. */
    WebBrowser(int port, String start, int w, int h, String profile) {
        this.port = port;
        this.w = w;
        this.h = h;
        this.url = start;
        this.profile = profile;
        if (profile == null) {
            openDefault(start);
            return;
        }
        Web.HTTP.sendAsync(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/version")).build(), HttpResponse.BodyHandlers.ofString())
                .thenCompose(r -> {
                    Cdp b = new Cdp();
                    return Web.HTTP.newWebSocketBuilder().buildAsync(URI.create(JsonParser.parseString(r.body()).getAsJsonObject()
                            .get("webSocketDebuggerUrl").getAsString()), b).thenApply(s -> {
                        b.ws = s;
                        return b;
                    });
                }).thenAccept(b -> {
                    browserLink = b;
                    JsonObject saved = readProfile();
                    b.send("Target.createBrowserContext", o("disposeOnDetach", true), ctx -> {
                        contextId = ctx.get("browserContextId").getAsString();
                        if (saved.has("cookies")) {
                            JsonObject p = new JsonObject();
                            p.add("cookies", saved.get("cookies"));
                            p.addProperty("browserContextId", contextId);
                            b.send("Storage.setCookies", p, null);
                        }
                        if (saved.has("ls")) send("Page.addScriptToEvaluateOnNewDocument", o("source", restoreJs(saved.getAsJsonObject("ls"))));
                        b.send("Target.createTarget", o("url", "about:blank", "browserContextId", contextId), t -> {
                            targetId = t.get("targetId").getAsString();
                            Web.HTTP.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + port + "/devtools/page/" + targetId), new Listener())
                                    .thenAccept(this::connected);
                            // l'adresse s'ouvre dans connected(), après l'UA
                            saver = TIMER.scheduleAtFixedRate(() -> saveProfile(null), 30, 30, java.util.concurrent.TimeUnit.SECONDS);
                        });
                    });
                }).exceptionally(t -> {
                    MinePhone.LOGGER.warn("MinePhone : espace de télé impossible à ouvrir", t);
                    return null;
                });
    }

    WebBrowser(int port, String start, int w, int h) {
        this(port, start, w, h, null);
    }

    private void openDefault(String start) {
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
                    if (device == Device.TV && tv(nu) != tv(url)) pickUa(nu);
                    boolean change = (device != Device.PHONE && wide(nu)) != desk();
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
        return device != Device.PHONE && wide(url);
    }

    /** Sites servis en grand format : Netflix (version PC) et YouTube TV (interface des télés). */
    private static boolean wide(String u) {
        return u != null && (u.contains("netflix.com") || tv(u));
    }

    private static boolean tv(String u) {
        return u != null && u.contains("youtube.com/tv");
    }

    /** Netflix : page large comme sur un PC (sinon il réclame son appli), réduite ensuite à la taille de l'écran. */
    private void metrics() {
        int vw = desk() ? Math.max(w, 1280) : w, vh = desk() ? h * vw / w : h;
        send("Emulation.setDeviceMetricsOverride", o("width", vw, "height", vh, "deviceScaleFactor", 1, "mobile", device == Device.PHONE));
    }

    private void screencast() {
        // Après un changement de taille, l'image ne repart qu'au prochain dessin de la page : on en force un
        java.util.concurrent.CompletableFuture.delayedExecutor(300, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() ->
                send("Runtime.evaluate", o("expression", "document.documentElement&&(document.documentElement.style.outline='1px solid transparent',requestAnimationFrame(()=>document.documentElement.style.outline=''))")));
        send("Page.stopScreencast", null);
        boolean eco = com.cinematv.ClientConfig.ECONOMY.get();
        // everyNthFrame=2 : 30 images/s au plus (la page en produit jusqu'à 60) ; mode économie : 15 images/s, JPEG plus léger
        send("Page.startScreencast", o("format", "jpeg", "quality", eco ? 55 : 80, "maxWidth", w, "maxHeight", h, "everyNthFrame", eco ? 4 : 2));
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
    /** YouTube n'ouvre son interface télé (youtube.com/tv) qu'à une télé connectée : on s'annonce comme telle. */
    // Format Cobalt (moteur des applis YouTube TV) : la fin « (marque, modèle, connexion) » donne le nom vu au moment du Cast.
    // Si YouTube le refuse, revenir à : "Mozilla/5.0 (SMART-TV; LINUX; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 TV Safari/537.36"
    private static final String TV = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 "
            + "Cobalt/25.lts.1 (unlike Gecko) v8/8.8.278.17-jit gles Starboard/15, LaPapeterie_TV_CinemaTV_2026/1.0 (La Papeterie, CinemaTV, Wired)";
    private String tvName = "CinemaTV";

    /** Nom de la télé tel qu'il apparaît dans le menu Cast des téléphones. */
    public void setTvName(String name) {
        String n = name == null || name.isBlank() ? "CinemaTV" : name.replaceAll("[(),;]", " ").strip();
        if (n.equals(tvName)) return;
        tvName = n;
        if (tv(url)) pickUa(url);
    }

    /** UA de Chrome (PC pour les sites qui l'exigent ou sans UA imposé, sinon celui du téléphone), à la vraie version, avec ses brands. */
    private void pickUa(String u) {
        if (device == Device.TV && tv(u)) { // interface télé de YouTube : identité de télé, au nom de l'écran
            send("Emulation.setUserAgentOverride", o("userAgent", TV.replace("CinemaTV, Wired", tvName + ", Wired"), "acceptLanguage", "fr-FR,fr"));
            return;
        }
        boolean desk = device != Device.PHONE || ua == null; // l'appareil décide : téléphone = mobile, ordinateur et télé = bureau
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
        boolean change = wide(u) != desk();
        url = u;
        pickUa(u);
        if (change) {
            metrics();
            screencast();
        }
        send("Page.navigate", o("url", u));
    }

    /** Appareil qui utilise ce navigateur : décide de l'identité (UA, métadonnées, taille de page). Par défaut : ordinateur. */
    public enum Device { PHONE, PC, TV }

    private volatile Device device = Device.PC;

    public void setDevice(Device d) {
        if (d == device) return;
        device = d;
        if (d == Device.PHONE && ua == null) ua = MobileUa.UA;
        pickUa(url);
        metrics();
    }

    public void setUserAgent(String ua) {
        this.ua = ua;
        device = Device.PHONE;
        pickUa(url);
        metrics();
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

    // ------------------------------------------------------------ compte Google d'une télé (tout reste sur ce PC)

    private static final java.util.regex.Pattern TV_CODE = java.util.regex.Pattern.compile("[A-Z0-9]{3}-[A-Z0-9]{3}-[A-Z0-9]{4}");

    /** Cette télé a un espace à elle (donc on peut y mettre ou retirer un compte). */
    public boolean hasOwnProfile() {
        return profile != null && browserLink != null && contextId != null;
    }

    /** Évalue du JavaScript dans une page et renvoie le texte du résultat ("" si échec). */
    private static String evalIn(Cdp page, String js) {
        var f = new java.util.concurrent.CompletableFuture<String>();
        page.send("Runtime.evaluate", o("expression", js, "returnByValue", true, "awaitPromise", true), r -> {
            try {
                f.complete(r.getAsJsonObject("result").get("value").getAsString());
            } catch (Exception e) {
                f.complete("");
            }
        });
        try {
            return f.get(10, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Connecte cette télé au compte Google du téléphone par la connexion « code » de YouTube (youtube.com/activate) :
     * YouTube TV n'accepte pas les cookies d'un navigateur, mais le code est validé par la session du téléphone (profil principal).
     * Tout se passe sur ce PC (un onglet caché dans le navigateur du téléphone) ; rien n'est envoyé au serveur ni aux autres joueurs.
     * Si une étape échoue, le code reste affiché pour le saisir à la main sur yt.be/activate.
     */
    public void usePhoneAccount(Consumer<String> done) {
        Cdp b = browserLink;
        if (!hasOwnProfile()) {
            done.accept("Cette télé n'a pas d'espace de compte.");
            return;
        }
        Thread t = new Thread(() -> {
            try {
                String txt = evalSelf("document.body.innerText");
                var m = TV_CODE.matcher(txt);
                if (!m.find()) {
                    loadURL("https://www.youtube.com/tv");
                    done.accept("Aucun code affiché : la télé est déjà connectée ou la page se charge, réessaie.");
                    return;
                }
                String code = m.group();
                var tid = new java.util.concurrent.CompletableFuture<String>();
                b.send("Target.createTarget", o("url", "about:blank"), r -> tid.complete(r.has("targetId") ? r.get("targetId").getAsString() : ""));
                String target = tid.get(10, java.util.concurrent.TimeUnit.SECONDS);
                Cdp page = new Cdp();
                page.ws = Web.HTTP.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + port + "/devtools/page/" + target), page).get(10, java.util.concurrent.TimeUnit.SECONDS);
                try {
                    page.send("Emulation.setUserAgentOverride", o("userAgent", DESKTOP.replace("@V@", Web.chromeMajor()), "acceptLanguage", "fr-FR,fr"), null);
                    page.send("Page.navigate", o("url", "https://www.youtube.com/activate"), null);
                    Thread.sleep(6000);
                    if (!evalIn(page, "location.host").contains("google.com")) throw new IllegalStateException("page");
                    evalIn(page, "(()=>{const i=document.querySelector('input[name=code]');if(!i)return 'non';i.focus();i.value='" + code
                            + "';i.dispatchEvent(new Event('input',{bubbles:true}));return 'ok'})()");
                    page.send("Input.dispatchKeyEvent", o("type", "keyDown", "key", "Enter", "code", "Enter", "windowsVirtualKeyCode", 13, "text", "\r"), null);
                    page.send("Input.dispatchKeyEvent", o("type", "keyUp", "key", "Enter", "code", "Enter", "windowsVirtualKeyCode", 13), null);
                    Thread.sleep(6000);
                    // Choix du compte du téléphone, puis autorisation de « YouTube on TV » (le joueur a confirmé dans le jeu)
                    evalIn(page, "(()=>{const a=document.querySelector('[data-identifier]');if(a)a.click();return ''})()");
                    Thread.sleep(5000);
                    evalIn(page, "(()=>{const b=[...document.querySelectorAll('button,[role=button]')].find(x=>/^(Autoriser|Allow|Continuer|Continue)$/i.test(x.innerText.trim()));if(b)b.click();return ''})()");
                    Thread.sleep(5000);
                } finally {
                    b.send("Target.closeTarget", o("targetId", target), null);
                }
                // La télé se connecte d'elle-même quand le code est validé : on attend que le code disparaisse
                for (int i = 0; i < 10; i++) {
                    Thread.sleep(2000);
                    if (!TV_CODE.matcher(evalSelf("document.body.innerText")).find()) {
                        saveProfile(() -> done.accept("Compte du téléphone utilisé sur cette télé."));
                        return;
                    }
                }
                done.accept("Pas terminé : sur ton téléphone ou PC, ouvre yt.be/activate et saisis le code " + code + ".");
            } catch (Exception e) {
                MinePhone.LOGGER.warn("MinePhone : connexion de la télé par code impossible : {}", e.toString());
                done.accept("Connexion automatique impossible : ouvre yt.be/activate et saisis le code affiché sur la télé.");
            }
        }, "MinePhone-Web-Compte");
        t.setDaemon(true);
        t.start();
    }

    /** Texte renvoyé par du JavaScript exécuté dans la page de cette télé ("" si échec). */
    private String evalSelf(String js) {
        var f = new java.util.concurrent.CompletableFuture<String>();
        send("Runtime.evaluate", o("expression", js, "returnByValue", true), r -> {
            try {
                f.complete(r.getAsJsonObject("result").get("value").getAsString());
            } catch (Exception e) {
                f.complete("");
            }
        });
        try {
            return f.get(10, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return "";
        }
    }


    /** Retire le compte de cette télé : supprime les cookies de son espace et de son profil sauvé. */
    public void removeAccount(Consumer<String> done) {
        Cdp b = browserLink;
        if (!hasOwnProfile()) {
            done.accept("Cette télé n'a pas d'espace de compte.");
            return;
        }
        b.send("Storage.clearCookies", o("browserContextId", contextId), r -> {
            JsonObject data = readProfile();
            data.remove("cookies");
            try {
                java.nio.file.Files.createDirectories(profileFile().getParent());
                java.nio.file.Files.writeString(profileFile(), data.toString());
            } catch (Exception e) {
                MinePhone.LOGGER.warn("MinePhone : profil de télé non sauvé", e);
            }
            loadURL("https://www.youtube.com/tv");
            done.accept("Compte retiré de cette télé.");
        });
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
        if (closed || closing) return;
        closing = true;
        if (saver != null) saver.cancel(false);
        var done = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable finish = () -> {
            if (done.getAndSet(true)) return;
            closed = true;
            if (ws != null) ws.abort();
            if (targetId != null)
                Web.HTTP.sendAsync(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/close/" + targetId)).build(),
                        HttpResponse.BodyHandlers.discarding());
            Cdp b = browserLink;
            if (b != null && b.ws != null) b.ws.abort();
        };
        // Télé : on sauve son identité avant d'effacer son espace (la fermeture du lien l'efface) ; 3 s au plus
        saveProfile(finish);
        TIMER.schedule(finish, 3, java.util.concurrent.TimeUnit.SECONDS);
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
