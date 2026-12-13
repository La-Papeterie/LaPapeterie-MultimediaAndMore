package com.cinematv.block;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Programme manuel d'un laser : une suite de dessins (points dans un carré -1..1, reliés dans l'ordre) joués
 * les uns après les autres, chacun pendant {@link #hold} secondes. En mode "tracé", le laser dessine la forme
 * progressivement (comme un vrai laser qui écrit), puis la garde affichée avant de passer à la suivante.
 * Mouvements communs : rotation, balayages, zoom, taille, inclinaison. Synchronisé pour tous les joueurs.
 */
public final class LaserProgram {
    public static final int MAX_POINTS = 64, MAX_SHAPES = 8;

    public static final class Shape {
        public float[] pts;
        public boolean closed;

        public Shape(float[] pts, boolean closed) {
            this.pts = pts;
            this.closed = closed;
        }

        public int count() {
            return pts.length / 2;
        }
    }

    /** Actif = le laser joue ce programme au lieu de ses motifs automatiques. */
    public boolean enabled;
    public final List<Shape> shapes = new ArrayList<>();
    /** Durée d'affichage de chaque dessin (secondes) ; tracé progressif ou non. */
    public int hold = 6;
    public boolean trace = true;
    /** Rotation de la forme (-100..100), balayages horizontal / vertical (amplitude 0..100). */
    public int rotate = 0, scanX = 0, scanY = 0, scanSpeed = 30;
    /** Zoom pulsé (0..100), taille (ouverture 5..100), inclinaison (-60..60°). */
    public int zoom = 0, size = 45, tilt = 0;
    /** Réagit à la musique (intensité) ou toujours allumé. */
    public boolean followMusic = true;
    /** Projeter la forme vers le sol (sinon droit devant, sur les murs). */
    public boolean down = true;

    /** Nombre total de points (0 = rien à dessiner). */
    public int count() {
        int n = 0;
        for (Shape s : shapes) n += s.count();
        return n;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("On", enabled);
        ListTag list = new ListTag();
        for (Shape s : shapes) {
            CompoundTag c = new CompoundTag();
            int[] q = new int[s.pts.length];
            for (int i = 0; i < q.length; i++) q[i] = Math.round(s.pts[i] * 1000);
            c.putIntArray("P", q);
            c.putBoolean("C", s.closed);
            list.add(c);
        }
        t.put("Shapes", list);
        t.putInt("Hold", hold);
        t.putBoolean("Trace", trace);
        t.putInt("Rot", rotate);
        t.putInt("SX", scanX);
        t.putInt("SY", scanY);
        t.putInt("SS", scanSpeed);
        t.putInt("Z", zoom);
        t.putInt("S", size);
        t.putInt("T", tilt);
        t.putBoolean("M", followMusic);
        t.putBoolean("D", down);
        return t;
    }

    private static float[] readPoints(int[] q) {
        int n = Math.min(q.length / 2, MAX_POINTS) * 2;
        float[] p = new float[n];
        for (int i = 0; i < n; i++) p[i] = Mth.clamp(q[i] / 1000f, -1, 1);
        return p;
    }

    public void load(CompoundTag t) {
        enabled = t.getBoolean("On");
        shapes.clear();
        if (t.contains("Shapes")) {
            ListTag list = t.getList("Shapes", Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(list.size(), MAX_SHAPES); i++) {
                CompoundTag c = list.getCompound(i);
                shapes.add(new Shape(readPoints(c.getIntArray("P")), c.getBoolean("C")));
            }
        } else if (t.contains("P")) { // ancien format : un seul dessin
            shapes.add(new Shape(readPoints(t.getIntArray("P")), t.getBoolean("C")));
        }
        hold = t.contains("Hold") ? Mth.clamp(t.getInt("Hold"), 1, 60) : 6;
        trace = !t.contains("Trace") || t.getBoolean("Trace");
        rotate = Mth.clamp(t.getInt("Rot"), -100, 100);
        scanX = Mth.clamp(t.getInt("SX"), 0, 100);
        scanY = Mth.clamp(t.getInt("SY"), 0, 100);
        scanSpeed = Mth.clamp(t.getInt("SS"), 0, 100);
        zoom = Mth.clamp(t.getInt("Z"), 0, 100);
        size = t.contains("S") ? Mth.clamp(t.getInt("S"), 5, 100) : 45;
        tilt = Mth.clamp(t.getInt("T"), -60, 60);
        followMusic = !t.contains("M") || t.getBoolean("M");
        down = !t.contains("D") || t.getBoolean("D");
    }

    public LaserProgram copy() {
        LaserProgram p = new LaserProgram();
        p.load(save());
        return p;
    }

    // ------------------------------------------------------------------ enchaînement

    /** Dessin joué à l'instant t (index dans {@link #shapes}), en ignorant les dessins vides. */
    private int shapeAt(double t) {
        List<Integer> usable = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++) if (shapes.get(i).count() > 0) usable.add(i);
        if (usable.isEmpty()) return -1;
        int k = (int) Math.floor(t / Math.max(1, hold)) % usable.size();
        return usable.get(k);
    }

    /** Part du dessin déjà tracée (0..1) à l'instant t. */
    private double drawn(double t) {
        if (!trace) return 1;
        double phase = (t % Math.max(1, hold)) / Math.max(1, hold);
        return Math.min(1, phase / 0.6); // tracé pendant 60 % du temps, puis forme complète
    }

    /** Vrai si le dessin courant est fermé et entièrement tracé (on relie alors le dernier point au premier). */
    public boolean closedAt(double t) {
        int i = shapeAt(t);
        return i >= 0 && shapes.get(i).closed && drawn(t) >= 1;
    }

    // ------------------------------------------------------------------ formes prêtes

    public static final String[] PRESETS = {"Cercle", "Étoile", "Cœur", "Triangle", "Carré", "Vague", "Fleur", "Spirale",
            "Ligne", "Croix", "Éclair", "Note"};

    public static float[] preset(int i) {
        return switch (i) {
            case 0 -> polygon(32, 0.8f, 0);
            case 1 -> star();
            case 2 -> heart();
            case 3 -> polygon(3, 0.85f, (float) (-Math.PI / 2));
            case 4 -> polygon(4, 0.85f, (float) (Math.PI / 4));
            case 5 -> wave();
            case 6 -> flower();
            case 7 -> spiral();
            case 8 -> new float[]{-0.9f, 0, 0.9f, 0};
            case 9 -> new float[]{-0.8f, -0.8f, 0.8f, 0.8f, 0, 0, 0.8f, -0.8f, -0.8f, 0.8f};
            case 10 -> new float[]{0.25f, -0.9f, -0.35f, 0.05f, 0.15f, 0.05f, -0.25f, 0.9f};
            default -> new float[]{-0.35f, 0.65f, -0.55f, 0.55f, -0.6f, 0.75f, -0.4f, 0.85f, -0.2f, 0.7f, -0.2f, -0.75f, 0.5f, -0.55f, 0.5f, -0.25f, -0.2f, -0.45f};
        };
    }

    /** Vrai si la forme prête doit être fermée (dernier point relié au premier). */
    public static boolean presetClosed(int i) {
        return i <= 4 || i == 6;
    }

    private static float[] polygon(int n, float r, float a0) {
        float[] p = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double a = a0 + Math.PI * 2 * i / n;
            p[i * 2] = (float) (Math.cos(a) * r);
            p[i * 2 + 1] = (float) (Math.sin(a) * r);
        }
        return p;
    }

    private static float[] star() {
        float[] p = new float[20];
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + Math.PI * i / 5;
            float r = i % 2 == 0 ? 0.9f : 0.38f;
            p[i * 2] = (float) (Math.cos(a) * r);
            p[i * 2 + 1] = (float) (Math.sin(a) * r);
        }
        return p;
    }

    private static float[] heart() {
        int n = 32;
        float[] p = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n;
            double x = 16 * Math.pow(Math.sin(t), 3);
            double y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t);
            p[i * 2] = (float) (x / 18);
            p[i * 2 + 1] = (float) (-y / 18);
        }
        return p;
    }

    /** Fleur à 5 pétales (courbe en rosace). */
    private static float[] flower() {
        int n = 60;
        float[] p = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n;
            double r = 0.25 + 0.65 * Math.abs(Math.cos(2.5 * t));
            p[i * 2] = (float) (Math.cos(t) * r);
            p[i * 2 + 1] = (float) (Math.sin(t) * r);
        }
        return p;
    }

    private static float[] spiral() {
        int n = 48;
        float[] p = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 6 * i / n, r = 0.9 * i / (n - 1);
            p[i * 2] = (float) (Math.cos(t) * r);
            p[i * 2 + 1] = (float) (Math.sin(t) * r);
        }
        return p;
    }

    private static float[] wave() {
        int n = 20;
        float[] p = new float[n * 2];
        for (int i = 0; i < n; i++) {
            float x = -0.9f + 1.8f * i / (n - 1);
            p[i * 2] = x;
            p[i * 2 + 1] = (float) Math.sin(x * Math.PI * 1.5) * 0.5f;
        }
        return p;
    }

    // ------------------------------------------------------------------ échantillonnage

    /**
     * Rayons du dessin courant à l'instant t (s), après rotation, zoom et balayages, répartis le long de la partie
     * déjà tracée. Résultat : angles {yaw, pitch} en radians, 2 valeurs par rayon.
     */
    public float[] sample(double t, float intensity, int rays) {
        int si = shapeAt(t);
        if (si < 0) return new float[0];
        Shape sh = shapes.get(si);
        float[] pts = sh.pts;
        int n = sh.count();
        double f = drawn(t);
        boolean closed = sh.closed;
        double rot = t * rotate / 100.0 * Math.PI * 2 * 0.6;
        double z = 1 + zoom / 100.0 * 0.5 * Math.sin(t * 2.2);
        double spread = Math.toRadians(5 + size * 0.4) * z;
        double sx = scanX / 100.0 * Math.toRadians(30) * Math.sin(t * (0.3 + scanSpeed / 25.0));
        double sy = scanY / 100.0 * Math.toRadians(20) * Math.sin(t * (0.25 + scanSpeed / 30.0) + 1.3);
        double c = Math.cos(rot), s = Math.sin(rot);
        if (n == 1) {
            float[] out = new float[2];
            out[0] = (float) (pts[0] * spread + sx);
            out[1] = (float) (pts[1] * spread + sy + Math.toRadians(tilt));
            return out;
        }
        int segs = closed && n > 2 ? n : n - 1;
        double total = 0;
        double[] len = new double[segs];
        for (int i = 0; i < segs; i++) {
            int j = (i + 1) % n;
            len[i] = Math.hypot(pts[j * 2] - pts[i * 2], pts[j * 2 + 1] - pts[i * 2 + 1]);
            total += len[i];
        }
        double upTo = total * f;
        int count = Math.max(2, (int) Math.ceil(rays * f));
        boolean full = f >= 1 && closed;
        float[] out = new float[count * 2];
        for (int r = 0; r < count; r++) {
            double d = upTo * r / (full ? count : Math.max(1, count - 1));
            int i = 0;
            while (i < segs - 1 && d > len[i]) {
                d -= len[i];
                i++;
            }
            int j = (i + 1) % n;
            double k = len[i] < 1e-6 ? 0 : Math.min(1, d / len[i]);
            double x = pts[i * 2] + (pts[j * 2] - pts[i * 2]) * k;
            double y = pts[i * 2 + 1] + (pts[j * 2 + 1] - pts[i * 2 + 1]) * k;
            double rx = x * c - y * s, ry = x * s + y * c;
            out[r * 2] = (float) (rx * spread + sx);
            out[r * 2 + 1] = (float) (-ry * spread + sy + Math.toRadians(tilt));
        }
        return out;
    }
}
