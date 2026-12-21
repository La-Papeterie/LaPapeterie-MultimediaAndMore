package com.minephone.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Field;
import java.util.Map;

/** Police lisse (Noto Sans, OFL) pour le téléphone et l'ordinateur : un Font dont toutes les polices pointent sur minephone:hd. */
public final class Hd {
    private Hd() {}

    public static final ResourceLocation ID = new ResourceLocation("multimedia", "hd2");
    private static final String[] OS = {"hd1", "hd1_5", "hd2", "hd2_5", "hd3", "hd4", "hd5", "hd6", "hd8"};
    private static final float[] OSV = {1, 1.5f, 2, 2.5f, 3, 4, 5, 6, 8};
    private static final ResourceLocation[] IDS = new ResourceLocation[OS.length];
    /** Planche choisie pour le texte en cours de dessin (selon sa taille réelle à l'écran). */
    private static ResourceLocation drawing;

    /** Taille de planche la plus proche, en pixels écran par unité de texte : à cette taille exacte aucun trait ne se perd. */
    public static float snap(float ps) {
        float best = OSV[0];
        for (float v : OSV) if (Math.abs(v - ps) < Math.abs(best - ps)) best = v;
        return best;
    }

    /** Planche dont la finesse correspond à la taille réelle du texte : net en petit comme en grand. */
    static void pick(org.joml.Matrix4f m) {
        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        double ps = Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01()) * gs; // pixels écran par unité de texte
        int best = 0;
        for (int i = 0; i < OSV.length; i++) if (OSV[i] <= ps * 1.1) best = i;
        if (IDS[best] == null) IDS[best] = new ResourceLocation("multimedia", OS[best]);
        drawing = IDS[best];
    }

    /**
     * Planche de glyphes adaptée à la taille d'interface : le texte (souvent réduit à 0,6-0,8) est affiché
     * à peu près à 1 texel par pixel. Trop fine, la planche perd des traits (« l », « i », « r ») ;
     * trop grossière, le texte devient flou.
     */
    static ResourceLocation current() {
        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        float want = (float) (gs * 0.5); // jamais plus fin que l'écran : pas de traits perdus
        int best = 0;
        for (int i = 0; i < OSV.length; i++) if (Math.abs(OSV[i] - want) < Math.abs(OSV[best] - want)) best = i;
        return new ResourceLocation("multimedia", OS[best]);
    }

    /** Gras simulé (deux passages décalés d'un pixel) = effet « dédoublé » sur une police fine : on le retire. */
    static String noBold(String t) {
        return t == null || t.indexOf('§') < 0 ? t : t.replaceAll("(?i)§l", "");
    }
    private static Font font;
    private static boolean failed;

    @SuppressWarnings("unchecked")
    public static Font font() {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientPhone.flag("hdFont")) return mc.font; // police lisse : option (Réglages › Police lisse)
        return smooth();
    }

    /** Police lisse, sans regarder le réglage du téléphone (l'ordinateur a son propre réglage). */
    @SuppressWarnings("unchecked")
    public static Font smooth() {
        Minecraft mc = Minecraft.getInstance();
        if (font != null) return font;
        if (failed) return mc.font;
        try {
            FontManager fm = null;
            for (Field f : Minecraft.class.getDeclaredFields())
                if (f.getType() == FontManager.class) {
                    f.setAccessible(true);
                    fm = (FontManager) f.get(mc);
                }
            Map<ResourceLocation, FontSet> sets = null;
            for (Field f : FontManager.class.getDeclaredFields())
                if (Map.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object o = f.get(fm);
                    if (o instanceof Map<?, ?> m && m.containsKey(ID)) sets = (Map<ResourceLocation, FontSet>) m;
                }
            if (sets == null) {
                failed = true;
                return mc.font;
            }
            final Map<ResourceLocation, FontSet> s = sets;
            setMap = s;
            font = new Font(id -> s.getOrDefault(drawing != null ? drawing : current(), s.get(ID)), false) {
                // police fine : l'ombre portée décalée d'un pixel la faisait paraître dédoublée
                @Override
                public int drawInBatch(String t, float x, float y, int c, boolean sh, org.joml.Matrix4f m, net.minecraft.client.renderer.MultiBufferSource b, Font.DisplayMode d, int bg, int l) {
                    pick(m);
                    return super.drawInBatch(noBold(t), x, y, c, false, m, b, d, bg, l);
                }

                @Override
                public int drawInBatch(String t, float x, float y, int c, boolean sh, org.joml.Matrix4f m, net.minecraft.client.renderer.MultiBufferSource b, Font.DisplayMode d, int bg, int l, boolean bidi) {
                    pick(m);
                    return super.drawInBatch(noBold(t), x, y, c, false, m, b, d, bg, l, bidi);
                }

                @Override
                public int width(String t) {
                    return super.width(noBold(t));
                }

                @Override
                public int drawInBatch(net.minecraft.network.chat.Component t, float x, float y, int c, boolean sh, org.joml.Matrix4f m, net.minecraft.client.renderer.MultiBufferSource b, Font.DisplayMode d, int bg, int l) {
                    pick(m);
                    return super.drawInBatch(t, x, y, c, false, m, b, d, bg, l);
                }

                @Override
                public int drawInBatch(net.minecraft.util.FormattedCharSequence t, float x, float y, int c, boolean sh, org.joml.Matrix4f m, net.minecraft.client.renderer.MultiBufferSource b, Font.DisplayMode d, int bg, int l) {
                    pick(m);
                    return super.drawInBatch(t, x, y, c, false, m, b, d, bg, l);
                }
            };
        } catch (Throwable t) {
            failed = true;
            return mc.font;
        }
        return font;
    }

    private static int calls;
    private static Map<ResourceLocation, FontSet> setMap;
    private static final java.util.Set<Object> smoothed = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** Les planches de glyphes de la police HD en filtrage lisse : réduite, elle ne perd plus de traits. */
    private static void smoothGlyphs() {
        try {
            for (FontSet fs : setMap.values()) {
            for (Field f : FontSet.class.getDeclaredFields()) {
                if (!java.util.List.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                for (Object o : (java.util.List<?>) f.get(fs))
                    if (o instanceof net.minecraft.client.renderer.texture.AbstractTexture t && smoothed.add(t)) t.setFilter(true, false);
            }
            }
        } catch (Throwable ignored) {}
    }

    /** Après un rechargement des ressources (F3+T) : le FontSet est recréé. */
    public static void reset() {
        font = null;
        failed = false;
    }

    private static final java.util.Set<ResourceLocation> smooth = new java.util.HashSet<>();

    /** Dessine une texture HD (fond d'écran…) remplissant la zone, recadrée au centre, avec filtrage lisse. */
    public static void cover(net.minecraft.client.gui.GuiGraphics g, ResourceLocation tex, int tw, int th, int x, int y, int w, int h) {
        if (smooth.add(tex)) Minecraft.getInstance().getTextureManager().getTexture(tex).setFilter(true, false);
        float s = Math.max(w / (float) tw, h / (float) th);
        int sw = Math.round(w / s), sh = Math.round(h / s);
        g.blit(tex, x, y, w, h, (tw - sw) / 2f, (th - sh) / 2f, sw, sh, tw, th);
    }

    public static ResourceLocation wall(String name) {
        return new ResourceLocation("multimedia", "textures/gui/wall/" + name + ".png");
    }
}
