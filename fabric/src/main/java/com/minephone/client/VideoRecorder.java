package com.minephone.client;

import com.minephone.MinePhone;
import com.minephone.network.Net;
import com.minephone.video.Mp4Writer;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.nbt.CompoundTag;

import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Enregistrement vidéo réel : l'image du monde (sans l'interface) est capturée 20 fois par seconde et encodée en
 * H.264 dans un fichier MP4, avec le son entendu (micro, voix des joueurs proches via Simple Voice Chat).
 * Le fichier est ensuite envoyé au serveur par morceaux.
 */
public final class VideoRecorder {
    public static final int FPS = 20, WIDTH = 640;
    private static final int CHUNK = 30000, CHUNKS_PER_TICK = 10;

    private static volatile boolean recording;
    private static long startNanos;
    private static int captured;
    private static Mp4Writer writer;
    private static File file;
    private static Thread encoder;
    private static BlockingQueue<Object[]> queue;
    private static volatile byte[] thumb;
    private static int outW, outH, cropX, cropW;

    // Son : mélange 48 kHz mono, positionné selon l'heure d'arrivée
    private static float[] mix = new float[0];
    private static int mixLen;
    private static final Map<Object, Long> NEXT = new HashMap<>();
    private static volatile boolean javaMic;
    private static Thread micThread;

    private VideoRecorder() {}

    public static boolean recording() {
        return recording;
    }

    public static long elapsedMs() {
        return recording ? (System.nanoTime() - startNanos) / 1_000_000 : 0;
    }

    static File dir() {
        File d = new File(Minecraft.getInstance().gameDirectory, "minephone/videos");
        d.mkdirs();
        return d;
    }

    public static boolean start() {
        var mc = Minecraft.getInstance();
        int sw = mc.getMainRenderTarget().width, sh = mc.getMainRenderTarget().height;
        if (CameraMode.portrait) {
            int[] b = CameraMode.portraitBand(sw, sh);
            cropX = b[0];
            cropW = b[1];
            outH = WIDTH;
            outW = Math.max(16, Math.round(WIDTH * cropW / (float) sh / 16f) * 16);
        } else {
            cropX = 0;
            cropW = sw;
            outW = WIDTH;
            outH = Math.max(16, Math.round(WIDTH * sh / (float) sw / 16f) * 16);
        }
        file = new File(dir(), "rec_" + System.currentTimeMillis() + ".mp4");
        try {
            writer = new Mp4Writer(file, outW, outH, FPS);
        } catch (Exception e) {
            MinePhone.LOGGER.error("Vidéo impossible", e);
            return false;
        }
        synchronized (VideoRecorder.class) {
            mix = new float[Mp4Writer.RATE * 10];
            mixLen = 0;
            NEXT.clear();
        }
        thumb = null;
        captured = 0;
        queue = new ArrayBlockingQueue<>(40);
        startNanos = System.nanoTime();
        recording = true;
        encoder = new Thread(VideoRecorder::encodeLoop, "MinePhone-VideoEncoder");
        encoder.setDaemon(true);
        encoder.start();
        cinemaTap(true);
        // Sans Simple Voice Chat : micro direct
        javaMic = !com.minephone.Plat.loaded("voicechat");
        if (javaMic) {
            micThread = new Thread(VideoRecorder::micLoop, "MinePhone-VideoMic");
            micThread.setDaemon(true);
            micThread.start();
        }
        return true;
    }

