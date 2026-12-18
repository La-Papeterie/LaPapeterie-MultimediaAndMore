package com.minephone.client.web;

import com.minephone.MinePhone;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Remplace MCEF : on lance le navigateur Chromium installé (Chrome, Edge, Brave, Opera, Vivaldi, Chromium…) sur le PC du joueur, sans fenêtre (headless),
 * et on le pilote par le protocole DevTools. Le moteur reste donc celui du navigateur du joueur, toujours à jour.
 */
public final class Web {
    private static volatile Process process;
    private static volatile int port;
    private static volatile boolean failed;
    private static final List<Consumer<String>> CONSOLE = new CopyOnWriteArrayList<>();
    static final HttpClient HTTP = HttpClient.newHttpClient();

    private Web() {}

    /** Prêt à créer des pages ? Lance le navigateur la première fois (en arrière-plan). */
    public static boolean isInitialized() {
        if (port > 0 && process != null && process.isAlive()) return true;
        if (failed && System.currentTimeMillis() - failedAt > 60_000) failed = false; // nouvel essai (navigateur installé entre-temps)
        if (!failed && (process == null || !process.isAlive())) start(); // après une connexion : la fenêtre est fermée
        return false;
    }

    /** Message de console (console.log) de n'importe quelle page : les scripts du téléphone s'en servent pour répondre. */
    public static void onConsole(Consumer<String> c) {
        CONSOLE.add(c);
    }

    static void console(String msg) {
        for (var c : CONSOLE) {
            try {
                c.accept(msg);
            } catch (Throwable t) {
                MinePhone.LOGGER.debug("console web", t);
            }
        }
    }

    public static WebBrowser createBrowser(String url, boolean transparent, int w, int h) {
        if (!isInitialized()) throw new IllegalStateException("navigateur pas encore prêt");
        return new WebBrowser(port, url, w, h);
    }

    /** Onglet dans un espace à lui (stockage, cookies), retrouvé d'une partie à l'autre grâce à {@code profile}. */
    public static WebBrowser createBrowser(String url, int w, int h, String profile) {
        if (!isInitialized()) throw new IllegalStateException("navigateur pas encore prêt");
        return new WebBrowser(port, url, w, h, profile);
    }

    /**
     * Connexion à un compte (Google…) : ces sites refusent un navigateur piloté. On ferme le navigateur caché
     * et on ouvre une vraie fenêtre sur le même profil ; le joueur s'y connecte lui-même, et en la fermant,
     * le téléphone repart avec la session ouverte.
     */
    public static synchronized void login(String url) {
        String exe = findBrowser();
        if (exe == null) return;
        // Le navigateur caché doit être complètement fermé, sinon le navigateur lui passe la page (même profil) au lieu d'ouvrir une fenêtre
        if (process != null) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            try {
                process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
                Thread.sleep(500);
            } catch (InterruptedException ignored) {}
        }
        port = 0;
        failed = false;
        try {
            process = new ProcessBuilder(exe, "--user-data-dir=" + dir(), "--no-first-run", "--no-default-browser-check", "--new-window", url)
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (Exception e) {
            MinePhone.LOGGER.warn("MinePhone : fenêtre de connexion impossible", e);
        }
    }

    /** Fenêtre de connexion encore ouverte ? (le navigateur caché attend qu'elle soit fermée) */
    public static boolean loggingIn() {
        return port == 0 && process != null && process.isAlive();
    }

    private static Path dir() {
        return Path.of(System.getProperty("user.home"), ".minephone", "web");
    }

