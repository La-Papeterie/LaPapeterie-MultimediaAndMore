package com.cinematv.client.audio;

/**
 * Autotune : détecte la hauteur de la voix (autocorrélation normalisée, toutes les 10 ms) et la recale
 * sur le demi-ton le plus proche avec un décaleur de hauteur à deux têtes de lecture (fondu croisé).
 * Force 100 = correction instantanée (effet "robot" façon T-Pain), plus bas = correction plus douce.
 */
public final class Autotune {
    private static final int W = 1024;           // fenêtre du décaleur
    private static final int N = 2048;           // historique pour l'analyse
    private static final int HOP = 480;          // analyse toutes les 10 ms
    private final float rate;
    private final float[] line = new float[4096];
    private final float[] hist = new float[N];
    private int wpos, hpos, sinceAnalysis;
    private double phase, ratio = 1, target = 1;
    private float strength;
    private double pitchRatio = 1;

    /** Décalage fixe de la voix, en demi-tons (préréglages bébé, monstre…). */
    public void setPitch(int semis) {
        pitchRatio = Math.pow(2, semis / 12.0);
    }

    public Autotune(float rate) {
        this.rate = rate;
    }

    public void setStrength(int s) {
        strength = Math.max(0, Math.min(100, s)) / 100f;
    }

    public boolean active() {
        return strength > 0 || pitchRatio != 1;
    }

    /** Traite un bloc stéréo entrelacé (la voix est mono : on corrige le mélange puis on le recopie). */
    public void process(float[] buf, int frames) {
        for (int i = 0; i < frames; i++) {
            float x = (buf[i * 2] + buf[i * 2 + 1]) * 0.5f;
            hist[hpos] = x;
            hpos = (hpos + 1) % N;
            if (++sinceAnalysis >= HOP) {
                sinceAnalysis = 0;
                analyse();
            }
            // vitesse de recalage : forte = immédiate, faible = glisse doucement
            double k = 0.002 + 0.2 * strength * strength;
            ratio += (target - ratio) * k;

            line[wpos] = x;
            double step = (1 - ratio * pitchRatio) / W;
            phase += step;
            phase -= Math.floor(phase);
            double p2 = phase + 0.5;
            p2 -= Math.floor(p2);
            float y = read(phase * W) * (float) Math.sin(Math.PI * phase)
                    + read(p2 * W) * (float) Math.sin(Math.PI * p2);
            wpos = (wpos + 1) & (line.length - 1);
            float out = y; // signal corrigé
            buf[i * 2] = out;
            buf[i * 2 + 1] = out;
        }
    }

    private float read(double delay) {
        double pos = wpos - delay - 1;
        while (pos < 0) pos += line.length;
        int i0 = (int) pos;
        float f = (float) (pos - i0);
        float a = line[i0 & (line.length - 1)], b = line[(i0 + 1) & (line.length - 1)];
        return a + (b - a) * f;
    }

    /** Hauteur de la voix -> rapport vers le demi-ton le plus proche (1 si pas de voix nette). */
    private void analyse() {
        if (strength <= 0) {
            target = 1;
            return;
        }
        int minLag = (int) (rate / 900), maxLag = (int) (rate / 75);
        int len = N - maxLag;
        double energy = 0;
        for (int i = 0; i < len; i++) {
            float v = hist[(hpos + i) % N];
            energy += v * v;
        }
        if (energy / len < 1e-5) {
            target = 1;
            return;
        }
        double best = 0;
        int bestLag = -1;
        double prev = 0, prevPrev = 0;
        for (int lag = minLag; lag <= maxLag; lag += 1) {
            double c = 0, e1 = 0, e2 = 0;
            for (int i = 0; i < len; i += 6) { // sous-échantillonné : léger pour le fil audio
                float a = hist[(hpos + i) % N], b = hist[(hpos + i + lag) % N];
                c += a * b;
                e1 += a * a;
                e2 += b * b;
            }
            double r = c / Math.sqrt(e1 * e2 + 1e-12);
            // premier pic net (évite les octaves en dessous)
            if (prev > 0.75 && prev > r && prev >= prevPrev && prev > best) {
                best = prev;
                bestLag = lag - 1;
                break;
            }
            prevPrev = prev;
            prev = r;
        }
        if (bestLag < 0) {
            target = 1;
            return;
        }
        double f = rate / bestLag;
        double note = Math.round(12 * Math.log(f / 440.0) / Math.log(2));
        double want = 440.0 * Math.pow(2, note / 12.0);
        target = Math.max(0.7, Math.min(1.4, want / f));
    }
}
