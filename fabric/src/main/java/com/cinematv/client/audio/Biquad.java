package com.cinematv.client.audio;

/** Filtre biquadratique (formules RBJ), un état par canal. */
public final class Biquad {
    public enum Type { LOWPASS, HIGHPASS, BANDPASS, PEAK, LOWSHELF, HIGHSHELF }

    private double b0 = 1, b1, b2, a1, a2;
    private final double[] z1 = new double[2], z2 = new double[2];
    private Type type;
    private double freq, q, gainDb;
    private boolean bypass = true;

    public void set(Type type, double freq, double q, double gainDb, double sampleRate) {
        if (type == this.type && freq == this.freq && q == this.q && gainDb == this.gainDb) return;
        this.type = type;
        this.freq = freq;
        this.q = q;
        this.gainDb = gainDb;
        bypass = (type == Type.PEAK || type == Type.LOWSHELF || type == Type.HIGHSHELF) && Math.abs(gainDb) < 0.01;
        double w = 2 * Math.PI * Math.min(freq, sampleRate * 0.45) / sampleRate;
        double cs = Math.cos(w), sn = Math.sin(w), alpha = sn / (2 * q);
        double A = Math.pow(10, gainDb / 40);
        double a0;
        switch (type) {
            case LOWPASS -> { b0 = (1 - cs) / 2; b1 = 1 - cs; b2 = (1 - cs) / 2; a0 = 1 + alpha; a1 = -2 * cs; a2 = 1 - alpha; }
            case HIGHPASS -> { b0 = (1 + cs) / 2; b1 = -(1 + cs); b2 = (1 + cs) / 2; a0 = 1 + alpha; a1 = -2 * cs; a2 = 1 - alpha; }
            case BANDPASS -> { b0 = alpha; b1 = 0; b2 = -alpha; a0 = 1 + alpha; a1 = -2 * cs; a2 = 1 - alpha; }
            case PEAK -> { b0 = 1 + alpha * A; b1 = -2 * cs; b2 = 1 - alpha * A; a0 = 1 + alpha / A; a1 = -2 * cs; a2 = 1 - alpha / A; }
            case LOWSHELF -> {
                double s = 2 * Math.sqrt(A) * alpha;
                b0 = A * ((A + 1) - (A - 1) * cs + s); b1 = 2 * A * ((A - 1) - (A + 1) * cs); b2 = A * ((A + 1) - (A - 1) * cs - s);
                a0 = (A + 1) + (A - 1) * cs + s; a1 = -2 * ((A - 1) + (A + 1) * cs); a2 = (A + 1) + (A - 1) * cs - s;
            }
            default -> { // HIGHSHELF
                double s = 2 * Math.sqrt(A) * alpha;
                b0 = A * ((A + 1) + (A - 1) * cs + s); b1 = -2 * A * ((A - 1) + (A + 1) * cs); b2 = A * ((A + 1) + (A - 1) * cs - s);
                a0 = (A + 1) - (A - 1) * cs + s; a1 = 2 * ((A - 1) - (A + 1) * cs); a2 = (A + 1) - (A - 1) * cs - s;
            }
        }
        b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0;
    }

    public void setBypass(boolean b) {
        bypass = b;
        if (b) type = null; // le prochain set() recalcule les coefficients
    }

    public boolean isBypass() {
        return bypass;
    }

    /** Filtre en place un bloc stéréo entrelacé (L, R, L, R…). */
    public void process(float[] buf, int frames) {
        if (bypass) return;
        for (int c = 0; c < 2; c++) {
            double s1 = z1[c], s2 = z2[c];
            for (int i = 0; i < frames; i++) {
                int k = i * 2 + c;
                double x = buf[k];
                double y = b0 * x + s1;
                s1 = b1 * x - a1 * y + s2;
                s2 = b2 * x - a2 * y;
                buf[k] = (float) y;
            }
            z1[c] = Math.abs(s1) < 1e-20 ? 0 : s1;
            z2[c] = Math.abs(s2) < 1e-20 ? 0 : s2;
        }
    }

    /** Filtre une valeur mono (pour l'analyse). */
    public double processMono(double x) {
        double y = b0 * x + z1[0];
        z1[0] = b1 * x - a1 * y + z2[0];
        z2[0] = b2 * x - a2 * y;
        return y;
    }
}