    /**
     * Un navigateur caché resté ouvert (jeu planté ou tué) garde le profil verrouillé : le nouveau refuse alors de démarrer.
     * On ferme ceux qui tournent encore sur notre profil.
     */
    private static void killLeftovers() {
        String mark = dir().toString();
        ProcessHandle.allProcesses().filter(p -> p.info().commandLine().map(c -> c.contains(mark) && c.contains("--headless")).orElse(false))
                .forEach(ProcessHandle::destroyForcibly);
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            // Windows ne donne pas la ligne de commande des autres processus à Java : on demande à PowerShell
            try {
                new ProcessBuilder("powershell", "-NoProfile", "-Command",
                        "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*--headless*' -and $_.CommandLine -like '*" + mark.replace("'", "''") + "*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }")
                        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception ignored) {}
        }
    }

    private static volatile long failedAt;

    private static synchronized void start() {
        if (process != null && process.isAlive() || failed) return;
        var list = candidates();
        if (list.isEmpty()) {
            fail();
            MinePhone.LOGGER.warn("MinePhone : aucun navigateur Chromium trouvé (Chrome, Edge, Brave, Opera, Vivaldi, Chromium), Internet indisponible. "
                    + "Indique son chemin dans config/multimedia_navigateur.txt");
            return;
        }
        killLeftovers();
        port = 0;
        launch(list, 0);
    }

    private static void fail() {
        failed = true;
        failedAt = System.currentTimeMillis();
    }

    /** Lance le navigateur numéro idx ; s'il ne démarre pas, essaie le suivant. */
    private static void launch(List<String> list, int idx) {
        String exe = list.get(idx);
        try {
            Path dir = dir();
            Files.createDirectories(dir);
            Path portFile = dir.resolve("DevToolsActivePort");
            Files.deleteIfExists(portFile);
            Process pr = new ProcessBuilder(exe, "--headless=new", "--remote-debugging-port=0", "--remote-allow-origins=*",
                    "--user-data-dir=" + dir, "--autoplay-policy=no-user-gesture-required", "--no-first-run",
                    "--no-default-browser-check", "--disable-features=Translate,MediaRouter", "--hide-scrollbars", "--disable-gpu", "--disable-gpu-compositing", "--disable-features=UseSkiaRenderer", "about:blank")
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            process = pr;
            Runtime.getRuntime().addShutdownHook(new Thread(pr::destroy));
            Thread t = new Thread(() -> {
                // Le navigateur écrit son port dans ce fichier quand il est prêt
                for (int i = 0; i < 150 && port == 0 && pr.isAlive(); i++) {
                    try {
                        Thread.sleep(100);
                        if (Files.exists(portFile)) {
                            String first = Files.readAllLines(portFile, StandardCharsets.UTF_8).get(0).trim();
                            String ver = HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + first + "/json/version")).build(),
                                    HttpResponse.BodyHandlers.ofString()).body();
                            try { String v = com.google.gson.JsonParser.parseString(ver).getAsJsonObject().get("Browser").getAsString(); int s = v.indexOf('/'); chromeFull = s >= 0 ? v.substring(s + 1) : v; } catch (Exception ignored2) {}
                            port = Integer.parseInt(first);
                        }
                    } catch (Exception ignored) {}
                }
                if (port == 0) {
                    pr.destroyForcibly();
                    MinePhone.LOGGER.warn("MinePhone : le navigateur {} n'a pas démarré", exe);
                    if (idx + 1 < list.size()) launch(list, idx + 1);
                    else fail();
                } else {
                    chosen = exe;
                    MinePhone.LOGGER.info("MinePhone : navigateur {} prêt (port {})", exe, port);
                }
            }, "MinePhone-Web");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            MinePhone.LOGGER.warn("MinePhone : lancement du navigateur {} impossible", exe, e);
            if (idx + 1 < list.size()) launch(list, idx + 1);
            else fail();
        }
    }

    /** Version réelle du navigateur lancé (ex. 159.0.8154.108), lue par DevTools. */
    static volatile String chromeFull = "143.0.0.0";

    static String chromeMajor() {
        int d = chromeFull.indexOf('.');
        return d > 0 ? chromeFull.substring(0, d) : "143";
    }

    private static final String[] DESKTOP_SITES = {"netflix.com", "music.youtube.com", "spotify.com", "deezer.com", "twitch.tv",
            "soundcloud.com", "primevideo.com", "disneyplus.com", "tidal.com", "music.apple.com"};

    /**
     * Sites qui refusent l'UA mobile ou « HeadlessChrome » : on s'y présente en Chrome de PC.
     * Liste complétée par config/multimedia_sites_bureau.txt (un domaine par ligne).
     */
    static boolean wantsDesktop(String url) {
        if (url == null) return false;
        for (String s : DESKTOP_SITES) if (url.contains(s)) return true;
        try {
            Path cfg = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("multimedia_sites_bureau.txt");
            if (Files.exists(cfg)) {
                for (String line : Files.readAllLines(cfg, StandardCharsets.UTF_8)) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#") && url.contains(line)) return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** Navigateur qui a démarré (utilisé aussi pour la fenêtre de connexion). */
    private static volatile String chosen;

    private static String findBrowser() {
        if (chosen != null) return chosen;
        var l = candidates();
        return l.isEmpty() ? null : l.get(0);
    }

    /**
     * Navigateurs Chromium installés, dans l'ordre d'essai : chemin choisi par le joueur
     * (fichier config/multimedia_navigateur.txt, ou variable MULTIMEDIA_BROWSER), puis Chrome, Edge, Brave, Opera, Vivaldi, Chromium
     * (dossiers habituels, puis registre Windows « App Paths »).
     */
    static List<String> candidates() {
        var out = new java.util.LinkedHashSet<String>();
        String custom = System.getenv("MULTIMEDIA_BROWSER");
        try {
            Path cfg = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("multimedia_navigateur.txt");
            if (Files.exists(cfg)) {
                for (String line : Files.readAllLines(cfg, StandardCharsets.UTF_8)) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) { custom = line; break; }
                }
            }
        } catch (Throwable ignored) {}
        if (custom != null && !custom.isBlank()) {
            String c = custom.trim().replace("\"", "");
            if (new File(c).canExecute()) out.add(c);
            else MinePhone.LOGGER.warn("MinePhone : navigateur choisi introuvable : {}", c);
        }
        String la = System.getenv("LOCALAPPDATA"), pf = System.getenv("ProgramFiles"), pf86 = System.getenv("ProgramFiles(x86)");
        String[] win = {
                "Google\\Chrome\\Application\\chrome.exe", "Microsoft\\Edge\\Application\\msedge.exe",
                "BraveSoftware\\Brave-Browser\\Application\\brave.exe", "Vivaldi\\Application\\vivaldi.exe",
                "Chromium\\Application\\chrome.exe", "Opera\\opera.exe", "Opera GX\\opera.exe", "Opera\\launcher.exe", "Opera GX\\launcher.exe"};
        for (String rel : win) {
            for (String root : new String[]{pf, pf86, la, la == null ? null : la + "\\Programs"}) {
                if (root == null) continue;
                File f = new File(root + "\\" + rel);
                if (f.canExecute()) out.add(f.getPath());
            }
        }
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            for (String exe : new String[]{"chrome.exe", "msedge.exe", "brave.exe", "vivaldi.exe", "opera.exe", "chromium.exe"}) {
                for (String hive : new String[]{"HKCU", "HKLM"}) {
                    String p = regAppPath(hive, exe);
                    if (p != null && new File(p).canExecute()) out.add(p);
                }
            }
        }
        for (String s : new String[]{
                "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
                "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser",
                "/Applications/Vivaldi.app/Contents/MacOS/Vivaldi", "/Applications/Opera.app/Contents/MacOS/Opera",
                "/Applications/Chromium.app/Contents/MacOS/Chromium",
                "/usr/bin/google-chrome", "/usr/bin/google-chrome-stable", "/usr/bin/microsoft-edge", "/usr/bin/brave-browser",
                "/usr/bin/vivaldi", "/usr/bin/opera", "/usr/bin/chromium", "/usr/bin/chromium-browser", "/snap/bin/chromium"}) {
            if (new File(s).canExecute()) out.add(s);
        }
        return new java.util.ArrayList<>(out);
    }

    /** Chemin d'un programme dans le registre Windows (HKxx\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\<exe>). */
    private static String regAppPath(String hive, String exe) {
        try {
            Process p = new ProcessBuilder("reg", "query",
                    hive + "\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\App Paths\\" + exe, "/ve").redirectErrorStream(true).start();
            String o = new String(p.getInputStream().readAllBytes(), java.nio.charset.Charset.defaultCharset());
            p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            for (String line : o.split("\\R")) {
                int i = line.indexOf("REG_SZ");
                if (i >= 0) return line.substring(i + 6).trim().replace("\"", "");
            }
        } catch (Exception ignored) {}
        return null;
    }
}
