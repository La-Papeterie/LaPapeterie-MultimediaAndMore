package com.minephone.client;

import com.minephone.MinePhone;
import com.minephone.network.Net;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Photos (JPEG) téléchargées depuis le serveur et transformées en textures. */
public final class PhotoCache {
    public record Photo(ResourceLocation tex, int w, int h) {}

    private static final Map<Long, Photo> CACHE = new HashMap<>();
    private static final Set<Long> ASKED = new HashSet<>();

    /** La photo si elle est prête, sinon null (et la demande part au serveur). */
    public static Photo get(long pid) {
        if (pid <= 0) return null;
        return thumb(pid);
    }

    /** Photo, ou miniature d'une vidéo (sans la lire). */
    public static Photo thumb(long pid) {
        if (pid <= 0) return null;
        Photo p = CACHE.get(pid);
        if (p == null && ASKED.add(pid)) {
            CompoundTag t = new CompoundTag();
            t.putString("a", "photo_get");
            t.putLong("pid", pid);
            Net.toServer(t);
        }
        return p;
    }

    private static final Map<Long, Photo> GRAY = new HashMap<>();

    /** Version noir et blanc d'une photo (tirage N&B), faite une fois depuis la photo en couleur. */
    public static Photo gray(long pid) {
        Photo g = GRAY.get(pid);
        if (g != null) return g;
        Photo p = thumb(pid);
        if (p == null || !(Minecraft.getInstance().getTextureManager().getTexture(p.tex()) instanceof DynamicTexture dt) || dt.getPixels() == null) return p;
        NativeImage src = dt.getPixels(), ni = new NativeImage(src.getWidth(), src.getHeight(), false);
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++) {
                int c = src.getPixelRGBA(x, y), r = c & 255, gr = c >> 8 & 255, b = c >> 16 & 255;
                int l = (r * 77 + gr * 150 + b * 29) >> 8;
                ni.setPixelRGBA(x, y, 0xFF000000 | l << 16 | l << 8 | l);
            }
        var rl = new net.minecraft.resources.ResourceLocation(com.minephone.MinePhone.MODID, "photo_gray/" + pid);
        Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(ni));
        g = new Photo(rl, p.w(), p.h());
        GRAY.put(pid, g);
        return g;
    }

    /** Photo d'une impression : en couleur ou en noir et blanc selon le tirage. */
    public static Photo print(CompoundTag printTag) {
        long pid = printTag.getLong("pid");
        return printTag.getBoolean("bw") ? gray(pid) : get(pid);
    }

    /** JPEG vers image Minecraft, ou null si illisible. */
    public static NativeImage decode(byte[] jpeg) throws java.io.IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpeg));
        if (img == null) return null;
        NativeImage ni = new NativeImage(img.getWidth(), img.getHeight(), false);
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) {
                int argb = img.getRGB(x, y);
                int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                ni.setPixelRGBA(x, y, 0xFF000000 | (b << 16) | (g << 8) | r);
            }
        return ni;
    }

    static void receive(long pid, byte[] jpeg) {
        if (jpeg.length == 0) return;
        try {
            NativeImage ni = decode(jpeg);
            if (ni == null) return;
            ResourceLocation rl = new ResourceLocation(MinePhone.MODID, "photo/" + pid);
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(ni));
            CACHE.put(pid, new Photo(rl, ni.getWidth(), ni.getHeight()));
        } catch (Exception e) {
            MinePhone.LOGGER.warn("Photo illisible {}", pid);
        }
    }

    /** Convertit une capture en JPEG assez petit pour un paquet (≤ 28 Ko). */
    public static byte[] encode(NativeImage shot, int maxW) {
        return encode(shot, maxW, 0, shot.getWidth());
    }

    /** Encode la bande [cx, cx + cw[ de l'image. */
    public static byte[] encode(NativeImage shot, int maxW, int cx, int cw) {
        int ox = Math.max(0, Math.min(cx, shot.getWidth() - 1));
        int w = Math.max(1, Math.min(cw, shot.getWidth() - ox)), h = shot.getHeight();
        double s = Math.min(1.0, maxW / (double) w);
        int tw = Math.max(1, (int) (w * s)), th = Math.max(1, (int) (h * s));
        BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < th; y++)
            for (int x = 0; x < tw; x++) {
                // Moyenne d'un petit bloc pour un rendu propre.
                int x0 = (int) (x / s), y0 = (int) (y / s), x1 = Math.min(w, (int) ((x + 1) / s)), y1 = Math.min(h, (int) ((y + 1) / s));
                long r = 0, g = 0, b = 0, n = 0;
                for (int yy = y0; yy < Math.max(y0 + 1, y1); yy += 2)
                    for (int xx = x0; xx < Math.max(x0 + 1, x1); xx += 2) {
                        int c = shot.getPixelRGBA(ox + Math.min(xx, w - 1), Math.min(yy, h - 1));
                        r += c & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += (c >> 16) & 0xFF;
                        n++;
                    }
                out.setRGB(x, y, (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
            }
        float q = 0.85f;
        byte[] bytes = null;
        for (int i = 0; i < 8; i++) {
            bytes = jpeg(out, q);
            if (bytes.length <= 28000) break;
            q -= 0.1f;
            if (q < 0.15f) {
                // Encore trop gros : on réduit l'image.
                BufferedImage half = new BufferedImage(tw / 2, th / 2, BufferedImage.TYPE_INT_RGB);
                half.getGraphics().drawImage(out.getScaledInstance(tw / 2, th / 2, java.awt.Image.SCALE_SMOOTH), 0, 0, null);
                out = half;
                tw /= 2;
                th /= 2;
                q = 0.7f;
            }
        }
        return bytes;
    }

    private static byte[] jpeg(BufferedImage img, float quality) {
        try {
            ImageWriter wr = ImageIO.getImageWritersByFormatName("jpeg").next();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            wr.setOutput(new MemoryCacheImageOutputStream(bos));
            ImageWriteParam p = wr.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            wr.write(null, new IIOImage(img, null, null), p);
            wr.dispose();
            return bos.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private PhotoCache() {}
}
