package com.cinematv.client.audio;

import java.util.Random;

/**
 * Sons d'ambiance du DJ (pads du sampler), synthétisés une fois puis gardés en mémoire :
 * stéréo entrelacé, 48 kHz, joués par le mixeur sur les enceintes de la table.
 */
public final class Samples {
    public static final String[] NAMES = {"KLAXON", "SIRÈNE", "LASER", "MONTÉE", "IMPACT", "BRAVO", "SCRATCH", "REWIND"};
    private static final float[][] CACHE = new float[NAMES.length][];
    private static final int R = AudioEngine.RATE;

    public static synchronized float[] get(int id) {
        if (id < 0 || id >= NAMES.length) return new float[0];
        if (CACHE[id] == null) CACHE[id] = make(id);
        return CACHE[id];
    }

    private static float[] make(int id) {
        return switch (id) {
            case 0 -> airhorn();
            case 1 -> siren();
            case 2 -> laser();
            case 3 -> riser();
            case 4 -> impact();
            case 5 -> applause();
            case 6 -> scratch();
            default -> rewind();
        };
    }

    // ------------------------------------------------------------------ outils

    private static float[] buf(double sec) {
        return new float[(int) (sec * R) * 2];
    }

    private static double saw(double ph) {
        ph -= Math.floor(ph);
        return 2 * ph - 1;
    }

    /** Enveloppe attaque / maintien / relâche (en secondes). */
    private static double env(double t, double a, double len, double r) {
        if (t < 0 || t > len) return 0;
        if (t < a) return t / a;
        if (t > len - r) return Math.max(0, (len - t) / r);
        return 1;
    }

    private static void normalize(float[] b, float peak) {
        float m = 1e-6f;
        for (float v : b) m = Math.max(m, Math.abs(v));
        float k = peak / m;
        for (int i = 0; i < b.length; i++) b[i] *= k;
    }

    // ------------------------------------------------------------------ sons

    /** Klaxon façon sound-system : "ta-ta-taaaa", dents de scie désaccordées et saturées. */
    private static float[] airhorn() {
        float[] b = buf(1.25);
        double[][] blasts = {{0, 0.13}, {0.19, 0.13}, {0.38, 0.8}};
        double[] det = {1, 1.006, 0.994, 1.5, 2.0};
        double[] amp = {1, 0.8, 0.8, 0.35, 0.25};
        double[] ph = new double[det.length];
        for (int i = 0; i < b.length / 2; i++) {
            double t = (double) i / R;
            double e = 0;
            for (double[] bl : blasts) e += env(t - bl[0], 0.012, bl[1], 0.05);
            double f = 440 * (1 - 0.03 * Math.min(1, Math.max(0, t - 0.38)));
            double v = 0;
            for (int k = 0; k < det.length; k++) {
                ph[k] += f * det[k] / R;
                v += saw(ph[k]) * amp[k];
            }
            v = Math.tanh(v * 1.8) * e;
            b[i * 2] = (float) v;
            b[i * 2 + 1] = (float) v;
        }
        normalize(b, 0.8f);
        return b;
    }

    /** Sirène dub : onde carrée balayée par un LFO. */
    private static float[] siren() {
        float[] b = buf(2.2);
        double ph = 0;
        for (int i = 0; i < b.length / 2; i++) {
            double t = (double) i / R;
            double lfo = 0.5 + 0.5 * Math.sin(2 * Math.PI * 5.5 * t);
            double f = 500 + 700 * lfo + 150 * t;
            ph += f / R;
            double sq = (ph - Math.floor(ph)) < 0.5 ? 1 : -1;
            double v = (sq * 0.6 + Math.sin(2 * Math.PI * ph) * 0.4) * env(t, 0.02, 2.2, 0.3);
            b[i * 2] = (float) v;
            b[i * 2 + 1] = (float) v;
        }
        normalize(b, 0.55f);
        return b;
    }

    /** "Piou" laser, trois fois, avec léger écho stéréo. */
    private static float[] laser() {
        float[] b = buf(1.4);
        for (int s = 0; s < 3; s++) {
            double start = s * 0.22, ph = 0;
            for (int i = (int) (start * R); i < (start + 0.35) * R && i < b.length / 2; i++) {
                double t = (double) i / R - start;
                double f = 2600 * Math.exp(-t * 9) + 120;
                ph += f / R;
                double v = Math.sin(2 * Math.PI * ph) * env(t, 0.003, 0.35, 0.15);
                b[i * 2] += (float) v;
                int j = i + (int) (0.06 * R);
                if (j < b.length / 2) b[j * 2 + 1] += (float) (v * 0.6);
                b[i * 2 + 1] += (float) (v * 0.5);
            }
        }
        normalize(b, 0.6f);
        return b;
    }

