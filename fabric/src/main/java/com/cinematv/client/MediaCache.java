package com.cinematv.client;

import com.cinematv.CinemaTV;
import com.cinematv.network.MediaPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Côté client : liste de la médiathèque du serveur, cache local des fichiers téléchargés
 * ({@code .minecraft/cinematv_cache/}) et import de fichiers depuis l'ordinateur du joueur.
 */
public final class MediaCache {
    private static final MediaCache INSTANCE = new MediaCache();

    public static MediaCache get() {
        return INSTANCE;
    }

    public record Item(String name, long size) {}

    private volatile List<Item> list = List.of();
    public volatile String lastInfo = "";
    private final Set<String> downloading = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> progress = new ConcurrentHashMap<>();

    // Import en cours
    private Path uploadFile;
    private String uploadName;
    private long uploadSize, uploadOffset;
    private final Deque<Path> uploadQueue = new ArrayDeque<>();

    private MediaCache() {}

    public List<Item> list() {
        return list;
    }

    public void refresh() {
        ModNetwork.CHANNEL.sendToServer(MediaPacket.simple(MediaPacket.LIST_REQ, ""));
    }

    private static Path dir() throws IOException {
        Path d = Minecraft.getInstance().gameDirectory.toPath().resolve("cinematv_cache");
        Files.createDirectories(d);
        return d;
    }

    private long sizeOf(String name) {
        for (Item i : list) if (i.name.equals(name)) return i.size;
        return -1;
    }

