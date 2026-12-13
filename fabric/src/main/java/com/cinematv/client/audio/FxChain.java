package com.cinematv.client.audio;

import com.cinematv.block.SoundFx;

/**
 * Chaîne d'effets stéréo appliquée par le mixeur : égaliseur 5 bandes, filtre DJ (passe-bas / passe-haut),
 * "étouffé", écho, réverbération et gain. Une instance par source ou par enceinte (elle garde son état).
 */
public final class FxChain {
    private static final double[] EQ_F = {60, 250, 1000, 4000, 12000};
    private static final Biquad.Type[] EQ_T = {Biquad.Type.LOWSHELF, Biquad.Type.PEAK, Biquad.Type.PEAK,
            Biquad.Type.PEAK, Biquad.Type.HIGHSHELF};

    private final float sampleRate;
    private final Biquad[] eq = new Biquad[5];
    private final Biquad filter = new Biquad(), muffle = new Biquad(), muffle2 = new Biquad();
    private final Echo echo;
    private final Reverb reverb;
    private final Autotune autotune;
    private float gain = 1, gainTarget = 1;

    public FxChain(float sampleRate) {
        this.sampleRate = sampleRate;
        for (int i = 0; i < 5; i++) eq[i] = new Biquad();
        echo = new Echo(sampleRate);
        reverb = new Reverb(sampleRate);
        autotune = new Autotune(sampleRate);
    }

    public void configure(SoundFx fx) {
        for (int i = 0; i < 5; i++) eq[i].set(EQ_T[i], EQ_F[i], 0.9, fx.eq[i], sampleRate);
        if (fx.filter < -2) {
            // passe-bas : de 20 kHz (0) à 200 Hz (-100), courbe exponentielle
            double f = 20000 * Math.pow(200.0 / 20000, -fx.filter / 100.0);
            filter.set(Biquad.Type.LOWPASS, f, 0.9, 0, sampleRate);
        } else if (fx.filter > 2) {
            double f = 20 * Math.pow(6000.0 / 20, fx.filter / 100.0);
            filter.set(Biquad.Type.HIGHPASS, f, 0.9, 0, sampleRate);
        } else {
            filter.setBypass(true);
        }
        if (fx.muffle > 0) {
            // son "derrière un mur" : passe-bas raide (2 étages) qui descend jusqu'à ~250 Hz
            double f = 12000 * Math.pow(250.0 / 12000, fx.muffle / 100.0);
            muffle.set(Biquad.Type.LOWPASS, f, 0.7, 0, sampleRate);
            muffle2.set(Biquad.Type.LOWPASS, f, 0.7, 0, sampleRate);
        } else {
            muffle.setBypass(true);
            muffle2.setBypass(true);
        }
        echo.configure(fx.echo / 100f, fx.echoMs);
        reverb.configure(fx.reverb / 100f);
        autotune.setStrength(fx.autotune);
        autotune.setPitch(fx.pitch);
        gainTarget = fx.gain / 100f;
    }

    /** Traite un bloc stéréo entrelacé en place. */
    public void process(float[] buf, int frames) {
        if (autotune.active()) autotune.process(buf, frames); // avant les autres effets
        for (Biquad b : eq) b.process(buf, frames);
        filter.process(buf, frames);
        muffle.process(buf, frames);
        muffle2.process(buf, frames);
        echo.process(buf, frames);
        reverb.process(buf, frames);
        if (gain != gainTarget || gain != 1f) {
            float step = (gainTarget - gain) / frames;
            for (int i = 0; i < frames; i++) {
                gain += step;
                buf[i * 2] *= gain;
                buf[i * 2 + 1] *= gain;
            }
            gain = gainTarget;
        }
    }

    // ------------------------------------------------------------------ écho (délai stéréo avec retour)

    static final class Echo {
        private final float[] line;
        private int pos, delay;
        private float amount;

        Echo(float sr) {
            line = new float[(int) (sr * 1.05f) * 2];
        }

        void configure(float amount, int ms) {
            this.amount = amount;
            delay = Math.min(line.length / 2 - 1, Math.max(1, (int) (ms / 1000f * (line.length / 2.0f / 1.05f))));
        }

        void process(float[] buf, int frames) {
            if (amount <= 0.001f) return;
            int len = line.length / 2;
            float fb = amount * 0.6f;
            for (int i = 0; i < frames; i++) {
                int read = (pos - delay + len) % len;
                for (int c = 0; c < 2; c++) {
                    float d = line[read * 2 + c];
                    float x = buf[i * 2 + c];
                    line[pos * 2 + c] = x + d * fb;
                    buf[i * 2 + c] = x + d * amount * 0.7f;
                }
                pos = (pos + 1) % len;
            }
        }
    }

    // ------------------------------------------------------------------ réverbération (Freeverb allégé)

    static final class Reverb {
        private static final int[] COMBS = {1116, 1188, 1277, 1356};
        private static final int[] APS = {556, 441};
        private final float[][][] comb = new float[2][4][];
        private final int[][] combPos = new int[2][4];
        private final float[][] combStore = new float[2][4];
        private final float[][][] ap = new float[2][2][];
        private final int[][] apPos = new int[2][2];
        private float amount;

        Reverb(float sr) {
            float k = sr / 44100f;
            for (int c = 0; c < 2; c++) {
                int spread = c == 0 ? 0 : 23;
                for (int i = 0; i < 4; i++) comb[c][i] = new float[(int) ((COMBS[i] + spread) * k)];
                for (int i = 0; i < 2; i++) ap[c][i] = new float[(int) ((APS[i] + spread) * k)];
            }
        }

        void configure(float amount) {
            this.amount = amount;
        }

        void process(float[] buf, int frames) {
            if (amount <= 0.001f) return;
            float feedback = 0.80f, damp = 0.25f, wet = amount * 0.45f;
            for (int i = 0; i < frames; i++) {
                float in = (buf[i * 2] + buf[i * 2 + 1]) * 0.015f;
                for (int c = 0; c < 2; c++) {
                    float out = 0;
                    for (int j = 0; j < 4; j++) {
                        float[] b = comb[c][j];
                        int p = combPos[c][j];
                        float y = b[p];
                        combStore[c][j] = y * (1 - damp) + combStore[c][j] * damp;
                        b[p] = in + combStore[c][j] * feedback;
                        combPos[c][j] = (p + 1) % b.length;
                        out += y;
                    }
                    for (int j = 0; j < 2; j++) {
                        float[] b = ap[c][j];
                        int p = apPos[c][j];
                        float bo = b[p];
                        b[p] = out + bo * 0.5f;
                        out = bo - out;
                        apPos[c][j] = (p + 1) % b.length;
                    }
                    buf[i * 2 + c] += out * wet;
                }
            }
        }
    }
}