    /** Montée de bruit blanc (filtre qui s'ouvre + volume qui monte) sur 4 s. */
    private static float[] riser() {
        float[] b = buf(4.2);
        Random rnd = new Random(7);
        Biquad hp = new Biquad();
        double ph = 0;
        float[] tmp = new float[2];
        for (int i = 0; i < b.length / 2; i++) {
            double t = (double) i / R, k = Math.min(1, t / 4.0);
            if (i % 256 == 0) hp.set(Biquad.Type.BANDPASS, 300 * Math.pow(30, k), 1.2, 0, R);
            ph += (200 + 1200 * k * k) / R;
            double n = rnd.nextGaussian() * 0.4;
            tmp[0] = (float) n;
            tmp[1] = (float) n;
            hp.process(tmp, 1);
            double v = (tmp[0] * 1.5 + Math.sin(2 * Math.PI * ph) * 0.15) * k * k * env(t, 0.1, 4.2, 0.15);
            b[i * 2] = (float) v;
            b[i * 2 + 1] = (float) (v * (0.9 + 0.1 * Math.sin(t * 7)));
        }
        normalize(b, 0.6f);
        return b;
    }

    /** Impact / boom : basse qui tombe + claquement. */
    private static float[] impact() {
        float[] b = buf(2.0);
        Random rnd = new Random(3);
        double ph = 0;
        for (int i = 0; i < b.length / 2; i++) {
            double t = (double) i / R;
            double f = 45 + 110 * Math.exp(-t * 6);
            ph += f / R;
            double v = Math.tanh(Math.sin(2 * Math.PI * ph) * 1.6) * Math.exp(-t * 1.8);
            v += rnd.nextGaussian() * 0.5 * Math.exp(-t * 60);
            b[i * 2] = (float) v;
            b[i * 2 + 1] = (float) v;
        }
        normalize(b, 0.9f);
        return b;
    }

    /** Applaudissements / foule : des centaines de claquements courts filtrés. */
    private static float[] applause() {
        float[] b = buf(3.0);
        Random rnd = new Random(11);
        for (int c = 0; c < 900; c++) {
            double start = rnd.nextDouble() * 2.7;
            double dens = env(start, 0.4, 3.0, 1.2);
            if (rnd.nextDouble() > dens) continue;
            double pan = rnd.nextDouble();
            double decay = 250 + rnd.nextDouble() * 300;
            for (int k = 0; k < 0.04 * R; k++) {
                int i = (int) (start * R) + k;
                if (i >= b.length / 2) break;
                double v = rnd.nextGaussian() * Math.exp(-k / (double) R * decay) * 0.3;
                b[i * 2] += (float) (v * (1 - pan));
                b[i * 2 + 1] += (float) (v * pan);
            }
        }
        Biquad bp = new Biquad();
        bp.set(Biquad.Type.BANDPASS, 1800, 0.6, 0, R);
        bp.process(b, b.length / 2);
        normalize(b, 0.6f);
        return b;
    }

    /** Scratch : son tonal qui accélère / ralentit (va-et-vient du disque). */
    private static float[] scratch() {
        float[] b = buf(1.1);
        Random rnd = new Random(5);
        double ph = 0;
        for (int i = 0; i < b.length / 2; i++) {
            double t = (double) i / R;
            double speed = Math.sin(2 * Math.PI * 4.5 * t);           // avant / arrière
            double f = 220 + 900 * Math.abs(speed);
            ph += f / R;
            double v = (saw(ph) * 0.6 + rnd.nextGaussian() * 0.25) * Math.abs(speed) * env(t, 0.01, 1.1, 0.1);
            b[i * 2] = (float) v;
            b[i * 2 + 1] = (float) v;
        }
        Biquad lp = new Biquad();
        lp.set(Biquad.Type.LOWPASS, 3500, 0.8, 0, R);
        lp.process(b, b.length / 2);
        normalize(b, 0.6f);
        return b;
    }

    /** Rembobinage : bande qui repart en arrière en accélérant puis s'arrête. */
    private static float[] rewind() {
        float[] b = buf(1.6);
        Random rnd = new Random(9);
        double ph = 0;
        for (int i = 0; i < b.length / 2; i++) {
            double t = (double) i / R;
            double sp = t < 1.2 ? Math.min(1, t * 2.5) : Math.max(0, 1 - (t - 1.2) / 0.4);
            ph += (150 + 1600 * sp) / R;
            double warble = Math.sin(2 * Math.PI * (8 + 20 * sp) * t);
            double v = (Math.sin(2 * Math.PI * ph + warble) * 0.5 + rnd.nextGaussian() * 0.2 * sp) * sp;
            b[i * 2] = (float) v;
            b[i * 2 + 1] = (float) (v * 0.95);
        }
        normalize(b, 0.6f);
        return b;
    }

    private Samples() {}
}
