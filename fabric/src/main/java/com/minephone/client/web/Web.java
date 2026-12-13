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
 * Remplace MCEF : on lance le Edge ou le Chrome installé sur le PC du joueur, sans fenêtre (headless),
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

    /**
     * Connexion à un compte (Google…) : ces sites refusent un navigateur piloté. On ferme le navigateur caché
     * et on ouvre une vraie fenêtre sur le même profil ; le joueur s'y connecte lui-même, et en la fermant,
     * le téléphone repart avec la session ouverte.
     */
    public static synchronized void login(String url) {
        String exe = findBrowser();
        if (exe == null) return;
        // Le navigateur caché doit être complètement fermé, sinon Edge lui passe la page (même profil) au lieu d'ouvrir une fenêtre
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

    private static synchronized void start() {
        if (process != null && process.isAlive() || failed) return;
        String exe = findBrowser();
        if (exe == null) {
            failed = true;
            MinePhone.LOGGER.warn("MinePhone : ni Edge ni Chrome trouvé, Internet indisponible");
            return;
        }
        killLeftovers();
        try {
            Path dir = dir();
            Files.createDirectories(dir);
            Path portFile = dir.resolve("DevToolsActivePort");
            Files.deleteIfExists(portFile);
            process = new ProcessBuilder(exe, "--headless=new", "--remote-debugging-port=0", "--remote-allow-origins=*",
                    "--user-data-dir=" + dir, "--autoplay-policy=no-user-gesture-required", "--no-first-run",
                    "--no-default-browser-check", "--disable-features=Translate,MediaRouter", "--hide-scrollbars", "--disable-gpu", "--disable-gpu-compositing", "--disable-features=UseSkiaRenderer", "about:blank")
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> process.destroy()));
            Thread t = new Thread(() -> {
                // Le navigateur écrit son port dans ce fichier quand il est prêt
                for (int i = 0; i < 150 && port == 0; i++) {
                    try {
                        Thread.sleep(100);
                        if (Files.exists(portFile)) {
                            String first = Files.readAllLines(portFile, StandardCharsets.UTF_8).get(0).trim();
                            HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + first + "/json/version")).build(),
                                    HttpResponse.BodyHandlers.discarding());
                            port = Integer.parseInt(first);
                        }
                    } catch (Exception ignored) {}
                }
                if (port == 0) {
                    failed = true;
                    MinePhone.LOGGER.warn("MinePhone : le navigateur {} n'a pas démarré", exe);
                } else MinePhone.LOGGER.info("MinePhone : navigateur {} prêt (port {})", exe, port);
            }, "MinePhone-Web");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            failed = true;
            MinePhone.LOGGER.warn("MinePhone : lancement du navigateur impossible", e);
        }
    }

    private static String findBrowser() {
        String la = System.getenv("LOCALAPPDATA"), pf = System.getenv("ProgramFiles"), pf86 = System.getenv("ProgramFiles(x86)");
        String[] c = {
                pf86 + "\\Microsoft\\Edge\\Application\\msedge.exe", pf + "\\Microsoft\\Edge\\Application\\msedge.exe",
                pf + "\\Google\\Chrome\\Application\\chrome.exe", pf86 + "\\Google\\Chrome\\Application\\chrome.exe",
                la + "\\Google\\Chrome\\Application\\chrome.exe",
                "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
                "/usr/bin/google-chrome", "/usr/bin/google-chrome-stable", "/usr/bin/microsoft-edge", "/usr/bin/chromium",
                "/usr/bin/chromium-browser", "/snap/bin/chromium"};
        for (String s : c) if (s != null && !s.startsWith("null") && new File(s).canExecute()) return s;
        return null;
    }
}
