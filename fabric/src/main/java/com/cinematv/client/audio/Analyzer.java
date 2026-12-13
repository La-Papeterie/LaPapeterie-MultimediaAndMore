package com.cinematv.client.audio;

import com.cinematv.client.BrowserManager;

/**
 * Analyse du son pour les lumières (même méthode que l'ancien script de page, mais en Java, sur le son
 * réellement diffusé : identique chez tous les joueurs) :
 * basses (passe-bas 140 Hz, plage adaptative), temps (pic d'énergie des basses), voix (passe-bande ~1 kHz),
 * et détection du silence. Écrit dans un objet {@link BrowserManager.Entry} lu par les lumières.
 */
public final class Analyzer {
    private static final int BLOCK = 1024;

    private final Biquad bassLp = new Biquad(), voiceBp = new Biquad();
    public final BrowserManager.Entry state = BrowserManager.blankEntry();

    private double bassSum, voiceSum, fullSum;
    private int count;
    private double avg, peak = 1e-4, vavg, vpeak = 1e-4;
    private final double[] hist = new double[43];
    private int histN, histPos;
    private long lastBeat;
    private double lastSoundMs = -1e9;
    /** Énergie des basses : moyenne courte (~0,4 s) et longue (~15 s), pour repérer les passages calmes. */
    private double shortE, longE;
    private boolean calm, armed = true;

    public Analyzer(float sampleRate) {
        bassLp.set(Biquad.Type.LOWPASS, 140, 0.8, 0, sampleRate);
        voiceBp.set(Biquad.Type.BANDPASS, 1000, 0.6, 0, sampleRate);
    }

    /** Analyse un bloc stéréo entrelacé (son brut de la source, avant volume / enceintes). */
    public void feed(float[] buf, int frames) {
        for (int i = 0; i < frames; i++) {
            double m = (buf[i * 2] + buf[i * 2 + 1]) * 0.5;
            double b = bassLp.processMono(m), v = voiceBp.processMono(m);
            bassSum += b * b;
            voiceSum += v * v;
            fullSum += m * m;
            if (++count >= BLOCK) block();
        }
    }

    private void block() {
        long now = System.currentTimeMillis();
        double rms = Math.sqrt(bassSum / count), vrms = Math.sqrt(voiceSum / count), frms = Math.sqrt(fullSum / count);
        bassSum = voiceSum = fullSum = 0;
        count = 0;
        if (frms > 0.003) lastSoundMs = now;
        boolean active = now - lastSoundMs < 400;

        avg += (rms - avg) * 0.02;
        peak = Math.max(rms, Math.max(peak * 0.9985, Math.max(avg * 1.2, 1e-4)));
        double floor = avg * 0.7;
        double lvl = Math.min(1, Math.max(0, (rms - floor) / Math.max(peak - floor, 1e-4)));

        vavg += (vrms - vavg) * 0.02;
        vpeak = Math.max(vrms, Math.max(vpeak * 0.9985, Math.max(vavg * 1.2, 1e-4)));
        double vfloor = vavg * 0.75;
        double vl = Math.min(1, Math.max(0, (vrms - vfloor) / Math.max(vpeak - vfloor, 1e-4)));

        double e = rms * rms, mean = 0;
        for (int k = 0; k < histN; k++) mean += hist[k];
        mean = histN > 0 ? mean / histN : 0;
        BrowserManager.Entry s = state;
        if (e < mean * 1.1) armed = true; // l'énergie est retombée : prêt pour le temps suivant
        if (active && armed && histN > 20 && e > mean * 1.4 && rms > peak * 0.35 && now - lastBeat > 110) {
            armed = false;
            long dt = now - lastBeat;
            if (dt > 110 && dt < 1500) {
                float iv = s.beatIntervalMs;
                s.beatIntervalMs = iv <= 0 ? dt : iv + (dt - iv) * 0.3f;
            }
            lastBeat = now;
            s.lastBeatMs = now;
            s.beats++;
        }
        hist[histPos] = e;
        histPos = (histPos + 1) % hist.length;
        histN = Math.min(histN + 1, hist.length);

        // Passage calme : basses nettement sous leur niveau habituel ET plus de temps depuis un moment.
        shortE += (rms - shortE) * 0.05;
        longE += (rms - longE) * (longE < 1e-5 ? 0.2 : 0.0015);
        long sinceBeat = now - lastBeat;
        if (!calm && shortE < longE * 0.45 && sinceBeat > 1200) calm = true;
        else if (calm && (sinceBeat < 150 || shortE > longE * 0.7)) calm = false;
        s.calm = active && calm;
        if (sinceBeat > 3000) s.beatIntervalMs = 0;
        s.bass = active ? (float) (lvl * lvl) : 0f;
        s.voice = active ? (float) (vl * Math.sqrt(vl)) : 0f;
        if (active) s.lastAudioMs = now;
    }
}
