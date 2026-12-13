package com.cinematv.media;

import com.cinematv.CinemaTV;
import com.cinematv.network.MediaPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import com.cinematv.forge.PacketDistributor;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Côté serveur : fichiers importés par les joueurs, rangés dans {@code <monde>/cinematv_media/}.
 * Seul le joueur qui joue un média (le contrôleur) le télécharge : les autres reçoivent image et son diffusés.
 */
public final class MediaStore {
    public static final long MAX_FILE = 400L * 1024 * 1024;
    public static final String[] EXTENSIONS = {"mp3", "ogg", "wav", "flac", "m4a", "aac", "opus", "webm", "mp4", "mkv", "mov",
            "png", "jpg", "jpeg", "gif", "webp", "bmp"};
    private static final int CHUNKS_PER_TICK = 6;

    private static MinecraftServer server;

    private static final class Download {
        final UUID player;
        final String name;
        final long size;
        long offset;

        Download(UUID player, String name, long size) {
            this.player = player;
            this.name = name;
            this.size = size;
        }
    }

    private static final List<Download> DOWNLOADS = new ArrayList<>();
    /** Imports en cours : joueur + nom -> octets reçus. */
    private static final Map<String, Long> UPLOADS = new HashMap<>();

    public static void setServer(MinecraftServer s) {
        server = s;
        DOWNLOADS.clear();
        UPLOADS.clear();
    }

    private static Path dir() throws IOException {
        Path d = server.getWorldPath(LevelResource.ROOT).resolve("cinematv_media");
        Files.createDirectories(d);
        return d;
    }

    /** Nom de fichier sûr (pas de chemin, caractères simples, extension autorisée) ou null. */
    public static String clean(String name) {
        if (name == null) return null;
        name = name.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).trim();
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_' || c == ' ' || c == '(' || c == ')') sb.append(c);
            else sb.append('_');
        }
        String s = sb.toString();
        if (s.length() > 120) s = s.substring(s.length() - 120);
        if (s.startsWith(".") || s.isEmpty()) return null;
        int dot = s.lastIndexOf('.');
        if (dot < 0) return null;
        String ext = s.substring(dot + 1).toLowerCase(Locale.ROOT);
        for (String e : EXTENSIONS) if (e.equals(ext)) return s;
        return null;
    }

    public static void handle(ServerPlayer player, MediaPacket p) {
        if (server == null) server = player.server;
        try {
            switch (p.op()) {
                case MediaPacket.LIST_REQ -> sendList(player);
                case MediaPacket.UPLOAD -> upload(player, p);
                case MediaPacket.DOWNLOAD_REQ -> download(player, p.name());
                case MediaPacket.DELETE -> delete(player, p.name());
                default -> {}
            }
        } catch (IOException e) {
            CinemaTV.LOGGER.warn("Médiathèque : {}", e.toString());
            info(player, "Erreur : " + e.getMessage());
        }
    }

    private static void info(ServerPlayer player, String msg) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), MediaPacket.simple(MediaPacket.INFO, msg));
    }

    private static void sendList(ServerPlayer player) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (Stream<Path> files = Files.list(dir())) {
            files.filter(Files::isRegularFile).filter(f -> !f.getFileName().toString().endsWith(".part")).sorted().forEach(f -> {
                try {
                    sb.append(f.getFileName()).append('\t').append(Files.size(f)).append('\n');
                } catch (IOException ignored) {
                }
            });
        }
        byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
        if (data.length > 60 * 1024) data = java.util.Arrays.copyOf(data, 60 * 1024);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MediaPacket(MediaPacket.LIST, "", 0, 0, data));
    }

    private static void upload(ServerPlayer player, MediaPacket p) throws IOException {
        String name = clean(p.name());
        if (name == null || p.total() <= 0 || p.total() > MAX_FILE || p.data().length > MediaPacket.MAX_CHUNK + 1024) return;
        String key = player.getUUID() + "/" + name;
        long expected = UPLOADS.getOrDefault(key, 0L);
        if (p.offset() == 0) expected = 0;
        if (p.offset() != expected) return; // morceau hors séquence : ignoré
        Path part = dir().resolve(name + ".part");
        try (RandomAccessFile raf = new RandomAccessFile(part.toFile(), "rw")) {
            if (p.offset() == 0) raf.setLength(0);
            raf.seek(p.offset());
            raf.write(p.data());
        }
        long got = p.offset() + p.data().length;
        if (got >= p.total()) {
            UPLOADS.remove(key);
            Files.move(part, dir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
            player.displayClientMessage(Component.literal("Média importé : " + name), false);
            CinemaTV.LOGGER.info("Médiathèque : {} importé par {}", name, player.getName().getString());
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) sendList(sp);
        } else {
            UPLOADS.put(key, got);
        }
    }

    private static void download(ServerPlayer player, String raw) throws IOException {
        String name = clean(raw);
        if (name == null) return;
        Path f = dir().resolve(name);
        if (!Files.isRegularFile(f)) {
            info(player, "Média introuvable : " + name);
            return;
        }
        DOWNLOADS.removeIf(d -> d.player.equals(player.getUUID()) && d.name.equals(name));
        DOWNLOADS.add(new Download(player.getUUID(), name, Files.size(f)));
    }

    private static void delete(ServerPlayer player, String raw) throws IOException {
        String name = clean(raw);
        if (name == null) return;
        Files.deleteIfExists(dir().resolve(name));
        info(player, "Média supprimé : " + name);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) sendList(sp);
    }

    /** Envoie quelques morceaux par tick à chaque joueur qui télécharge. */
    public static void tick() {
        if (server == null || DOWNLOADS.isEmpty()) return;
        Iterator<Download> it = DOWNLOADS.iterator();
        Map<UUID, Integer> sent = new HashMap<>();
        while (it.hasNext()) {
            Download d = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(d.player);
            if (p == null) {
                it.remove();
                continue;
            }
            int n = sent.getOrDefault(d.player, 0);
            try {
                Path f = dir().resolve(d.name);
                try (RandomAccessFile raf = new RandomAccessFile(f.toFile(), "r")) {
                    while (n < CHUNKS_PER_TICK && d.offset < d.size) {
                        int len = (int) Math.min(MediaPacket.MAX_CHUNK, d.size - d.offset);
                        byte[] b = new byte[len];
                        raf.seek(d.offset);
                        raf.readFully(b);
                        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                                new MediaPacket(MediaPacket.CHUNK, d.name, d.offset, d.size, b));
                        d.offset += len;
                        n++;
                    }
                }
            } catch (IOException e) {
                it.remove();
                continue;
            }
            sent.put(d.player, n);
            if (d.offset >= d.size) it.remove();
        }
    }

    private MediaStore() {}
}
