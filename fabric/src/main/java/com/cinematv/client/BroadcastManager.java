package com.cinematv.client;

import com.cinematv.CinemaTV;
import com.cinematv.client.audio.Adpcm;
import com.cinematv.client.audio.AudioEngine;
import com.cinematv.network.BroadcastChunkPacket;
import com.cinematv.network.ModNetwork;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Diffusion partagée de l'IMAGE (le son passe par {@link BrowserManager} et {@link AudioEngine}) :
 * le joueur qui contrôle une source capture l'image de son navigateur, la compresse en JPEG et l'envoie ;
 * les autres l'affichent telle quelle. Seules les sources visibles par tous sont diffusées en image :
 * le SmartScreen et la platine VIDÉO (C) de la table DJ (les platines A/B ne servent qu'au son).
 */
public final class BroadcastManager {
    private static final BroadcastManager INSTANCE = new BroadcastManager();

    public static BroadcastManager get() { return INSTANCE; }

    private static final int OUT_W = 854, OUT_H = 480;
    private static final long FRAME_MS = 66;           // ~15 images/s
    private static final int MAX_CHUNK = 30 * 1024;
    private static final float JPEG_QUALITY = 0.78f;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CinemaTV-Broadcast");
        t.setDaemon(true);
        return t;
    });
    /** Images en cours d'encodage : on saute une capture si l'encodeur est en retard. */
    private final AtomicInteger encoding = new AtomicInteger();

    private long lastCapture;
    private int streamId;
    private ByteBuffer readback;
    private int readbackCap;
    /** Copies des images lues (réutilisées pour éviter de saturer la mémoire). */
    private final java.util.concurrent.ConcurrentLinkedQueue<byte[]> pool = new java.util.concurrent.ConcurrentLinkedQueue<>();

    private static final class Feed {
        final ResourceLocation id;
        DynamicTexture texture;
        int streamId = -1, received;
        byte[][] chunks;
        long lastFrame;

        Feed(ResourceLocation id) {
            this.id = id;
        }
    }

    private final Map<BrowserManager.Key, Feed> feeds = new ConcurrentHashMap<>();
    private int feedCounter;
    private final float[] audioBuf = new float[2048 * 2];

    private BroadcastManager() {}

    // ================================================================= capture (contrôleur)

    /** Appelé sur le fil de rendu : capture l'image des sources contrôlées par ce joueur. */
    public void captureTick() {
        long now = System.currentTimeMillis();
        if (now - lastCapture < FRAME_MS || encoding.get() > 1) return;
        lastCapture = now;
        for (Map.Entry<BrowserManager.Key, BrowserManager.Entry> me : BrowserManager.get().localEntries()) {
            int slot = me.getKey().slot();
            boolean shown = slot == BrowserManager.SLOT_SCREEN || slot == BrowserManager.SLOT_VIDEO;
            if (!shown && BrowserManager.resolve(me.getKey()) instanceof com.cinematv.block.ClubDeviceBlockEntity.DeckHost d) {
                shown = d.booth().screenDeck == d.index; // platine A/B envoyée sur les Screens
            }
            if (shown) capture(me.getKey(), me.getValue());
        }
    }

    private void capture(BrowserManager.Key key, BrowserManager.Entry e) {
        int tex = e.browser.getRenderer().getTextureID();
        int w = e.resW, h = e.resH;
        if (tex <= 0 || w <= 0 || h <= 0) return;
        int need = w * h * 4;
        if (readback == null || readbackCap < need) {
            if (readback != null) MemoryUtil.memFree(readback);
            readback = MemoryUtil.memAlloc(need);
            readbackCap = need;
        }
        readback.clear();
        int prev = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readback);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prev);
        // Copie brute (rapide) sur le fil de rendu ; la réduction et la compression se font en arrière-plan
        byte[] raw = pool.poll();
        if (raw == null || raw.length < need) raw = new byte[need];
        readback.get(0, raw, 0, need);
        final byte[] frame = raw;
        int id = streamId++;
        encoding.incrementAndGet();
        worker.submit(() -> {
            try {
                encodeAndSend(key, downscale(frame, w, h), id);
            } finally {
                pool.offer(frame);
                encoding.decrementAndGet();
            }
        });
    }

    /**
     * Réduction à la taille d'envoi en moyennant les pixels (pas d'effet "pixelisé"). Les lignes sont gardées
     * dans l'ordre de la texture : le récepteur la dessine exactement comme le contrôleur.
     */
    private static int[] downscale(byte[] src, int w, int h) {
        int[] out = new int[OUT_W * OUT_H];
        for (int y = 0; y < OUT_H; y++) {
            int sy0 = (int) ((long) y * h / OUT_H), sy1 = Math.max(sy0 + 1, (int) ((long) (y + 1) * h / OUT_H));
            int stepY = Math.max(1, (sy1 - sy0) / 2);
            for (int x = 0; x < OUT_W; x++) {
                int sx0 = (int) ((long) x * w / OUT_W), sx1 = Math.max(sx0 + 1, (int) ((long) (x + 1) * w / OUT_W));
                int stepX = Math.max(1, (sx1 - sx0) / 2);
                int r = 0, g = 0, b = 0, n = 0;
                for (int sy = sy0; sy < sy1; sy += stepY) {
                    for (int sx = sx0; sx < sx1; sx += stepX) {
                        int o = (sy * w + sx) * 4;
                        r += src[o] & 0xFF;
                        g += src[o + 1] & 0xFF;
                        b += src[o + 2] & 0xFF;
                        n++;
                    }
                }
                out[y * OUT_W + x] = (r / n) << 16 | (g / n) << 8 | (b / n);
            }
        }
        return out;
    }

    private void encodeAndSend(BrowserManager.Key key, int[] pixels, int id) {
        try {
            BufferedImage img = new BufferedImage(OUT_W, OUT_H, BufferedImage.TYPE_INT_RGB);
            img.setRGB(0, 0, OUT_W, OUT_H, pixels, 0, OUT_W);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(baos)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(img, null, null), param);
            }
            writer.dispose();
            byte[] data = baos.toByteArray();
            int chunks = (data.length + MAX_CHUNK - 1) / MAX_CHUNK;
            for (int i = 0; i < chunks; i++) {
                int from = i * MAX_CHUNK, to = Math.min(from + MAX_CHUNK, data.length);
                ModNetwork.CHANNEL.sendToServer(new BroadcastChunkPacket(key.pos(), key.slot(), (byte) 0, id, i, chunks,
                        java.util.Arrays.copyOfRange(data, from, to)));
            }
        } catch (Throwable t) {
            CinemaTV.LOGGER.warn("Diffusion : échec d'encodage {}", t.toString());
        }
    }

    // ================================================================= réception (autres joueurs)

    public void receive(BroadcastChunkPacket p) {
        BrowserManager.Key key = new BrowserManager.Key(p.pos().immutable(), p.slot());
        if (p.kind() == 1) {
            int frames = Adpcm.decode(p.data(), audioBuf);
            if (frames > 0) AudioEngine.get().push(key, java.util.Arrays.copyOf(audioBuf, frames * 2), frames, false);
            return;
        }
        Feed feed = feeds.computeIfAbsent(key, k -> new Feed(new ResourceLocation(CinemaTV.MODID, "broadcast/" + feedCounter++)));
        if (p.streamId() != feed.streamId) {
            if (p.streamId() < feed.streamId && feed.streamId - p.streamId() < 1000) return; // image trop ancienne
            feed.streamId = p.streamId();
            feed.chunks = new byte[Math.max(1, p.chunkCount())][];
            feed.received = 0;
        }
        if (feed.chunks == null || p.chunkIdx() >= feed.chunks.length || feed.chunks[p.chunkIdx()] != null) return;
        feed.chunks[p.chunkIdx()] = p.data();
        if (++feed.received < feed.chunks.length) return;
        int total = 0;
        for (byte[] c : feed.chunks) total += c.length;
        byte[] jpeg = new byte[total];
        int off = 0;
        for (byte[] c : feed.chunks) {
            System.arraycopy(c, 0, jpeg, off, c.length);
            off += c.length;
        }
        feed.chunks = null;
        feed.lastFrame = System.currentTimeMillis();
        worker.submit(() -> decode(feed, jpeg));
    }

    private void decode(Feed feed, byte[] jpeg) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpeg));
            if (img == null) return;
            int w = img.getWidth(), h = img.getHeight();
            int[] px = img.getRGB(0, 0, w, h, null, 0, w);
            NativeImage ni = new NativeImage(NativeImage.Format.RGBA, w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int rgb = px[y * w + x];
                    ni.setPixelRGBA(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF));
                }
            }
            Minecraft.getInstance().execute(() -> upload(feed, ni));
        } catch (Throwable t) {
            CinemaTV.LOGGER.warn("Diffusion : échec de décodage {}", t.toString());
        }
    }

    private void upload(Feed feed, NativeImage ni) {
        if (feed.texture == null || feed.texture.getPixels() == null
                || feed.texture.getPixels().getWidth() != ni.getWidth() || feed.texture.getPixels().getHeight() != ni.getHeight()) {
            if (feed.texture != null) Minecraft.getInstance().getTextureManager().release(feed.id);
            feed.texture = new DynamicTexture(ni);
            Minecraft.getInstance().getTextureManager().register(feed.id, feed.texture);
        } else {
            feed.texture.setPixels(ni);
            feed.texture.upload();
        }
    }

    /** Image reçue pour une source (null : rien reçu depuis plus de 5 s). */
    public ResourceLocation getTexture(BlockPos pos, int slot) {
        Feed f = feeds.get(new BrowserManager.Key(pos, slot));
        if (f == null || f.texture == null || System.currentTimeMillis() - f.lastFrame > 5000) return null;
        return f.id;
    }

    /** Nettoyage des flux qui ne reçoivent plus rien. */
    public void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BrowserManager.Key, Feed>> it = feeds.entrySet().iterator();
        while (it.hasNext()) {
            Feed f = it.next().getValue();
            if (now - f.lastFrame > 15000) {
                if (f.texture != null) Minecraft.getInstance().getTextureManager().release(f.id);
                it.remove();
            }
        }
    }

    public void clear() {
        feeds.values().forEach(f -> {
            if (f.texture != null) Minecraft.getInstance().getTextureManager().release(f.id);
        });
        feeds.clear();
        AudioEngine.get().stopAll();
    }
}