    /** Adresse locale d'un média (file://…), ou page d'attente pendant le téléchargement. */
    /** Fichier déjà en cache (sans lancer de téléchargement), ou null. */
    public String cachedUri(String name) {
        try {
            Path f = dir().resolve(name);
            long expected = sizeOf(name);
            return Files.isRegularFile(f) && (expected < 0 || Files.size(f) == expected) ? f.toUri().toString() : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Dossier du cache local (aussi utilisé pour la page de l'OS télé). */
    public static Path cacheDir() throws IOException {
        return dir();
    }

    public String localUrl(String name) {
        try {
            Path f = dir().resolve(name);
            long expected = sizeOf(name);
            if (Files.isRegularFile(f) && (expected < 0 || Files.size(f) == expected)) return f.toUri().toString();
            if (downloading.add(name)) ModNetwork.CHANNEL.sendToServer(MediaPacket.simple(MediaPacket.DOWNLOAD_REQ, name));
        } catch (IOException e) {
            CinemaTV.LOGGER.warn("Cache média : {}", e.toString());
        }
        return "data:text/html;charset=utf-8," + URLEncoder.encode(
                "<body style='margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#000;"
                        + "color:#9ad;font:28px sans-serif'>Téléchargement de « " + name + " »…</body>", StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    /** Avancement du téléchargement (0..1) ou -1. */
    public float downloadProgress(String name) {
        Long p = progress.get(name);
        long s = sizeOf(name);
        return p == null || s <= 0 ? -1 : p / (float) s;
    }

    public void handle(MediaPacket p) {
        switch (p.op()) {
            case MediaPacket.LIST -> {
                List<Item> out = new ArrayList<>();
                for (String line : new String(p.data(), StandardCharsets.UTF_8).split("\n")) {
                    int t = line.indexOf('\t');
                    if (t <= 0) continue;
                    try {
                        out.add(new Item(line.substring(0, t), Long.parseLong(line.substring(t + 1).trim())));
                    } catch (NumberFormatException ignored) {
                    }
                }
                list = List.copyOf(out);
            }
            case MediaPacket.INFO -> {
                lastInfo = p.name();
                var pl = Minecraft.getInstance().player;
                if (pl != null) pl.displayClientMessage(Component.literal(p.name()), true);
            }
            case MediaPacket.CHUNK -> chunk(p);
            default -> {}
        }
    }

    private void chunk(MediaPacket p) {
        try {
            Path part = dir().resolve(p.name() + ".part");
            try (RandomAccessFile raf = new RandomAccessFile(part.toFile(), "rw")) {
                if (p.offset() == 0) raf.setLength(0);
                raf.seek(p.offset());
                raf.write(p.data());
            }
            long got = p.offset() + p.data().length;
            progress.put(p.name(), got);
            if (got >= p.total()) {
                Files.move(part, dir().resolve(p.name()), StandardCopyOption.REPLACE_EXISTING);
                downloading.remove(p.name());
                progress.remove(p.name());
                BrowserManager.get().reloadMedia(p.name());
            }
        } catch (IOException e) {
            CinemaTV.LOGGER.warn("Cache média : {}", e.toString());
            downloading.remove(p.name());
        }
    }

    // ------------------------------------------------------------------ import

    /** Ouvre le sélecteur de fichiers de Windows (dans un fil à part pour ne pas figer le jeu). */
    public void pickAndUpload() {
        Thread t = new Thread(() -> {
            try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
                var filters = stack.mallocPointer(com.cinematv.media.MediaStore.EXTENSIONS.length);
                for (String e : com.cinematv.media.MediaStore.EXTENSIONS) filters.put(stack.UTF8("*." + e));
                filters.flip();
                String res = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("Importer un média",
                        "", filters, "Musiques, vidéos, images", true);
                if (res == null) return;
                for (String s : res.split("\\|")) {
                    Path f = Path.of(s);
                    Minecraft.getInstance().execute(() -> uploadQueue.add(f));
                }
            } catch (Throwable e) {
                CinemaTV.LOGGER.warn("Sélecteur de fichiers : {}", e.toString());
            }
        }, "CinemaTV-FilePicker");
        t.setDaemon(true);
        t.start();
    }

    public String uploadStatus() {
        if (uploadFile == null) return uploadQueue.isEmpty() ? "" : "En attente : " + uploadQueue.size();
        return "Import de " + uploadName + " : " + (uploadSize == 0 ? 0 : uploadOffset * 100 / uploadSize) + " %"
                + (uploadQueue.isEmpty() ? "" : " (+" + uploadQueue.size() + ")");
    }

    /** Envoie quelques morceaux par tick (appelé à chaque tick client). */
    public void tick() {
        if (Minecraft.getInstance().getConnection() == null) {
            uploadFile = null;
            uploadQueue.clear();
            return;
        }
        if (uploadFile == null) {
            Path next = uploadQueue.poll();
            if (next == null) return;
            String name = com.cinematv.media.MediaStore.clean(next.getFileName().toString());
            try {
                long size = Files.size(next);
                if (name == null || size <= 0 || size > com.cinematv.media.MediaStore.MAX_FILE) {
                    say("Fichier refusé (type non pris en charge ou plus de 400 Mo) : " + next.getFileName());
                    return;
                }
                uploadFile = next;
                uploadName = name;
                uploadSize = size;
                uploadOffset = 0;
            } catch (IOException e) {
                say("Lecture impossible : " + e.getMessage());
                return;
            }
        }
        try (RandomAccessFile raf = new RandomAccessFile(uploadFile.toFile(), "r")) {
            for (int i = 0; i < 6 && uploadOffset < uploadSize; i++) {
                int len = (int) Math.min(MediaPacket.MAX_CHUNK, uploadSize - uploadOffset);
                byte[] b = new byte[len];
                raf.seek(uploadOffset);
                raf.readFully(b);
                ModNetwork.CHANNEL.sendToServer(new MediaPacket(MediaPacket.UPLOAD, uploadName, uploadOffset, uploadSize, b));
                uploadOffset += len;
            }
        } catch (IOException e) {
            say("Import interrompu : " + e.getMessage());
            uploadFile = null;
            return;
        }
        if (uploadOffset >= uploadSize) uploadFile = null;
    }

    private static void say(String s) {
        var pl = Minecraft.getInstance().player;
        if (pl != null) pl.displayClientMessage(Component.literal(s), false);
    }

    public void delete(String name) {
        ModNetwork.CHANNEL.sendToServer(MediaPacket.simple(MediaPacket.DELETE, name));
    }
}
