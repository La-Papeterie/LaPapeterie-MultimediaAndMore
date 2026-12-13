package com.cinematv.client.audio;

/**
 * Compression IMA-ADPCM (4 bits par échantillon, soit 4x moins de données que du 16 bits),
 * pour envoyer le son de la diffusion sur le réseau du jeu. Un état par canal, réinitialisé à
 * chaque bloc (chaque bloc se décode seul, même si un paquet précédent a été perdu).
 */
public final class Adpcm {
    private static final int[] STEPS = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
            50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408,
            449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499,
            2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635,
            13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};
    private static final int[] INDEX = {-1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};

    /**
     * Encode un bloc stéréo entrelacé (flottants -1..1). Format : [pred L(2), idx L(1), pred R(2), idx R(1)]
     * puis les échantillons, 4 bits chacun, gauche puis droite par octet.
     */
    public static byte[] encode(float[] pcm, int frames) {
        byte[] out = new byte[6 + frames];
        int[] pred = new int[2], idx = new int[2];
        for (int c = 0; c < 2; c++) {
            pred[c] = toShort(pcm[c]);
            out[c * 3] = (byte) (pred[c] & 0xFF);
            out[c * 3 + 1] = (byte) (pred[c] >> 8);
            out[c * 3 + 2] = (byte) idx[c];
        }
        for (int i = 0; i < frames; i++) {
            int nl = encodeOne(toShort(pcm[i * 2]), pred, idx, 0);
            int nr = encodeOne(toShort(pcm[i * 2 + 1]), pred, idx, 1);
            out[6 + i] = (byte) (nl | (nr << 4));
        }
        return out;
    }

    /** Décode un bloc ; renvoie le nombre d'images (frames) écrites dans {@code out} (stéréo entrelacé). */
    public static int decode(byte[] data, float[] out) {
        if (data.length < 6) return 0;
        int frames = Math.min(data.length - 6, out.length / 2);
        int[] pred = new int[2], idx = new int[2];
        for (int c = 0; c < 2; c++) {
            pred[c] = (short) ((data[c * 3] & 0xFF) | (data[c * 3 + 1] << 8));
            idx[c] = data[c * 3 + 2];
        }
        for (int i = 0; i < frames; i++) {
            int b = data[6 + i] & 0xFF;
            out[i * 2] = decodeOne(b & 0xF, pred, idx, 0) / 32768f;
            out[i * 2 + 1] = decodeOne(b >> 4, pred, idx, 1) / 32768f;
        }
        return frames;
    }

    private static int toShort(float f) {
        int v = (int) (f * 32767);
        return Math.max(-32768, Math.min(32767, v));
    }

    private static int encodeOne(int sample, int[] pred, int[] idx, int c) {
        int step = STEPS[idx[c]];
        int diff = sample - pred[c];
        int nib = 0;
        if (diff < 0) {
            nib = 8;
            diff = -diff;
        }
        int delta = step >> 3;
        if (diff >= step) { nib |= 4; diff -= step; delta += step; }
        step >>= 1;
        if (diff >= step) { nib |= 2; diff -= step; delta += step; }
        step >>= 1;
        if (diff >= step) { nib |= 1; delta += step; }
        pred[c] += (nib & 8) != 0 ? -delta : delta;
        pred[c] = Math.max(-32768, Math.min(32767, pred[c]));
        idx[c] = Math.max(0, Math.min(88, idx[c] + INDEX[nib]));
        return nib;
    }

    private static int decodeOne(int nib, int[] pred, int[] idx, int c) {
        int step = STEPS[idx[c]];
        int delta = step >> 3;
        if ((nib & 4) != 0) delta += step;
        if ((nib & 2) != 0) delta += step >> 1;
        if ((nib & 1) != 0) delta += step >> 2;
        pred[c] += (nib & 8) != 0 ? -delta : delta;
        pred[c] = Math.max(-32768, Math.min(32767, pred[c]));
        idx[c] = Math.max(0, Math.min(88, idx[c] + INDEX[nib]));
        return pred[c];
    }

    private Adpcm() {}
}