    /** Appelé juste avant le dessin de l'interface : l'image du monde seule. */
    public static void capture() {
        if (!recording) return;
        long el = System.nanoTime() - startNanos;
        int due = (int) (el * FPS / 1_000_000_000L) + 1;
        if (captured >= due) return;
        int repeat = due - captured;
        captured = due;
        NativeImage shot = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget());
        if (!queue.offer(new Object[]{shot, repeat})) {
            shot.close();
            captured -= repeat; // l'encodeur est en retard : ces images seront répétées à la prochaine capture
        }
    }

    private static void encodeLoop() {
        int[] px = new int[outW * outH];
        while (true) {
            Object[] it;
            try {
                it = queue.take();
            } catch (InterruptedException e) {
                return;
            }
            if (it.length == 0) return; // fin
            NativeImage shot = (NativeImage) it[0];
            try {
                if (thumb == null) thumb = PhotoCache.encode(shot, 320, cropX, cropW);
                scale(shot, px);
            } finally {
                shot.close();
            }
            try {
                for (int i = 0; i < (int) it[1]; i++) writer.addFrame(px);
            } catch (Exception e) {
                MinePhone.LOGGER.error("Encodage vidéo", e);
            }
        }
    }

    /** Réduit la capture à outW × outH (moyenne 2 × 2 par point pour adoucir). */
    private static void scale(NativeImage src, int[] dst) {
        int sw = src.getWidth(), sh = src.getHeight();
        int cx = Math.min(cropX, sw - 2), cw = Math.min(cropW, sw - cx);
        for (int y = 0; y < outH; y++) {
            int sy = Math.min(sh - 2, y * sh / outH);
            for (int x = 0; x < outW; x++) {
                int sx = Math.min(sw - 2, cx + x * cw / outW);
                int r = 0, g = 0, b = 0;
                for (int k = 0; k < 4; k++) {
                    int c = src.getPixelRGBA(sx + (k & 1), sy + (k >> 1)); // ABGR
                    r += c & 0xFF;
                    g += c >> 8 & 0xFF;
                    b += c >> 16 & 0xFF;
                }
                dst[y * outW + x] = 0xFF000000 | (r >> 2) << 16 | (g >> 2) << 8 | (b >> 2);
            }
        }
    }

    // ------------------------------------------------------------ son

    /** Ajoute un morceau de son (48 kHz mono) arrivé maintenant, venant de {@code src}. */
    public static void sound(Object src, short[] pcm, float gain) {
        if (!recording || pcm == null || gain <= 0.001f) return;
        long now = (System.nanoTime() - startNanos) * Mp4Writer.RATE / 1_000_000_000L;
        synchronized (VideoRecorder.class) {
            long pos = now - pcm.length;
            Long exp = NEXT.get(src);
            if (exp != null && Math.abs(exp - pos) < Mp4Writer.RATE / 5) pos = exp;
            if (pos < 0) pos = 0;
            int end = (int) pos + pcm.length;
            if (end > mix.length) mix = Arrays.copyOf(mix, Math.max(end, mix.length * 2));
            for (int i = 0; i < pcm.length; i++) mix[(int) pos + i] += pcm[i] * gain;
            mixLen = Math.max(mixLen, end);
            NEXT.put(src, (long) end);
        }
    }

    private static void micLoop() {
        javax.sound.sampled.AudioFormat f = new javax.sound.sampled.AudioFormat(Mp4Writer.RATE, 16, 1, true, false);
        javax.sound.sampled.TargetDataLine line;
        try {
            line = javax.sound.sampled.AudioSystem.getTargetDataLine(f);
            line.open(f, 960 * 2 * 8);
            line.start();
        } catch (Exception e) {
            return;
        }
        byte[] buf = new byte[1920];
        short[] pcm = new short[960];
        while (recording) {
            int n = 0;
            while (n < buf.length && recording) n += line.read(buf, n, buf.length - n);
            if (n < buf.length) break;
            for (int i = 0; i < 960; i++) pcm[i] = (short) ((buf[i * 2] & 0xFF) | (buf[i * 2 + 1] << 8));
            sound("mic", pcm, 1f);
        }
        line.stop();
        line.close();
    }

    // ------------------------------------------------------------ fin + envoi

    /** Musique de CinemaTV (enceintes, tables DJ, écrans) ajoutée à la vidéo, si le mod est présent. */
    private static void cinemaTap(boolean on) {
        try {
            var f = Class.forName("com.cinematv.client.audio.AudioEngine").getField("TAP");
            java.util.function.Consumer<short[]> c = pcm -> sound("multimedia", pcm, 1f);
            f.set(null, on ? c : null);
        } catch (Throwable ignored) {}
    }

    public static void stop(CompoundTag ctx, Runnable after) {
        if (!recording) return;
        recording = false;
        cinemaTap(false);
        Thread enc = encoder;
        BlockingQueue<Object[]> q = queue;
        Mp4Writer w = writer;
        File f = file;
        new Thread(() -> {
            try {
                q.put(new Object[0]);
                enc.join(60_000);
                int samples = (int) ((long) w.frames() * Mp4Writer.RATE / FPS);
                short[] pcm = new short[samples];
                synchronized (VideoRecorder.class) {
                    for (int i = 0; i < Math.min(samples, mixLen); i++)
                        pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(mix[i])));
                    mix = new float[0];
                }
                w.finish(pcm);
                float secs = w.frames() / (float) FPS;
                Minecraft.getInstance().execute(() -> {
                    Upload.begin(f, secs, thumb, ctx);
                    if (after != null) after.run();
                });
            } catch (Exception e) {
                MinePhone.LOGGER.error("Vidéo non terminée", e);
            }
        }, "MinePhone-VideoFinish").start();
    }

    /** Envoi du fichier au serveur, quelques morceaux par tick. */
    static final class Upload {
        static final Deque<Upload> QUEUE = new ArrayDeque<>();
        final long uid = new Random().nextLong();
        final File f;
        final float secs;
        final byte[] thumb;
        final CompoundTag ctx;
        byte[] data;
        int off;
        boolean accepted, asked;

        Upload(File f, float secs, byte[] thumb, CompoundTag ctx) {
            this.f = f;
            this.secs = secs;
            this.thumb = thumb;
            this.ctx = ctx;
        }

        static void begin(File f, float secs, byte[] thumb, CompoundTag ctx) {
            QUEUE.add(new Upload(f, secs, thumb, ctx));
        }

        static void ack(CompoundTag t) {
            Upload u = QUEUE.peek();
            if (u == null || u.uid != t.getLong("uid")) return;
            if (t.getBoolean("ok")) u.accepted = true;
            else {
                QUEUE.poll();
                f(u).delete();
            }
        }

        private static File f(Upload u) {
            return u.f;
        }

        static void tick() {
            Upload u = QUEUE.peek();
            if (u == null) return;
            try {
                if (u.data == null) u.data = Files.readAllBytes(u.f.toPath());
            } catch (Exception e) {
                QUEUE.poll();
                return;
            }
            if (!u.asked) {
                u.asked = true;
                CompoundTag t = ClientPhone.action("vid_begin");
                t.putLong("uid", u.uid);
                t.putLong("size", u.data.length);
                t.putLong("apps", ClientStorage.appsBytes());
                Net.toServer(t);
                return;
            }
            if (!u.accepted) return;
            for (int i = 0; i < CHUNKS_PER_TICK && u.off < u.data.length; i++) {
                int n = Math.min(CHUNK, u.data.length - u.off);
                CompoundTag t = new CompoundTag();
                t.putString("a", "vid_chunk");
                t.putLong("uid", u.uid);
                t.putInt("off", u.off);
                t.putByteArray("data", Arrays.copyOfRange(u.data, u.off, u.off + n));
                Net.toServer(t);
                u.off += n;
            }
            if (u.off >= u.data.length) {
                QUEUE.poll();
                CompoundTag t = ClientPhone.action("vid_end");
                t.putLong("uid", u.uid);
                t.putFloat("dur", u.secs);
                if (u.thumb != null && u.thumb.length < 30000) t.putByteArray("thumb", u.thumb);
                t.put("ctx", u.ctx);
                Net.toServer(t);
                ClientPhone.notify("camera", "Appareil photo", String.format("Vidéo enregistrée (%d s, %s)", Math.round(u.secs), ClientStorage.format(u.data.length)));
                u.f.delete();
            }
        }

        /** Progression de l'envoi en cours (0..1), ou -1. */
        static float progress() {
            Upload u = QUEUE.peek();
            return u == null || u.data == null ? -1 : u.off / (float) Math.max(1, u.data.length);
        }
    }

    public static void tick() {
        Upload.tick();
    }

    public static void ack(CompoundTag t) {
        Upload.ack(t);
    }

    public static float uploadProgress() {
        return Upload.progress();
    }
}
