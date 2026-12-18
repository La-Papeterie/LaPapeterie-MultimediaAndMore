package com.minephone.client;

import com.minephone.MinePhone;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import com.minephone.network.Net;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Lumi, l'assistante vocale du téléphone. Tout est hors ligne :
 * reconnaissance vocale Vosk (modèle français inclus dans le jar), voix Piper (voix neuronale « siwis », Windows),
 * voix du système en secours ailleurs. Écoute « Lumi » quand un téléphone est dans l'inventaire.
 */
public final class Lumi {
    private Lumi() {}

    private static final String PACK = "2"; // à changer si les fichiers embarqués changent
    private static final float RATE = 16000f;

    /** État affiché (HUD et appli). */
    public static volatile String state = "off"; // off, loading, idle, listening, thinking, speaking, error
    public static volatile String heard = "", answer = "", error = "";
    /** Autres mods (ex. MineColonies) : reçoivent chaque phrase entendue hors commande Lumi. Vrai = la phrase est pour eux, Lumi l'ignore. */
    /** Autres mods : vrai pour garder le micro allumé même sans téléphone (ex. un colon à proximité). */
    public static volatile boolean externalWant;
    public static final java.util.List<java.util.function.Predicate<String>> LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static volatile long shownAt;
    public static volatile float level;

    private static volatile boolean want, pushToTalk;
    private static volatile long awaitUntil;
    private static volatile boolean speaking;

    /** Lumi parle ou écoute une demande : la musique est baissée (sans pause). */
    public static boolean ducking() {
        return speaking || System.currentTimeMillis() < awaitUntil || pendAt > 0;
    }
    private static Thread worker;
    private static Path dir;
    private static final Random RND = new Random();

    // ---------- Côté jeu (thread client) ----------

    /** Appelé à chaque tick client. */
    public static void tick() {
        var mc = Minecraft.getInstance();
        boolean has = false;
        if (mc.player != null) {
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize() && !has; i++)
                has = inv.getItem(i).getItem() instanceof com.minephone.item.PhoneItem;
        }
        boolean inCall = !ClientPhone.callState.isEmpty() && !ClientPhone.callState.equals("ended");
        want = (has || externalWant) && !inCall && (enabled() || pushToTalk) && mc.level != null;
        if (want && worker == null) {
            worker = new Thread(Lumi::run, "MinePhone-Lumi");
            worker.setDaemon(true);
            worker.start();
        }
        Runnable r;
        while ((r = PENDING.poll()) != null) r.run();
        Music.tick();
        Cast.tick();
        if (want && gramTick-- <= 0) {
            gramTick = 100;
            updateGrammar();
        }
    }

    public static boolean enabled() {
        return !ClientPhone.flag("lumiOff");
    }

    /** Bouton « parler » de l'appli : écoute directement une commande. */
    public static void talk() {
        pushToTalk = true;
        awaitUntil = System.currentTimeMillis() + 8000;
        show("listening", "", "Je t'écoute…");
    }

    private static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> PENDING = new java.util.concurrent.ConcurrentLinkedQueue<>();

    private static void onGame(Runnable r) {
        PENDING.add(r);
    }

    private static void show(String st, String h, String a) {
        state = st;
        if (h != null) heard = h;
        if (a != null) answer = a;
        shownAt = System.currentTimeMillis();
    }

    // ---------- Fichiers embarqués ----------

    private static Path dir() throws Exception {
        if (dir != null) return dir;
        Path d = Minecraft.getInstance().gameDirectory.toPath().resolve("multimedia").resolve("lumi").toAbsolutePath().normalize();
        Path mark = d.resolve("version.txt");
        if (!Files.exists(mark) || !Files.readString(mark).trim().equals(PACK)) {
            Files.createDirectories(d);
            unzip("model.zip", d.resolve("model"));
            if (windows()) {
                unzip("piper.zip", d);
                copy("voice.onnx", d.resolve("voice.onnx"));
                copy("voice.onnx.json", d.resolve("voice.onnx.json"));
            }
            Files.writeString(mark, PACK);
        }
        if (!Files.exists(d.resolve("model_en").resolve("am"))) {
            try {
                unzip("model_en.zip", d.resolve("model_en"));
            } catch (Throwable t) {
                MinePhone.LOGGER.warn("Lumi : modèle anglais absent ({})", t.toString());
            }
        }
        dir = d;
        return d;
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static InputStream res(String name) throws Exception {
        InputStream in = Lumi.class.getResourceAsStream("/assets/multimedia/lumi/" + name);
        if (in == null) throw new IllegalStateException("fichier manquant : " + name);
        return in;
    }

    private static void copy(String name, Path to) throws Exception {
        try (InputStream in = res(name)) {
            Files.copy(in, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Décompresse en retirant le premier dossier de l'archive. */
    private static void unzip(String name, Path to) throws Exception {
        to = to.toAbsolutePath().normalize();
        Files.createDirectories(to);
        try (ZipInputStream z = new ZipInputStream(res(name))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String n = e.getName().replace('\\', '/');
                int i = n.indexOf('/');
                if (i < 0 || i == n.length() - 1) continue;
                Path p = to.resolve(n.substring(i + 1)).normalize();
                if (!p.startsWith(to)) continue;
                if (e.isDirectory()) Files.createDirectories(p);
                else {
                    Files.createDirectories(p.getParent());
                    Files.copy(z, p, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    // ---------- Écoute (thread dédié) ----------

    /** Micro de Simple Voice Chat (48 kHz mono) quand il est installé : pas de second accès au micro. */
    private static final java.util.concurrent.LinkedBlockingQueue<byte[]> SVC = new java.util.concurrent.LinkedBlockingQueue<>();

    private static boolean svc() {
        return com.minephone.Plat.loaded("voicechat");
    }

    public static void svcAudio(short[] pcm) {
        if (!want || pcm == null || SVC.size() > 200) return;
        byte[] b = new byte[pcm.length / 3 * 2];
        for (int i = 0, o = 0; i + 2 < pcm.length && o + 1 < b.length; i += 3, o += 2) {
            int s = (pcm[i] + pcm[i + 1] + pcm[i + 2]) / 3;
            b[o] = (byte) s;
            b[o + 1] = (byte) (s >> 8);
        }
        SVC.add(b);
    }

    private static void run() {
        try {
            show("loading", "", "Préparation de Lumi…");
            Path d = dir();
            System.setProperty("jna.encoding", "UTF-8"); // Vosk renvoie de l'UTF-8 (accents)
            org.vosk.LibVosk.setLogLevel(org.vosk.LogLevel.WARNINGS);
            org.vosk.Model model = new org.vosk.Model(d.resolve("model").toString());
            // Deux reconnaissances en parallèle : G limitée au vocabulaire utile (commandes, contacts, lieux, rues)
            // donc bien plus fiable, et F libre pour les titres de musique et le texte des messages.
            org.vosk.Recognizer rec = new org.vosk.Recognizer(model, RATE);
            rec.setWords(true);
            // troisième écoute, en anglais : les titres de musique anglais (« Believer », « Blinding Lights »)
            org.vosk.Recognizer recE = null;
            try {
                if (Files.exists(d.resolve("model_en").resolve("am"))) {
                    recE = new org.vosk.Recognizer(new org.vosk.Model(d.resolve("model_en").toString()), RATE);
                    recE.setWords(true);
                }
            } catch (Throwable t) {
                MinePhone.LOGGER.warn("Lumi : écoute anglaise indisponible ({})", t.toString());
            }
            String gram = grammar;
            org.vosk.Recognizer recG = gram == null ? null : new org.vosk.Recognizer(model, RATE, gram);
            StringBuilder fAcc = new StringBuilder();
            long gramCheck = 0;
            AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
            TargetDataLine line = null;
            byte[] buf = new byte[3200];
            boolean useSvc = svc();
            int quiet = 99;
            show("idle", "", "");
            while (true) {
                if (!want) {
                    if (line != null) {
                        line.stop();
                        line.close();
                        line = null;
                    }
                    if (state.equals("listening") || state.equals("idle")) state = "off";
                    Thread.sleep(400);
                    continue;
                }
                int n;
                if (useSvc) {
                    byte[] b = SVC.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                    if (state.equals("off") || state.equals("loading")) state = "idle";
                    if (b != null) {
                        quiet = 0;
                        buf = b;
                        n = b.length;
                    } else if (quiet++ < 6 || pendAt > 0 || wakeAt > 0) { // et tant qu'une demande attend sa fin de phrase // Voice Chat n'envoie rien dans les silences : on en ajoute pour finir la phrase
                        buf = new byte[3200];
                        n = buf.length;
                    } else {
                        if (System.currentTimeMillis() > awaitUntil && state.equals("listening")) show("idle", null, "");
                        continue;
                    }
                } else {
                if (line == null) {
                    line = AudioSystem.getTargetDataLine(fmt);
                    line.open(fmt, 16000);
                    line.start();
                    rec.reset();
                    if (recE != null) recE.reset();
                    fW.clear();
                    eW.clear();
                    if (state.equals("off") || state.equals("loading")) state = "idle";
                }
                n = line.read(buf, 0, buf.length);
                }
                if (n <= 0) continue;
                if (System.currentTimeMillis() > gramCheck) {
                    gramCheck = System.currentTimeMillis() + 3000;
                    String ng = grammar;
                    if (ng != null && !ng.equals(gram)) {
                        try {
                            org.vosk.Recognizer r2 = new org.vosk.Recognizer(model, RATE, ng);
                            if (recG != null) recG.close();
                            recG = r2;
                            gram = ng;
                        } catch (Throwable ex) {
                            MinePhone.LOGGER.warn("Lumi : vocabulaire refusé ({})", ex.toString());
                            gram = ng;
                        }
                    }
                }
                if (speaking) {
                    // pendant qu'elle parle, seul « Lumi » compte : il coupe sa phrase et elle réécoute
                    rec.reset();
                    if (recE != null) recE.reset();
                    fAcc.setLength(0);
                    fW.clear();
                    eW.clear();
                    if (recG != null) {
                        boolean end = recG.acceptWaveForm(buf, n);
                        String pg = utf8(text(end ? recG.getResult() : recG.getPartialResult(), end ? "text" : "partial"));
                        if (wakeEnd(pg.toLowerCase()) >= 0) {
                            cancelSpeech = true;
                            recG.reset();
                            wakeAt = 0;
                            awaitUntil = System.currentTimeMillis() + 7000;
                            show("listening", "", "Je t'écoute…");
                        }
                    }
                    continue;
                }
                // « Lumi » seul : on laisse 1,3 s pour enchaîner avant de répondre « Oui ? »
                if (wakeAt > 0 && System.currentTimeMillis() > wakeAt) {
                    wakeAt = 0;
                    String r = RND.nextInt(3) == 0 ? "Hum ?" : "Oui ?";
                    show("listening", "", r);
                    say(r, () -> awaitUntil = System.currentTimeMillis() + 7000);
                    continue;
                }
                long sum = 0;
                for (int i = 0; i + 1 < n; i += 2) {
                    int s = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
                    sum += (long) s * s;
                }
                level = (float) Math.min(1, Math.sqrt(sum / (n / 2.0)) / 6000);
                boolean awaiting = System.currentTimeMillis() < awaitUntil;
                if (!awaiting && pushToTalk) pushToTalk = false;
                if (awaiting && !state.equals("listening")) state = "listening";
                if (!awaiting && state.equals("listening")) {
                    show("idle", null, "");
                }
                if (pendAt > 0 && System.currentTimeMillis() - pendAt > pauseFor(pG + " " + pF) && !talking) {
                    String a = pG.toString().trim(), b = pF.toString().trim();
                    boolean aw = pAwait;
                    pG.setLength(0);
                    pF.setLength(0);
                    heardFr = new java.util.ArrayList<>(pFW);
                    heardEn = new java.util.ArrayList<>(pEW);
                    pFW.clear();
                    pEW.clear();
                    pAwait = false;
                    pendAt = 0;
                    hear(a, b, aw);
                    continue;
                }
                boolean fEnd = rec.acceptWaveForm(buf, n);
                boolean gEnd = recG != null && recG.acceptWaveForm(buf, n);
                if (recE != null && recE.acceptWaveForm(buf, n)) eW.addAll(voskWords(recE.getResult()));
                if (fEnd) {
                    String fr = rec.getResult();
                    fW.addAll(voskWords(fr));
                    String tf = utf8(text(fr));
                    if (!tf.isEmpty()) fAcc.append(fAcc.length() > 0 ? " " : "").append(tf);
                }
                if (gEnd || (recG == null && fEnd)) {
                    String tg = recG == null ? "" : utf8(text(recG.getResult())).replace("[unk]", "").replaceAll("\\s+", " ").trim();
                    if (recG != null) {
                        String fin = rec.getFinalResult();
                        fW.addAll(voskWords(fin));
                        if (recE != null) eW.addAll(voskWords(recE.getFinalResult()));
                        String rest = utf8(text(fin));
                        if (!rest.isEmpty()) fAcc.append(fAcc.length() > 0 ? " " : "").append(rest);
                    }
                    String tf = fAcc.toString().trim();
                    fAcc.setLength(0);
                    java.util.List<W> curF = new java.util.ArrayList<>(fW), curE = new java.util.ArrayList<>(eW);
                    fW.clear();
                    eW.clear();
                    // hors demande en cours, seule une phrase contenant « Lumi » compte (chanter ou parler ne la réveille pas)
                    boolean called = awaiting || pendAt > 0 || wakeEnd(tg.toLowerCase()) >= 0 || wakeEnd(tf.toLowerCase()) >= 0;
                    String said = tf.isEmpty() ? tg : tf;
                    if (!called && !said.isEmpty()) for (var l : LISTENERS) try { if (l.test(said)) break; } catch (Throwable ignored) {}
                    if (called && (!tg.isEmpty() || !tf.isEmpty())) {
                        MinePhone.LOGGER.info("Lumi entend : « {} » (vocabulaire) / « {} » (libre)", tg, tf);
                        // on attend la fin de la phrase : une pause plus longue avant d'agir
                        pG.append(pG.length() > 0 ? " " : "").append(tg);
                        pF.append(pF.length() > 0 ? " " : "").append(tf);
                        pFW.addAll(curF);
                        pEW.addAll(curE);
                        pAwait |= awaiting;
                        pendAt = System.currentTimeMillis();
                        awaitUntil = Math.max(awaitUntil, pendAt + 3000);
                    }
                } else {
                    String p = utf8(text(rec.getPartialResult(), "partial"));
                    String pg = recG == null ? "" : utf8(text(recG.getPartialResult(), "partial")).replace("[unk]", "").trim();
                    if (!awaiting) {
                        // « Lumi » repéré en cours de phrase : on écoute la suite comme une commande
                        if (wakeEnd(p.toLowerCase()) >= 0 || wakeEnd(pg.toLowerCase()) >= 0) {
                            awaitUntil = System.currentTimeMillis() + 3000;
                            show("listening", pg.isEmpty() ? p : pg, "");
                        }
                    } else if (p.isEmpty() && pg.isEmpty()) {
                        talking = false;
                    } else {
                        talking = true;
                        wakeAt = 0; // il continue de parler : pas de « Oui ? »
                        heard = pg.length() >= p.length() / 2 && !pg.isEmpty() ? pg : p;
                        if (pendAt > 0) pendAt = System.currentTimeMillis();
                        shownAt = System.currentTimeMillis();
                        awaitUntil = Math.max(awaitUntil, System.currentTimeMillis() + 2500);
                    }
                }
            }
        } catch (Throwable t) {
            MinePhone.LOGGER.warn("Lumi indisponible : {}", t.toString());
            error = t instanceof UnsatisfiedLinkError || t instanceof NoClassDefFoundError
                    ? "Reconnaissance vocale non disponible sur ce système." : "Micro ou fichiers indisponibles.";
            show("error", "", error);
        }
    }

    /** Un mot entendu, avec sa place dans le temps et la confiance du modèle. */
    record W(String w, double s, double e, double c) {}

    private static final java.util.List<W> fW = new java.util.ArrayList<>(), eW = new java.util.ArrayList<>();
    private static final java.util.List<W> pFW = new java.util.ArrayList<>(), pEW = new java.util.ArrayList<>();
    /** Mots de la dernière demande : écoute libre française et écoute anglaise. */
    static volatile java.util.List<W> heardFr = java.util.List.of(), heardEn = java.util.List.of();

    private static final Pattern WORD = Pattern.compile("\"conf\"\\s*:\\s*([0-9.]+)\\s*,\\s*\"end\"\\s*:\\s*([0-9.]+)\\s*,\\s*\"start\"\\s*:\\s*([0-9.]+)\\s*,\\s*\"word\"\\s*:\\s*\"(.*?)\"");

    private static java.util.List<W> voskWords(String json) {
        java.util.List<W> l = new java.util.ArrayList<>();
        Matcher m = WORD.matcher(json);
        while (m.find())
            l.add(new W(utf8(m.group(4)), Double.parseDouble(m.group(3)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(1))));
        return l;
    }

    /**
     * Titre de musique entendu en français (« bilive ») : si l'écoute anglaise a entendu ce passage avec plus
     * d'assurance (« believer »), on prend la version anglaise. Lumi répond toujours en français.
     */
    static String bestTitle(String fr) {
        if (fr == null || fr.isBlank()) return fr;
        var F = heardFr;
        var E = heardEn;
        if (F.isEmpty() || E.isEmpty()) return fr;
        String[] want = plain(fr).split(" ");
        // le passage du titre dans la phrase française
        int start = -1;
        for (int i = 0; i + want.length <= F.size() && start < 0; i++) {
            boolean ok = true;
            for (int k = 0; k < want.length && ok; k++) ok = plain(F.get(i + k).w()).equals(want[k]);
            if (ok) start = i;
        }
        if (start < 0) return fr;
        double t0 = F.get(start).s(), t1 = F.get(start + want.length - 1).e(), cf = 0;
        for (int k = 0; k < want.length; k++) cf += F.get(start + k).c();
        cf /= want.length;
        StringBuilder en = new StringBuilder();
        double ce = 0;
        int ne = 0;
        for (W w : E) {
            double mid = (w.s() + w.e()) / 2;
            if (mid < t0 - 0.05 || mid > t1 + 0.05) continue;
            en.append(en.length() > 0 ? " " : "").append(w.w());
            ce += w.c();
            ne++;
        }
        if (ne == 0) return fr;
        ce /= ne;
        MinePhone.LOGGER.info("Lumi titre : « {} » ({}) / anglais « {} » ({})", fr, String.format("%.2f", cf), en, String.format("%.2f", ce));
        return ce > cf + 0.08 ? en.toString() : fr;
    }

    private static String text(String json) {
        return text(json, "text");
    }

    private static String text(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"(.*?)\"").matcher(json);
        return m.find() ? m.group(1).trim() : "";
    }

    /** Corrige un texte UTF-8 lu comme Windows-1252 (« emmÃ¨ne » → « emmène »). */
    private static String utf8(String s) {
        if (s.indexOf('Ã') < 0 && s.indexOf('Â') < 0) return s;
        try {
            byte[] b = s.getBytes("windows-1252");
            return new String(b, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return s;
        }
    }

    private static boolean wakeWord(String w) {
        w = w.replaceFirst("^[ld]'", "");
        if (w.length() < 3 || w.length() > 7) return false;
        if (w.startsWith("lumi") || w.startsWith("loumi") || w.startsWith("lumy") || w.matches("h?umi[eh]?s?")) return true;
        return w.length() <= 5 && lev(w, "lumi") <= 1 && !w.equals("lui") && !w.equals("lumière".substring(0, 3));
    }

    /** Position juste après le mot « Lumi » (approché) dans les 4 premiers mots, ou -1. */
    static int wakeEnd(String t) {
        String[] ws = t.split(" ");
        int pos = 0;
        for (int i = 0; i < ws.length && i < 4; i++) {
            String w = ws[i];
            if (wakeWord(w)) return pos + w.length();
            if (i + 1 < ws.length && wakeWord(w + ws[i + 1])) return pos + w.length() + 1 + ws[i + 1].length();
            pos += w.length() + 1;
        }
        return -1;
    }

    private static final Pattern WAKE = Pattern.compile("\\b(dis |dit |hey |h[eé] |ok )?(lumi|lumie|lumis|lumy|loumi|lou mi|lu mi|l'humi|humi|lumière|l'umi|lu mie)\\b");

    private static String afterWake(String t) {
        int we = wakeEnd(t);
        return (we >= 0 ? t.substring(we) : t).replaceFirst("^[ ,?]+", "").trim();
    }

    private static void hear(String rawG, String rawF, boolean awaiting) {
        String g = rawG.toLowerCase(), f = rawF.toLowerCase();
        boolean woke = wakeEnd(g) >= 0 || wakeEnd(f) >= 0;
        if (!awaiting && !woke) return;
        awaitUntil = 0;
        pushToTalk = false;
        String cg = filler(afterWake(g)), cf = filler(afterWake(f));
        // « Lumi ? » tout seul → « Oui ? »
        // la reconnaissance guidée n'a entendu que « Lumi » : la libre a sûrement mal compris le nom
        if (cg.isEmpty() && (!awaiting || cf.isEmpty())) {
            wake();
            return;
        }
        String cmd = cg.isEmpty() ? cf : cg;
        show("thinking", rawG.isEmpty() ? rawF : rawG, "…");
        String free = cf;
        onGame(() -> {
            freeText = free;
            command(cmd);
            freeText = null;
        });
    }

    /** Retire les mots qui n'apportent rien (« dis », « est-ce que », « s'il te plaît »). */
    private static String filler(String t) {
        String r = t.replaceAll("^((dis|dit|di|hey|eh|euh|ok|alors|bon|est ce que|est-ce que|tu peux|peux tu|tu pourrais|s'il te plaît|stp)[ ,?]*)+", "")
                .replaceAll("[ ,]*(s'il te plaît|s'il te plait|stp|merci)$", "").trim();
        return r.matches("(dis|dit|euh|hein|quoi)?") ? "" : r;
    }

    /** Ce que la reconnaissance libre a entendu (titres de musique, texte des messages). */
    private static String freeText;

    /** Vocabulaire de la reconnaissance guidée (JSON), refait quand les contacts, lieux ou rues changent. */
    private static volatile String grammar;
    private static int gramTick;

    private static final String[] PHRASES = {
            "dis lumi", "lumi", "hey lumi", "ok lumi", "oui", "non", "merci", "merci beaucoup", "annule", "laisse tomber", "rien",
            "appelle", "appeler", "téléphone à", "passe un appel à", "compose le numéro",
            "envoie un message à", "envoie un texto à", "envoie un sms à", "écris à", "dis à", "pour dire", "pour lui dire", "que", "qu'il", "qu'elle",
            "mets", "met", "joue", "lance", "mets moi", "de la musique", "la musique", "la chanson", "du", "de", "des", "sur youtube music", "sur youtube",
            "emmène moi", "amène moi", "conduis moi", "guide moi", "va", "aller", "à", "au", "aux", "vers", "chez", "chez moi", "à la maison", "la maison",
            "itinéraire vers", "itinéraire pour", "trajet vers", "comment aller à", "où est",
            "monte le son", "augmente le son", "augmente le volume", "monte le volume", "plus fort", "baisse le son", "baisse le volume", "moins fort",
            "coupe le son", "arrête la musique", "stop la musique", "arrête le gps", "arrête le guidage", "annule le trajet",
            "quelle heure est il", "plus proche", "la plus proche", "le plus proche", "combien font", "combien fait", "plus", "moins", "fois", "divisé par", "racine de", "pour cent de", "minuteur", "minutes", "secondes", "météo", "quel temps fait il", "pile ou face", "lance un dé", "raconte moi une blague", "où suis je", "mille", "soixante", "soixante dix", "quatre vingt", "quel jour on est", "quel jour sommes nous", "on est quel jour", "quelle date", "la date", "qu'est ce que tu sais faire", "tu sais faire quoi", "que sais tu faire", "aide moi", "s'il te plaît", "est ce que", "tu peux", "bonjour", "salut", "ouvre", "ouvre moi", "ouvrir", "démarre", "affiche", "l'application", "l'appli", "appareil photo", "l'appareil photo", "la caméra", "allume", "éteins", "la lampe", "la lampe torche", "la torche", "le flash",
            "station", "station de métro", "métro", "gare", "arrêt de bus", "bus", "tramway", "aéroport", "hôpital", "pharmacie", "boulangerie", "supermarché", "magasin", "restaurant", "banque", "poste", "mairie", "école", "parc", "plage", "hôtel", "commissariat", "police", "pompiers", "garage", "station service", "parking", "cinéma", "bar", "musée", "église", "stade", "ciel", "gims", "maître gims", "sur youtube musique",
            "rue", "avenue", "boulevard", "place", "chemin", "allée", "impasse", "route", "quai", "la", "le", "les", "l'", "bis",
            "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze", "douze", "treize", "quatorze", "quinze",
            "sur la télé", "sur la télévision", "sur la tv", "sur l'écran", "sur le cinéma", "la télé", "la télévision", "l'écran", "télé", "écran",
            "mets la musique sur la télé", "mets la vidéo sur la télé", "envoie la musique sur la télé", "envoie la vidéo sur la télé", "diffuse", "diffuse sur la télé",
            "caste", "cast", "caste sur la télé", "la vidéo", "arrête la diffusion", "arrête le cast", "stop la diffusion",
            "seize", "dix sept", "dix huit", "dix neuf", "vingt", "trente", "quarante", "cinquante", "cent"};

    private static void updateGrammar() {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>(java.util.Arrays.asList(PHRASES));
        java.util.function.Consumer<String> add = n -> {
            String v = n.toLowerCase().replaceAll("[^\\p{L}0-9' -]", " ").replaceAll("\\s+", " ").trim();
            if (!v.isEmpty() && v.length() < 60) set.add(v);
        };
        for (String k : ClientPhone.contacts.getAllKeys()) {
            add.accept(ClientPhone.contacts.getString(k));
            add.accept(ClientPhone.contacts.getString(k).split(" ")[0]); // le prénom seul
        }
        for (CompoundTag p : Gps.PLACES) add.accept(p.getString("cat"));
        for (CompoundTag p : Gps.PLACES) {
            add.accept(p.getString("label"));
            if (!p.contains("way")) add.accept(p.getString("name"));
        }
        for (CompoundTag f : GpsFavs.all()) add.accept(f.getString("name"));
        for (Roads.Way w : Roads.WAYS) add.accept(w.name);
        for (CompoundTag c : CUSTOM)
            for (String v : variants(c)) {
                add.accept(v.replace("{x}", " ")); // la phrase entière : bien mieux reconnue qu'en morceaux
                for (String part : v.split("[{]x[}]")) add.accept(part);
            }
        for (String[] v : vocab()) {
            add.accept(v[0]);
            if (!v[1].isEmpty()) add.accept(v[1]);
        }
        for (var a : com.minephone.client.gui.Apps.ALL.values()) {
            add.accept(a.name());
            add.accept("ouvre " + a.name());
        }
        StringBuilder b = new StringBuilder("[");
        for (String x : set) b.append('"').append(x.replace("\\", "").replace("\"", "")).append("\",");
        b.append("\"[unk]\"]");
        grammar = b.toString();
    }

    private static final StringBuilder pG = new StringBuilder(), pF = new StringBuilder();
    private static boolean pAwait, talking;
    private static volatile long pendAt;

    /** Pause à attendre avant d'agir : plus longue si la phrase semble inachevée (« mets », « de », « à »…). */
    private static long pauseFor(String t) {
        String c = plain(t);
        if (c.matches(".*\\b(mets|met|joue|lance|de|du|des|a|au|vers|chez|que|dire|appelle|message|ecris|la|le|les|et)$")) return 1500;
        if (wakeEnd(c) >= 0 && afterWake(c).isEmpty()) return 900;
        return 650;
    }

    private static volatile long wakeAt;
    private static volatile boolean cancelSpeech;

    private static void wake() {
        show("listening", "", "");
        // « Lumi » seul (ou cru entendu) : elle écoute 3 s en silence, sans répondre « Oui ? »
        awaitUntil = System.currentTimeMillis() + 3000;
        wakeAt = 0;
    }

    // ---------- Commandes (thread client) ----------

    private static String plain(String s) {
        return Normalizer.normalize(s.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
    }

    static void command(String cmd) {
        String c = plain(cmd);
        Matcher m;
        if (nextCommand != null) {
            var nc = nextCommand;
            nextCommand = null;
            if (!c.matches("^(annule|laisse tomber|rien|non)$")) nc.accept(original(cmd, c));
            else reply("D'accord.");
            return;
        }
        c = c.replaceFirst("^(oui|non|ben|bah|euh) ", "");
        cmd = cmd.replaceFirst("(?i)^(oui|non|ben|bah|euh) ", "");
        c = fixVocab(c);
        if (freeText != null) freeText = fixVocab(plain(freeText));
        if (custom(cmd, c)) return;
        if (freeText != null && custom(freeText, plain(freeText))) return;
        // « mets ciel de Gims » : la grammaire fermée entend « météo » ; la transcription libre a le vrai titre
        if (freeText != null) {
            String f = plain(afterWake(freeText.toLowerCase()));
            String mv = "^(mets|met|mais|mes|joue|ecoute|mettre|jouer|lance|diffuse|caste|cast) .*";
            if (f.matches(mv) && (!c.matches(mv) || c.matches(".*(meteo|temps).*"))) c = f;
            if (f.matches(mv) && f.matches(".*(tele|television|tv|ecran|cinema).*")) c = f;
            // lieux : « où est la station de métro la plus proche » (la grammaire fermée entendait « sur de météo »)
            String lv = "^(ou est|ou se trouve|ou sont|trouve moi|cherche|emmene moi|amene moi|conduis moi|guide moi|itineraire|va a|aller a|comment aller) .*";
            if (f.matches(lv) && (!c.matches(lv) || f.matches(".*plus proche.*") || f.split(" ").length > c.split(" ").length)) c = f;
            if (f.matches(".*plus proche.*") && c.matches(".*(meteo|sur de).*")) c = f;
        }
        if (castCmd(c)) return;
        // phrase de Lumi Studio à peu près reconnue (un mot mal entendu, un article en trop…)
        if (fuzzyCustom(c) || (freeText != null && fuzzyCustom(plain(freeText)))) return;
        // « ouvre / lance l'appli X »
        if (openApp(c) || (freeText != null && openApp(plain(freeText)))) return;
        {
            // Volume
            if (c.matches(".*\\b(monte|augmente|plus fort|hausse|leve)\\b.*") && c.matches(".*\\b(son|volume|fort|musique)\\b.*")) {
                volume(+20);
                return;
            }
            if (c.matches(".*\\b(baisse|diminue|moins fort)\\b.*") && c.matches(".*\\b(son|volume|fort|musique)\\b.*")) {
                volume(-20);
                return;
            }
            if (c.matches(".*\\b(coupe|mute)\\b.*\\b(son|volume)\\b.*")) {
                volume(-100);
                return;
            }
            if (c.matches(".*\\b(arrete|stop|stoppe|coupe) (la |le )?(musique|morceau|chanson|lecture)\\b.*")) {
                BackgroundMedia.stop("ytmusic");
                reply("Musique arrêtée.");
                return;
            }
            // Appel
            if ((m = Pattern.compile("^(?:appelle|appeler|telephone a|telephoner a|passe un appel a|compose)(?: le numero)? (.+)$").matcher(c)).find()) {
                String num = contact(m.group(1));
                if (num == null) {
                    if (retryFree(c)) return;
                    askContact(m.group(1), n -> {
                        if (needPhone()) return;
                        reply("J'appelle " + ClientPhone.name(n) + ".");
                        com.minephone.client.gui.apps.PhoneApp.call(n);
                    });
                    return;
                }
                if (needPhone()) return;
                reply("J'appelle " + ClientPhone.name(num) + ".");
                com.minephone.client.gui.apps.PhoneApp.call(num);
                return;
            }
            // Message direct : « envoie salut à Mélissa », « écris je suis en retard à Paul », « envoie à Paul : salut »
            {
                Matcher m3 = Pattern.compile("^(?:envoie|envoi|envoyer|ecris|ecrit|ecrire|envoie lui|dis|dit)(?: un message| un texto| un sms)? (?!a )(.+) (?:a|au) (.+)$").matcher(c);
                if (m3.find() && !m3.group(1).matches("(un )?(message|texto|sms)")) {
                    String body = m3.group(1), tail = m3.group(2), num = null, who = null;
                    String[] tw = tail.split(" ");
                    for (int k = Math.min(3, tw.length); k >= 1 && num == null; k--) {
                        String cand = String.join(" ", java.util.Arrays.copyOfRange(tw, 0, k));
                        num = contact(cand);
                        if (num != null) {
                            who = cand;
                            if (k < tw.length) body = body + " " + String.join(" ", java.util.Arrays.copyOfRange(tw, k, tw.length));
                        }
                    }
                    if (num != null) {
                        if (freeText != null) {
                            Matcher fm = Pattern.compile("^(?:[^ ]+ )?(?:envoie|envoi|envoyer|ecris|ecrit|ecrire|dis|dit)(?: un message| un texto| un sms)? (.+) (?:a|au) [^ ]+.*$").matcher(plain(freeText));
                            if (fm.find() && !fm.group(1).isBlank()) body = original(freeText, fm.group(1));
                            else body = original(cmd, body);
                        } else body = original(cmd, body);
                        sendMsg(num, body);
                        return;
                    }
                }
            }
            // Message
            m = Pattern.compile("^(?:envoie|envoyer|ecris|ecrire)(?: un)? (?:message|texto|sms|imessage)? ?a (.+?)(?: (?:pour (?:lui )?dire|disant|qui dit|dis lui|que|en disant) (.+))?$").matcher(c);
            Matcher m2 = Pattern.compile("^(?:dis|dit) a (.+?) (?:que|qu) ?(.+)$").matcher(c);
            if (m.find() || (m = m2).find()) {
                String who = m.group(1), msg = m.group(2);
                String num = null;
                // le nom peut absorber le message (« envoie un message à Paul je suis en retard »)
                String[] words = who.split(" ");
                for (int k = words.length; k >= 1 && num == null; k--) {
                    String cand = String.join(" ", java.util.Arrays.copyOfRange(words, 0, k));
                    num = contact(cand);
                    if (num != null && msg == null && k < words.length)
                        msg = String.join(" ", java.util.Arrays.copyOfRange(words, k, words.length));
                }
                if (num == null) {
                    if (retryFree(c)) return;
                    String fmsg = msg, fcmd = cmd;
                    askContact(who, n -> {
                        if (fmsg != null && !fmsg.isBlank()) sendMsg(n, original(fcmd, fmsg));
                        else {
                            ask("Que veux-tu dire à " + ClientPhone.name(n) + " ?", text -> sendMsg(n, text));
                        }
                    });
                    return;
                }
                if (msg == null || msg.isBlank()) {
                    String fnum = num, q = "Que veux-tu dire à " + ClientPhone.name(num) + " ?";
                    nextCommand = text -> sendMsg(fnum, text);
                    show("speaking", null, q);
                    say(q, () -> {
                        awaitUntil = System.currentTimeMillis() + 9000;
                        pushToTalk = true;
                    });
                    return;
                }
                if (freeText != null) { // le texte du message vient de la reconnaissance libre
                    Matcher fm = Pattern.compile("(?:pour (?:lui )?dire|disant|qui dit|dis lui|en disant|que|qu) (.+)$").matcher(plain(freeText));
                    if (fm.find()) msg = original(freeText, fm.group(1));
                }
                sendMsg(num, original(cmd, msg));
                return;
            }
            // Calculs : « combien font 12 fois 7 », « 20 pour cent de 150 », « racine de 81 »
            if (c.matches(".*\\b(plus|moins|fois|multiplie|divise|sur|racine|puissance|au carre|pour cent de|pourcent de|x)\\b.*")
                    && c.matches("^(combien (font|fait|ca fait|de)|calcule|ca fait combien|c est combien|quel est le resultat de|resultat de|)? ?.*") && Calc.looksLike(c)) {
                String r = Calc.eval(c);
                if (r != null) {
                    reply(r);
                    return;
                }
            }
            // Lieu le plus proche : « où est le McDo le plus proche », « la gare la plus proche »
            if (c.matches(".*\\b(plus proche|plus pres|a proximite|pres d ici|autour de moi|dans le coin)\\b.*")) {
                nearest(c);
                return;
            }
            // « mets Ciel de Gims » : une demande de musique, pas la météo (le titre peut contenir n'importe quel mot)
            boolean musicAsk = c.matches("^(mets|met|mais|mes|joue|ecoute|mettre|jouer)\\b.*") && !c.matches(".*\\b(son|volume|minuteur|lampe|torche|gps)\\b.*");
            if (!musicAsk && siri(c)) return;
            // Volume précis : « mets le son à 15 % », « volume à quinze pour cent »
            if (c.matches(".*\\b(son|volume)\\b.*") && (c.matches(".*\\bpour ?cent.*") || c.matches(".*\\b(son|volume) (a|est|et|au|de) .*") || c.matches(".*[0-9].*"))) {
                int v = spokenNumber(c.replaceFirst("^.*?\\b(son|volume)\\b", ""));
                if (v >= 0) {
                    volume(Math.min(100, v) - ClientPhone.setting("mediaVol", 80));
                    return;
                }
            }
            // Musique
            if ((m = Pattern.compile("^(?:mets|met|joue|lance|ecoute|ecouter|jouer|mettre)(?: moi)?(?: de la| la| le| du| les| des| un| une)?(?: musique| chanson| morceau| titre| album| playlist)?(?: de| du| des)? ?(.*)$").matcher(c)).find()
                    && !c.startsWith("lance le gps") && !c.startsWith("lance l itineraire")) {
                String src = m.group(1);
                if (freeText != null) {
                    Matcher fm = Pattern.compile("(?:mets|met|mais|mai|mes|m est|joue|lance|ecoute|jouer|mettre)(?: moi)?(?: de la| la| le| du| les| des| un| une)?(?: musique| chanson| morceau| titre| album| playlist)?(?: de| du| des)? (.+)$").matcher(plain(freeText));
                    if (fm.find()) src = fm.group(1);
                    else if (src.isBlank()) {
                        // « mets » mal entendu par la reconnaissance libre (« mais », « m'est »…) : on garde la suite
                        String[] fw = plain(freeText).split(" ", 2);
                        if (fw.length == 2) src = fw[1];
                    }
                }
                String q = src.replaceFirst("^(sur |avec )?youtube( music)?", "").replaceFirst(" sur youtube( music)?$", "").trim();
                q = q.replaceFirst(" sur youtube musique$", "").trim();
                if (q.isEmpty()) q = "musique du moment";
                else q = bestTitle(q); // titre anglais mieux entendu par l'écoute anglaise
                String fq = q;
                needApp("ytmusic", () -> {
                    reply("Je lance " + fq + " sur YouTube Music.");
                    Music.play(fq);
                });
                return;
            }
            // GPS
            if ((m = Pattern.compile("^(?:emmene|amene|conduis|guide|dirige)(?: moi| nous)?(?: jusqu)? ?(?:a|au|aux|vers|chez|en|jusqu a)? (.+)$|^(?:aller|va|allons|itineraire|trajet|direction|navigation|gps)(?: jusqu)?(?: pour aller)? ?(?:a|au|aux|vers|chez|pour|jusqu a)? (.+)$|^(?:comment aller|comment je vais|ou est|ou se trouve) ?(?:a|au|aux|chez)? (.+)$").matcher(c)).find()) {
                String q = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
                needApp("gps", () -> destination(q));
                return;
            }
            if (c.matches(".*\\b(arrete|annule|stop) (le |la )?(gps|guidage|navigation|itineraire|trajet)\\b.*")) {
                Gps.stop();
                reply("Guidage arrêté.");
                return;
            }
            if (c.matches("^(merci|merci beaucoup|c est bon|rien|laisse tomber|non)$")) {
                reply(c.startsWith("merci") ? "Avec plaisir !" : "D'accord.");
                return;
            }
            if (c.matches(".*\\b(bonjour|salut|coucou|hello)\\b.*")) {
                reply("Bonjour ! Que puis-je faire pour toi ?");
                return;
            }
            if (c.matches(".*\\b(allume|eteins|eteint|eteindre|allumer|coupe|active|desactive)\\b.*\\b(lampe|torche|lumiere|flash)\\b.*")) {
                boolean on = c.matches(".*\\b(allume|allumer|active)\\b.*");
                if (needPhone()) return;
                if (ClientPhone.torch != on) ClientPhone.send("torch");
                reply(on ? "Lampe allumée." : "Lampe éteinte.");
                return;
            }
            if (c.matches(".*\\b(quelle heure|l heure)\\b.*")) {
                var l = Minecraft.getInstance().level;
                String[] hm = com.minephone.client.gui.Ui.hm(l == null ? 0 : l.getDayTime()).split(":");
                int hh = Integer.parseInt(hm[0].trim()), mm = Integer.parseInt(hm[1].trim());
                reply("Il est " + hh + (hh <= 1 ? " heure" : " heures") + (mm == 0 ? "" : " " + mm) + ".");
                return;
            }
            if (c.matches(".*\\b(quel jour|quelle date|la date|on est le combien|sommes nous)\\b.*")) {
                var l = Minecraft.getInstance().level;
                String d = fr.lapapeterie.temps.WorldCalendar.ofTime(l == null ? 0 : l.getDayTime()).full();
                reply("Nous sommes le " + d.substring(0, 1).toLowerCase() + d.substring(1).toLowerCase() + ".");
                return;
            }
            if (c.matches(".*\\b(sais faire|sait faire|tu fais quoi|peux faire|que fais tu|aide moi|tes fonctions|t es capable)\\b.*")) {
                reply("Je peux appeler ou envoyer un message à tes contacts, lancer de la musique sur YouTube Music, "
                        + "te guider avec le GPS, régler le volume, allumer la lampe, et te dire l'heure ou la date. Dis « Lumi » puis ta demande !");
                return;
            }
            if (freeText != null && !plain(freeText).equals(c) && !freeText.isBlank()) {
                String f = freeText;
                freeText = null;
                command(f);
                return;
            }
            // pas compris : peut-être une fausse alerte (« hey », une chanson…) → elle ne dit rien
            MinePhone.LOGGER.info("Lumi : pas compris « {} », ignoré", cmd);
            show("idle", null, "");
        }
    }

    private static final String[] UNITS = {"zero", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze", "douze",
            "treize", "quatorze", "quinze", "seize"};
    private static final String[] TENS = {"", "dix", "vingt", "trente", "quarante", "cinquante", "soixante"};

    /** Premier nombre (chiffres ou lettres, jusqu'à cent) du texte, ou -1. */
    static int spokenNumber(String t) {
        Matcher d = Pattern.compile("([0-9]+)").matcher(t);
        if (d.find()) return Integer.parseInt(d.group(1));
        int total = -1, cur = 0;
        boolean any = false;
        for (String w : t.replace("-", " ").split(" ")) {
            if (w.equals("et")) continue;
            int u = java.util.Arrays.asList(UNITS).indexOf(w), te = java.util.Arrays.asList(TENS).indexOf(w);
            if (w.equals("cent") || w.equals("cents")) {
                if (any && !t.contains("pour cent") ) cur = Math.max(1, cur) * 100;
                else if (!any) cur = 100;
                any = true;
                if (t.contains("pour cent")) break;
                continue;
            }
            if (w.equals("quatre") && t.contains("quatre vingt")) { cur += 80; any = true; continue; }
            if (w.equals("vingt") && t.contains("quatre vingt")) continue;
            if (te > 0) { cur += te * 10; any = true; continue; }
            if (u >= 0) { cur += u; any = true; continue; }
            if (w.equals("pour")) break;
            if (any) break;
        }
        if (any) total = cur;
        return total;
    }

    private static java.util.function.Consumer<String> nextCommand;

    private static boolean retrying;

    /** La reconnaissance guidée s'est trompée de nom : on réessaie avec ce qu'a entendu la reconnaissance libre. */
    private static boolean retryFree(String c) {
        if (retrying || freeText == null || freeText.isBlank() || plain(afterWake(freeText.toLowerCase())).equals(c)) return false;
        String f = afterWake(freeText.toLowerCase());
        freeText = null;
        retrying = true;
        try {
            command(f);
        } finally {
            retrying = false;
        }
        return true;
    }

    /** Contact introuvable : Lumi demande de répéter le nom. */
    private static void askContact(String who, java.util.function.Consumer<String> then) {
        ask("Je ne trouve pas « " + who + " ». Quel contact ?", ans -> {
            String n = contact(ans);
            if (n == null) reply("Je ne trouve pas " + ans + " dans tes contacts.");
            else then.accept(n);
        });
    }

    // ---------- Lieu le plus proche (données du GPS) ----------

    private static void nearest(String c) {
        String q = c.replaceAll("\\b(ou est|ou se trouve|trouve moi|trouve|cherche|il y a|y a t il|y a|quel est|quelle est|c est ou|est ce qu|montre moi|emmene moi|va|aller)\\b", " ")
                .replaceAll("\\b(le|la|les|l|un|une|des|du|de|d|plus proche|plus pres|a proximite|pres d ici|autour de moi|dans le coin|qu|il|est|ici|moi)\\b", " ")
                .replaceAll("\\b(mcdo|macdo|mc do|mac do)\\b", "mcdonald").replaceAll("\\s+", " ").trim();
        if (q.isEmpty()) {
            reply("Que veux-tu trouver ?");
            return;
        }
        var pl = Minecraft.getInstance().player;
        if (pl == null) return;
        String dim = pl.level().dimension().location().toString();
        CompoundTag best = null;
        double bd = Double.MAX_VALUE;
        String[] words = q.split(" ");
        for (CompoundTag p : Gps.PLACES) {
            if (!p.getString("dim").isEmpty() && !p.getString("dim").equals(dim)) continue;
            String hay = " " + plain(p.getString("name") + " " + p.getString("cat") + " " + p.getString("label")).replace("mc donald", "mcdonald") + " ";
            boolean ok = true;
            for (String w : words) {
                String st = w.length() > 4 ? w.substring(0, w.length() - 1) : w; // « gares » ≈ « gare »
                if (!hay.contains(" " + st)) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;
            double d = pl.distanceToSqr(p.getInt("x"), p.getInt("y"), p.getInt("z"));
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        if (best == null) {
            reply("Je n'ai trouvé aucun « " + q + " » dans le GPS.");
            return;
        }
        CompoundTag b = best;
        String name = b.getString("name");
        var way = Roads.nearest(dim, b.getInt("x"), b.getInt("y"), b.getInt("z"), 24);
        String addr = !b.getString("label").isEmpty() && !b.getString("label").equals(name) ? b.getString("label") : way == null ? "" : way.label();
        String city = way == null ? "" : Roads.place(way);
        int dist = (int) Math.sqrt(bd);
        String where = (addr.isEmpty() ? "" : ", " + addr) + (city.isEmpty() ? "" : ", à " + city);
        ask("Le plus proche est " + name + where + ", à " + (dist >= 1000 ? String.format("%.1f km", dist / 1000f).replace('.', ',') : dist + " mètres")
                + ". Veux-tu que je lance le GPS ?", ans -> {
            if (plain(ans).matches(".*\\b(oui|ouais|ok|okay|vas y|d accord|bien sur|yes|volontiers|lance|go)\\b.*"))
                needApp("gps", () -> go(b.getInt("x"), b.getInt("y"), b.getInt("z"), name));
            else reply("D'accord.");
        });
    }

    // ---------- Petites fonctions façon Siri ----------

    private static final String[] JOKES = {
            "Pourquoi les plongeurs plongent-ils toujours en arrière ? Parce que sinon ils tombent dans le bateau.",
            "Qu'est-ce qu'un crocodile qui surveille la pharmacie ? Un Lacoste garde.",
            "Que dit une imprimante dans l'eau ? J'ai papier.",
            "Pourquoi le livre de maths est-il triste ? Parce qu'il a trop de problèmes.",
            "Quel est le comble pour un électricien ? De ne pas être au courant."};

    private static boolean siri(String c) {
        var mc = Minecraft.getInstance();
        if (c.matches(".*\\b(minuteur|timer|chrono|compte a rebours)\\b.*") || c.matches(".*\\breveille moi dans \\b.*")) {
            int n = Calc.number(c.replaceAll("^.*?\\b(de|dans|pour)\\b", ""));
            if (n <= 0) n = Calc.number(c);
            if (n <= 0) {
                reply("Pour combien de temps ?");
                return true;
            }
            boolean sec = c.contains("seconde"), hour = c.contains("heure");
            long ms = n * (sec ? 1000L : hour ? 3_600_000L : 60_000L);
            String lab = n + (sec ? " seconde" : hour ? " heure" : " minute") + (n > 1 ? "s" : "");
            reply("Minuteur de " + lab + " lancé.");
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(ms);
                } catch (InterruptedException ignored) {}
                onGame(() -> {
                    ClientPhone.notify("lumi", "Minuteur", "Le minuteur de " + lab + " est terminé");
                    reply("Ton minuteur de " + lab + " est terminé !");
                });
            }, "Lumi-minuteur");
            t.setDaemon(true);
            t.start();
            return true;
        }
        if (c.matches(".*\\b(meteo|quel temps|il fait beau|il pleut|va pleuvoir|pleuvoir)\\b.*")) {
            var l = mc.level;
            reply(l == null ? "Je ne sais pas." : l.isThundering() ? "Il y a de l'orage, reste à l'abri !"
                    : l.isRaining() ? "Il pleut en ce moment, prends un parapluie." : "Il fait beau, pas de pluie en vue.");
            return true;
        }
        if (c.matches(".*\\bpile ou face\\b.*")) {
            reply(RND.nextBoolean() ? "Pile !" : "Face !");
            return true;
        }
        if (c.matches(".*\\b(lance un de|lance le de|lance des des|jette un de)\\b.*")) {
            reply("Le dé indique " + (RND.nextInt(6) + 1) + ".");
            return true;
        }
        if (c.matches(".*\\bnombre (au hasard|aleatoire)\\b.*")) {
            int max = Calc.number(c.replaceAll("^.*?\\b(et|a)\\b", ""));
            if (max <= 1) max = 100;
            reply("Je choisis " + (RND.nextInt(max) + 1) + ".");
            return true;
        }
        if (c.matches(".*\\b(blague|raconte moi quelque chose|fais moi rire)\\b.*")) {
            reply(JOKES[RND.nextInt(JOKES.length)]);
            return true;
        }
        if (c.matches(".*\\b(qui es tu|tu es qui|comment tu t appelles|ton nom|t es qui)\\b.*")) {
            reply("Je suis Lumi, l'assistante de ton téléphone.");
            return true;
        }
        if (c.matches(".*\\b(ca va|comment vas tu|comment tu vas|tu vas bien)\\b.*")) {
            reply("Je vais très bien, merci ! Et toi ?");
            return true;
        }
        if (c.matches(".*\\b(ou suis je|ou je suis|ma position|je suis ou)\\b.*")) {
            var pl = mc.player;
            if (pl == null) return false;
            var w = Roads.nearest(pl.level().dimension().location().toString(), pl.getX(), pl.getY(), pl.getZ(), 30);
            reply(w == null ? "Tu es en X " + pl.getBlockX() + ", Z " + pl.getBlockZ() + "."
                    : "Tu es " + w.label() + (Roads.place(w).isEmpty() ? "" : ", à " + Roads.place(w)) + ".");
            return true;
        }
        return false;
    }

    /** Calculs dits à voix haute (nombres en lettres ou en chiffres). */
    static final class Calc {
        private static final java.util.Map<String, Integer> W = new java.util.HashMap<>();

        static {
            String[] u = {"zero", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize"};
            for (int i = 0; i < u.length; i++) W.put(u[i], i);
            W.put("une", 1);
            W.put("vingt", 20);
            W.put("vingts", 20);
            W.put("trente", 30);
            W.put("quarante", 40);
            W.put("cinquante", 50);
            W.put("soixante", 60);
        }

        static boolean looksLike(String c) {
            for (String w : c.split(" ")) if (W.containsKey(w) || w.matches("[0-9]+") || w.equals("cent") || w.equals("mille")) return true;
            return false;
        }

        /** Nombre en mots (jusqu'aux millions) à partir du début de la liste ; pos[0] avance. */
        private static Double read(String[] t, int[] pos) {
            long total = 0, cur = 0;
            boolean any = false;
            int i = pos[0];
            for (; i < t.length; i++) {
                String w = t[i];
                if (w.matches("[0-9]+([,.][0-9]+)?")) {
                    if (any) break;
                    pos[0] = i + 1;
                    return Double.parseDouble(w.replace(',', '.'));
                }
                if (w.equals("et") && any && i + 1 < t.length && (t[i + 1].equals("un") || t[i + 1].equals("onze"))) continue;
                if (W.containsKey(w)) {
                    int v = W.get(w);
                    if (v == 20 && cur % 100 == 4) cur = cur - 4 + 80; // quatre-vingt
                    else cur += v;
                    any = true;
                } else if (w.equals("cent") || w.equals("cents")) {
                    cur = Math.max(1, cur) * 100;
                    any = true;
                } else if (w.equals("mille")) {
                    total += Math.max(1, cur) * 1000;
                    cur = 0;
                    any = true;
                } else if (w.equals("million") || w.equals("millions")) {
                    total += Math.max(1, cur) * 1_000_000;
                    cur = 0;
                    any = true;
                } else break;
            }
            if (!any) return null;
            pos[0] = i;
            return (double) (total + cur);
        }

        static int number(String c) {
            String[] t = c.replace("-", " ").split(" ");
            for (int i = 0; i < t.length; i++) {
                int[] p = {i};
                Double d = read(t, p);
                if (d != null) return (int) Math.round(d);
            }
            return -1;
        }

        static String eval(String c) {
            String s = (" " + c + " ").replace(" multiplie par ", " fois ").replace(" divise par ", " sur ").replace(" x ", " fois ")
                    .replace(" au carre ", " puissance deux ").replace(" pourcent de ", " pour cent de ").replace("-", " ").trim();
            String[] t = s.split(" ");
            java.util.List<Double> nums = new java.util.ArrayList<>();
            java.util.List<String> ops = new java.util.ArrayList<>();
            boolean sqrt = false;
            for (int i = 0; i < t.length; ) {
                String w = t[i];
                if (w.equals("racine")) {
                    sqrt = true;
                    i++;
                    continue;
                }
                int[] p = {i};
                Double d = read(t, p);
                if (d != null) {
                    if (sqrt) d = Math.sqrt(d);
                    sqrt = false;
                    if (nums.size() > ops.size()) break;
                    nums.add(d);
                    i = p[0];
                    continue;
                }
                String op = switch (w) {
                    case "plus" -> "+";
                    case "moins" -> "-";
                    case "fois" -> "*";
                    case "sur" -> "/";
                    case "puissance" -> "^";
                    case "pour" -> i + 2 < t.length && t[i + 1].equals("cent") && t[i + 2].equals("de") ? "%" : null;
                    default -> null;
                };
                if (op != null && nums.size() == ops.size() + 1) {
                    ops.add(op);
                    i += op.equals("%") ? 3 : 1;
                    continue;
                }
                i++;
            }
            if (nums.isEmpty() || nums.size() != ops.size() + 1 || ops.isEmpty() && !c.contains("racine")) return null;
            // priorités : ^ puis % * / puis + -
            for (String level : new String[]{"^", "%*/", "+-"})
                for (int k = 0; k < ops.size(); ) {
                    String o = ops.get(k);
                    if (!level.contains(o)) {
                        k++;
                        continue;
                    }
                    double a = nums.get(k), b = nums.get(k + 1), r;
                    switch (o) {
                        case "^" -> r = Math.pow(a, b);
                        case "%" -> r = a * b / 100;
                        case "*" -> r = a * b;
                        case "/" -> {
                            if (b == 0) return "On ne peut pas diviser par zéro !";
                            r = a / b;
                        }
                        case "+" -> r = a + b;
                        default -> r = a - b;
                    }
                    nums.set(k, r);
                    nums.remove(k + 1);
                    ops.remove(k);
                }
            double r = nums.get(0);
            String out = Math.abs(r - Math.round(r)) < 1e-9 ? String.valueOf(Math.round(r))
                    : String.format("%.2f", r).replaceAll("0+$", "").replace('.', ',');
            return "Ça fait " + out + ".";
        }
    }

    // ---------- Commandes personnalisées (Lumi Studio) ----------

    public static final List<CompoundTag> CUSTOM = new ArrayList<>();
    public static boolean admin;

    public static void load(CompoundTag t) {
        CUSTOM.clear();
        for (var x : t.getList("l", 10)) CUSTOM.add((CompoundTag) x);
        admin = t.getBoolean("admin");
        vocab = new ArrayList<>();
        for (var x : t.getList("v", 10)) {
            CompoundTag v = (CompoundTag) x;
            vocab.add(new String[]{v.getString("w"), v.getString("s")});
        }
        // Ancien vocabulaire local (avant le partage) : un administrateur l'envoie une fois au serveur
        if (admin && !t.getBoolean("vocabSet")) {
            List<String[]> old = localVocab();
            if (!old.isEmpty()) {
                vocab.addAll(old);
                saveVocab();
            }
        }
        gramTick = 0;
    }

    /** Variantes d'une commande (« quelle météo | il fait quel temps »). */
    static String[] variants(CompoundTag c) {
        return c.getString("phrases").split("[|\n]");
    }

    /** Une phrase de Lumi Studio correspond-elle ? Lance réponse et actions. */
    private static boolean custom(String raw, String c) {
        for (CompoundTag cmd : CUSTOM) {
            if (cmd.getBoolean("off")) continue;
            for (String v : variants(cmd)) {
                String pv = v.trim().toLowerCase();
                if (pv.isEmpty()) continue;
                String x = null;
                if (pv.contains("{x}")) {
                    String[] parts = pv.split("[{]x[}]", -1);
                    StringBuilder re = new StringBuilder("^.*?");
                    for (int i = 0; i < parts.length; i++) {
                        String pp = plain(parts[i]);
                        if (!pp.isEmpty()) re.append(Pattern.quote(pp));
                        if (i < parts.length - 1) re.append(" ?(.+?) ?");
                    }
                    re.append("$");
                    Matcher m = Pattern.compile(re.toString()).matcher(c);
                    if (!m.find()) continue;
                    x = m.group(1).trim();
                    if (x.isEmpty()) continue;
                    x = original(raw, x);
                } else {
                    String pp = plain(pv);
                    if (!(c.equals(pp) || (" " + c + " ").contains(" " + pp + " "))) continue;
                }
                runCustom(cmd, x == null ? "" : x);
                return true;
            }
        }
        return false;
    }

    private static final java.util.Set<String> STOP = java.util.Set.of("le", "la", "les", "l", "un", "une", "des", "de", "du", "d",
            "moi", "me", "m", "mon", "ma", "mes", "sur", "a", "au", "s", "il", "te", "plait", "stp", "lumi", "dis", "et");

    private static java.util.List<String> words(String c) {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (String w : c.split(" ")) if (!w.isEmpty() && !STOP.contains(w)) l.add(w);
        return l;
    }

    /** Ressemblance entre deux mots (0…1), tolérante aux erreurs de la reconnaissance (« appareil » / « appareille »). */
    private static double wsim(String a, String b) {
        if (a.equals(b)) return 1;
        if (a.length() >= 4 && b.length() >= 4 && (a.startsWith(b) || b.startsWith(a))) return 0.9;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return 1 - prev[b.length()] / (double) Math.max(a.length(), b.length());
    }

    /** Part des mots de la phrase attendue retrouvés dans ce qui a été entendu (chaque mot au mieux). */
    private static double phraseScore(java.util.List<String> want, java.util.List<String> heard) {
        if (want.isEmpty() || heard.isEmpty()) return 0;
        double sum = 0;
        for (String w : want) {
            double best = 0;
            for (String h : heard) best = Math.max(best, wsim(w, h));
            sum += best >= 0.6 ? best : 0;
        }
        double sc = sum / want.size();
        // trop de mots en plus : moins sûr
        if (heard.size() > want.size() + 2) sc *= (want.size() + 2) / (double) heard.size();
        return sc;
    }

    /** Squelette sonore d'un texte (français approximatif) : « magne grammes » et « minegram » → « mnkrm ». */
    static String phon(String s) {
        String t = plain(s).replace(" ", "");
        t = t.replace("eau", "o").replace("ph", "f").replace("qu", "k").replace("gn", "n").replace("ch", "x").replace("sh", "x")
                .replace("ck", "k").replace("w", "v").replace("y", "i").replace("z", "s").replace("h", "");
        t = t.replaceAll("c(?=[eiy])", "s").replace("c", "k").replaceAll("g(?=[ei])", "j").replace("g", "k");
        t = t.replaceAll("(es|ent|e|s|x|t|d)$", "");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            boolean vowel = "aeiou".indexOf(ch) >= 0;
            if (vowel && i > 0) continue;
            if (b.length() > 0 && b.charAt(b.length() - 1) == ch) continue;
            b.append(ch);
        }
        return b.toString();
    }

    /** Vocabulaire de Lumi (Lumi Studio › Vocabulaire) : mot écrit + façon de le prononcer. Partagé par le serveur. */
    private static List<String[]> vocab;

    public static List<String[]> vocab() {
        if (vocab == null) vocab = new ArrayList<>();
        return vocab;
    }

    /** Fichier local des versions d'avant le partage (lu une seule fois pour l'envoyer au serveur). */
    private static List<String[]> localVocab() {
        List<String[]> out = new ArrayList<>();
        try {
            java.nio.file.Path f = Minecraft.getInstance().gameDirectory.toPath().resolve("multimedia").resolve("lumi_vocab.txt");
            if (Files.exists(f))
                for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    String[] p = l.split("=", 2);
                    if (!p[0].isBlank()) out.add(new String[]{p[0].trim(), p.length > 1 ? p[1].trim() : ""});
                }
        } catch (Exception ignored) {}
        return out;
    }

    /** Envoie tout le vocabulaire au serveur (administrateurs), qui le renvoie à tous les joueurs. */
    public static void saveVocab() {
        CompoundTag t = new CompoundTag();
        t.putString("a", "lumi_vocab");
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        for (String[] v : vocab()) {
            CompoundTag e = new CompoundTag();
            e.putString("w", v[0]);
            e.putString("s", v[1]);
            l.add(e);
        }
        t.put("v", l);
        com.minephone.network.Net.toServer(t);
        gramTick = 0; // vocabulaire de l'écoute mis à jour tout de suite
    }

    /** Mots du vocabulaire (et des commandes de Lumi Studio) reconnus à l'oreille, remis dans leur orthographe. */
    static String fixVocab(String c) {
        if (c == null || c.isBlank()) return c;
        List<String[]> all = new ArrayList<>(vocab());
        for (CompoundTag cmd : CUSTOM)
            for (String v : variants(cmd))
                for (String w : plain(v.replace("{x}", " ")).split(" "))
                    if (w.length() >= 5) all.add(new String[]{w, ""}); // noms propres des commandes (« minegram »)
        String[] hw = c.split(" ");
        for (String[] v : all) {
            String target = plain(v[0]);
            if (target.isEmpty() || (" " + String.join(" ", hw) + " ").contains(" " + target + " ")) continue;
            String key = phon(v[1].isEmpty() ? v[0] : v[1]), key2 = phon(v[0]);
            if (key.length() < 3) continue;
            boolean mine = !v[1].isEmpty() || vocab().contains(v);
            for (int n = Math.min(4, hw.length); n >= 1; n--) {
                for (int i = 0; i + n <= hw.length; i++) {
                    String win = String.join(" ", java.util.Arrays.copyOfRange(hw, i, i + n));
                    if (win.length() < 3 || STOP.contains(win)) continue;
                    String kw = phon(win);
                    double sc = Math.max(wsim(kw, key), wsim(kw, key2));
                    if (sc >= (mine ? 0.8 : 0.86) && Math.abs(kw.length() - key.length()) <= 2) {
                        String[] nw = new String[hw.length - n + 1];
                        System.arraycopy(hw, 0, nw, 0, i);
                        nw[i] = target;
                        System.arraycopy(hw, i + n, nw, i + 1, hw.length - i - n);
                        MinePhone.LOGGER.info("Lumi vocabulaire : « {} » → « {} »", win, target);
                        hw = nw;
                        n = 0;
                        break;
                    }
                }
            }
        }
        return String.join(" ", hw);
    }

    private static boolean fuzzyCustom(String c) {
        // une demande de musique contient un titre libre : pas de rapprochement approximatif
        if (c.matches("^(mets|met|mais|mes|joue|ecoute|mettre|jouer)\\b.*")) return false;
        java.util.List<String> heard = words(c);
        CompoundTag best = null;
        double bs = 0;
        for (CompoundTag cmd : CUSTOM) {
            if (cmd.getBoolean("off")) continue;
            for (String v : variants(cmd)) {
                if (v.contains("{x}") || v.isBlank()) continue;
                double sc = phraseScore(words(plain(v)), heard);
                // « ouvre magne grammes » ≈ « ouvre MineGram » : même squelette de sons
                String kv = phon(String.join(" ", words(plain(v)))), kh = phon(String.join(" ", heard));
                if (kv.length() >= 3) sc = Math.max(sc, wsim(kv, kh) - 0.05);
                if (sc > bs) {
                    bs = sc;
                    best = cmd;
                }
            }
        }
        if (best == null || bs < 0.72) return false;
        MinePhone.LOGGER.info("Lumi : « {} » rapproché de la commande « {} » ({})", c, best.getString("name"), String.format("%.2f", bs));
        runCustom(best, "");
        return true;
    }

    /** « ouvre l'appareil photo », « lance YouTube », « démarre les réglages »… */
    /** « mets la musique sur la télé », « caste la vidéo », « arrête la diffusion ». */
    private static boolean castCmd(String c) {
        if (c.matches("^(arrete|stop|stoppe|coupe|arreter)( la| le)? (diffusion|cast|tele|television|tv|ecran)\\b.*") && Cast.castingTo != 0) {
            Cast.stop();
            reply("Diffusion arrêtée.");
            return true;
        }
        boolean target = c.matches(".*\\b(sur|vers|a|dans) (la |l |les |le |mon |ma )?(tele|teles|television|tv|ecran|ecrans|cinema|enceinte|enceintes|projecteur)\\b.*");
        boolean verb = c.matches(".*\\b(mets|met|mais|mettre|envoie|envoi|envoyer|diffuse|diffuser|cast|caste|caster|passe|lance|joue|transfere|balance|partage)\\b.*");
        if (!(target && verb) && !c.matches("^(cast|caste|caster|diffuse|diffuser)\\b.*")) return false;
        // titre demandé : « mets ciel de gims sur la télé » → on le lance puis on le diffuse
        String title = c.replaceFirst("^(lumi |dis lumi |ok lumi )?(mets moi|mets|met|mais|mettre|envoie|envoi|envoyer|diffuse|diffuser|cast|caste|caster|passe|lance|joue|transfere|balance|partage) ", "")
                .replaceFirst(" ?(sur|vers|a|dans) (la |l |les |le |mon |ma )?(tele|teles|television|tv|ecran|ecrans|cinema|enceinte|enceintes|projecteur).*$", "")
                .replaceFirst(" ?sur youtube( music| musique)?$", "")
                .replaceFirst("^(la |de la |une |du |des )?(musique|chanson|son|morceau|video|lecture|titre)( en cours)?$", "").trim();
        if (title.matches("(la |le |l |de la |du )?")) title = "";
        title = title.replaceFirst("^(la musique|la chanson|le morceau|le titre|la video) (de |d )?", "");
        if (!title.isEmpty()) title = bestTitle(title);
        var b = title.isEmpty() ? Cast.playingBrowser() : null;
        if (b == null) {
            String q = title.isEmpty() ? "hits du moment" : title, label = title.isEmpty() ? "de la musique" : title;
            Cast.nearest(sc -> {
                if (sc == null) {
                    reply("Aucun appareil connecté à proximité.");
                    return;
                }
                reply("Je lance " + label + " sur " + sc.getString("name") + ".");
                Music.castTo = sc.getLong("pos");
                Music.castAfter = System.currentTimeMillis() + 3000;
                Music.play(q);
            });
            return true;
        }
        Cast.nearest(sc -> {
            if (sc == null) reply("Aucun appareil connecté à proximité.");
            else {
                reply("Je diffuse sur " + sc.getString("name") + ".");
                Cast.send(b, sc.getLong("pos"));
            }
        });
        return true;
    }

    private static boolean openApp(String c) {
        Matcher m = Pattern.compile("^(?:ouvre|ouvrir|ouvres|lance|demarre|affiche|va sur|montre)(?: moi)? (?:l application |l appli |l app |application |appli )?(.+)$").matcher(c);
        if (!m.find()) return false;
        java.util.List<String> heard = words(m.group(1));
        String best = null;
        double bs = 0;
        for (var a : com.minephone.client.gui.Apps.ALL.values()) {
            for (String n : new String[]{a.name(), a.id()}) {
                double sc = phraseScore(words(plain(n)), heard);
                double back = phraseScore(heard, words(plain(n)));
                sc = Math.min(sc, back + 0.25);
                if (sc > bs) {
                    bs = sc;
                    best = a.id();
                }
            }
        }
        if (c.matches(".*\\b(camera|appareil|selfie)\\b.*") && com.minephone.client.gui.Apps.ALL.containsKey("camera") && bs < 0.7) {
            best = "camera";
            bs = 1;
        }
        if (best == null || bs < 0.7) return false;
        String app = best;
        reply("J'ouvre " + com.minephone.client.gui.Apps.name(app) + ".");
        needApp(app, () -> Minecraft.getInstance().setScreen(com.minephone.client.gui.PhoneScreen.openApp(app, null)));
        return true;
    }

    private static String fill(String s, String x) {
        var l = Minecraft.getInstance().level;
        long dt = l == null ? 0 : l.getDayTime();
        String[] hm = com.minephone.client.gui.Ui.hm(dt).split(":");
        int hh = Integer.parseInt(hm[0].trim()), mm = Integer.parseInt(hm[1].trim());
        String d = fr.lapapeterie.temps.WorldCalendar.ofTime(dt).full().toLowerCase();
        var pl = Minecraft.getInstance().player;
        return s.replace("{x}", x).replace("{heure}", hh + (hh <= 1 ? " heure" : " heures") + (mm == 0 ? "" : " " + mm))
                .replace("{date}", d).replace("{joueur}", pl == null ? "" : pl.getGameProfile().getName());
    }

    private static void runCustom(CompoundTag cmd, String x) {
        String[] rs = cmd.getString("replies").split("[|\n]");
        List<String> ok = new ArrayList<>();
        for (String r : rs) if (!r.isBlank()) ok.add(r.trim());
        String[] acts = cmd.getString("actions").split(";");
        String said = ok.isEmpty() ? null : fill(ok.get(RND.nextInt(ok.size())), x);
        if (said != null) reply(said);
        actions(cmd.getLong("id"), acts, 0, x, said != null);
    }

    /** Exécute les actions à partir de l'indice i ; « question: » attend un oui avant de continuer. */
    private static void actions(long id, String[] acts, int i, String x, boolean spoke) {
        for (; i < acts.length; i++) {
            String a = acts[i].trim();
            if (a.isEmpty()) continue;
            int k = a.indexOf(':');
            String type = (k < 0 ? a : a.substring(0, k)).trim().toLowerCase(), arg = k < 0 ? "" : fill(a.substring(k + 1).trim(), x);
            switch (type) {
                case "question" -> {
                    int next = i + 1;
                    ask(arg, ans -> {
                        if (plain(ans).matches(".*\\b(oui|ouais|ok|okay|vas y|d accord|bien sur|yes|volontiers)\\b.*")) actions(id, acts, next, x, false);
                        else reply("D'accord.");
                    });
                    return;
                }
                case "dire" -> reply(arg);
                case "app" -> {
                    String app = arg.toLowerCase();
                    needApp(app, () -> Minecraft.getInstance().setScreen(com.minephone.client.gui.PhoneScreen.openApp(app, null)));
                }
                case "musique" -> needApp("ytmusic", () -> Music.play(arg));
                case "gps" -> needApp("gps", () -> destination(arg));
                case "appel" -> {
                    String num = contact(arg);
                    if (num == null) reply("Je ne trouve pas " + arg + " dans tes contacts.");
                    else if (!needPhone()) com.minephone.client.gui.apps.PhoneApp.call(num);
                }
                case "message" -> {
                    int j = arg.indexOf(':');
                    String num = contact(j < 0 ? arg : arg.substring(0, j));
                    if (num != null && j > 0) sendMsg(num, arg.substring(j + 1).trim());
                }
                case "lampe" -> {
                    boolean on = !arg.toLowerCase().matches("off|non|0|eteinte|éteinte");
                    if (!needPhone() && ClientPhone.torch != on) ClientPhone.send("torch");
                }
                case "volume" -> {
                    int v;
                    try {
                        v = arg.startsWith("+") || arg.startsWith("-") ? ClientPhone.setting("mediaVol", 80) + Integer.parseInt(arg.replace("+", ""))
                                : Integer.parseInt(arg);
                    } catch (NumberFormatException e) {
                        v = ClientPhone.setting("mediaVol", 80);
                    }
                    ClientPhone.settings().putInt("mediaVol", Math.max(0, Math.min(100, v)));
                    ClientPhone.saveSettings();
                    BackgroundMedia.applyVolumeAll();
                }
                case "stop" -> BackgroundMedia.stop("ytmusic");
                case "cmd" -> {
                    CompoundTag t = new CompoundTag();
                    t.putString("a", "lumi_run");
                    t.putLong("id", id);
                    t.putInt("i", i);
                    t.putString("x", x);
                    Net.toServer(t);
                }
                default -> MinePhone.LOGGER.warn("Lumi : action inconnue « {} »", a);
            }
        }
    }

    /** Retrouve le passage du texte d'origine (avec ses accents) correspondant à la version simplifiée. */
    private static String original(String raw, String part) {
        String r = raw.trim();
        String[] rw = r.split("\\s+");
        int n = part.split(" ").length;
        if (n <= rw.length) {
            String tail = String.join(" ", java.util.Arrays.copyOfRange(rw, rw.length - n, rw.length));
            if (plain(tail).equals(part)) return Character.toUpperCase(tail.charAt(0)) + tail.substring(1);
        }
        return Character.toUpperCase(part.charAt(0)) + part.substring(1);
    }

    private static boolean needPhone() {
        if (ClientPhone.id == null || !ClientPhone.unlocked) {
            reply("Ouvre et déverrouille ton téléphone une première fois, puis redemande-moi.");
            return true;
        }
        return false;
    }

    private static void sendMsg(String num, String text) {
        if (needPhone()) return;
        CompoundTag t = ClientPhone.action("send_msg");
        t.putString("to", num);
        t.putString("type", "text");
        t.putString("text", text);
        Net.toServer(t);
        reply("Message envoyé à " + ClientPhone.name(num) + " : « " + text + " ».");
    }

    private static void volume(int d) {
        int v = Math.max(0, Math.min(100, ClientPhone.setting("mediaVol", 80) + d));
        ClientPhone.settings().putInt("mediaVol", v);
        ClientPhone.saveSettings();
        BackgroundMedia.applyVolumeAll();
        reply(v == 0 ? "Son coupé." : "Volume à " + v + " %.");
    }

    /** Numéro d'un contact par son nom (approché), ou numéro dicté. */
    private static String contact(String spoken) {
        String q = plain(spoken).replaceFirst("^(a |chez |le |la |mon |ma )", "");
        String digits = q.replaceAll("[^0-9]", "");
        if (digits.length() == 10) return digits;
        String best = null;
        int bestD = 99;
        for (String k : ClientPhone.contacts.getAllKeys()) {
            String n = plain(ClientPhone.contacts.getString(k));
            if (n.isEmpty()) continue;
            int d = n.equals(q) ? 0 : (n.startsWith(q + " ") || n.split(" ")[0].equals(q)) ? 1 : lev(n, q);
            if (d < bestD) {
                bestD = d;
                best = k;
            }
        }
        return best != null && bestD <= Math.max(1, q.length() / 4) ? best : null;
    }

    private static int lev(String a, String b) {
        int[] p = new int[b.length() + 1], c = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            c[0] = i;
            for (int j = 1; j <= b.length(); j++)
                c[j] = Math.min(Math.min(c[j - 1] + 1, p[j] + 1), p[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = p;
            p = c;
            c = t;
        }
        return p[b.length()];
    }

    private static void destination(String spoken) {
        String q = numbers(plain(spoken)).replaceFirst("^(la |le |l |les |une )", "");
        // Contact avec une adresse (« chez Paul »)
        String num = contact(q);
        if (num != null && ClientPhone.contactAddr.contains(num)) {
            CompoundTag a = ClientPhone.contactAddr.getCompound(num);
            go(a.getInt("x"), a.getInt("y"), a.getInt("z"), ClientPhone.name(num));
            return;
        }
        if (q.matches("(la )?maison|chez moi|domicile")) {
            for (CompoundTag f : GpsFavs.all())
                if (plain(f.getString("name")).matches(".*(maison|domicile|chez moi).*")) {
                    go(f.getInt("x"), f.getInt("y"), f.getInt("z"), f.getString("name"));
                    return;
                }
        }
        CompoundTag best = null;
        int bestD = 99;
        List<CompoundTag> all = new ArrayList<>(GpsFavs.all());
        all.addAll(Gps.PLACES);
        for (CompoundTag p : all) {
            for (String key : new String[]{"name", "label"}) {
                String n = plain(p.getString(key));
                if (n.isEmpty()) continue;
                int d = n.equals(q) ? 0 : n.contains(q) || q.contains(n) ? 1 : lev(n, q);
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
        }
        if (best != null && bestD <= Math.max(1, q.length() / 4)) {
            String name = best.getString("label").isEmpty() ? best.getString("name") : best.getString("label");
            go(best.getInt("x"), best.contains("y") ? best.getInt("y") : 64, best.getInt("z"), name);
            return;
        }
        // Rue
        Roads.Way way = null;
        bestD = 99;
        for (Roads.Way w : Roads.WAYS) {
            String n = plain(w.name);
            if (n.isEmpty()) continue;
            int d = n.equals(q) ? 0 : n.contains(q) ? 1 : lev(n, q);
            if (d < bestD) {
                bestD = d;
                way = w;
            }
        }
        if (way != null && bestD <= Math.max(1, q.length() / 4)) {
            int[] a = Roads.NODES.get(way.n[way.n.length / 2]);
            if (a != null) {
                go(a[0], a[1], a[2], way.label());
                return;
            }
        }
        reply("Je ne trouve pas « " + spoken + " » sur la carte.");
    }

    private static final String[] NUM = {"zero", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix",
            "onze", "douze", "treize", "quatorze", "quinze", "sur la télé", "sur la télévision", "sur la tv", "sur l'écran", "sur le cinéma", "la télé", "la télévision", "l'écran", "télé", "écran",
            "mets la musique sur la télé", "mets la vidéo sur la télé", "envoie la musique sur la télé", "envoie la vidéo sur la télé", "diffuse", "diffuse sur la télé",
            "caste", "cast", "caste sur la télé", "la vidéo", "arrête la diffusion", "arrête le cast", "stop la diffusion",
            "seize", "dix sept", "dix huit", "dix neuf", "vingt"};

    /** « deux rue de la paix » → « 2 rue de la paix » (numéros de maison dictés). */
    private static String numbers(String q) {
        for (int i = NUM.length - 1; i >= 0; i--)
            q = q.replaceAll("\\b" + NUM[i] + "(?= (bis |ter )?(rue|avenue|boulevard|bd|allee|impasse|chemin|place|route|quai|cours)\\b)", String.valueOf(i));
        return q.replaceFirst("^(au |a |aux )", "");
    }

    /** Pose une question et écoute la réponse suivante (sans redire « Lumi »). */
    private static void ask(String q, java.util.function.Consumer<String> then) {
        nextCommand = then;
        show("speaking", null, q);
        say(q, () -> {
            awaitUntil = System.currentTimeMillis() + 9000;
            pushToTalk = true;
        });
    }

    /** L'appli nécessaire est-elle installée ? Sinon Lumi propose de la télécharger (réponse oui / non). */
    private static void needApp(String id, Runnable then) {
        if (ClientPhone.id == null) {
            needPhone();
            return;
        }
        if (ClientPhone.apps().contains(id)) {
            then.run();
            return;
        }
        var info = com.minephone.client.gui.Apps.ALL.get(id);
        String name = info == null ? id : info.name();
        ask("L'application " + name + " n'est pas installée. Veux-tu que je la télécharge ?", ans -> {
            String a = plain(ans);
            if (!a.matches(".*\\b(oui|ouais|ok|okay|vas y|d accord|bien sur|telecharge|installe|yes|volontiers)\\b.*")) {
                reply("D'accord, je ne la télécharge pas.");
                return;
            }
            if (!ClientPhone.internet()) {
                reply("Pas de connexion Internet, je ne peux pas télécharger " + name + ".");
                return;
            }
            if (info != null && ClientStorage.free() < (long) (info.sizeMo() * 1024 * 1024)) {
                reply("Il n'y a plus assez d'espace sur ton téléphone pour " + name + ".");
                return;
            }
            reply("Je télécharge " + name + "…");
            // même téléchargement que le Store (animation sur l'écran d'accueil)
            com.minephone.client.gui.apps.StoreApp.DONE.put(id, () -> {
                ClientPhone.notify(id, name, "Application installée par Lumi");
                then.run();
            });
            com.minephone.client.gui.apps.StoreApp.start(id);
        });
    }

    private static void go(int x, int y, int z, String name) {
        Gps.start(x, y, z, name);
        reply("C'est parti pour " + name + ".");
    }

    private static void reply(String text) {
        show("speaking", null, text);
        say(text, null);
    }

    // ---------- Voix ----------

    private static final java.util.concurrent.ExecutorService VOICE = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MinePhone-Lumi-voix");
        t.setDaemon(true);
        return t;
    });

    /** Fait parler Lumi (voix Piper), puis lance « after » (sur le thread de la voix). */
    public static void say(String text, Runnable after) {
        VOICE.submit(() -> {
            speaking = true;
            try {
                if (!piper(text)) {
                    try {
                        com.mojang.text2speech.Narrator.getNarrator().say(text, true);
                    } catch (Throwable ignored) {}
                    Thread.sleep(Math.min(6000, 400 + text.length() * 60L));
                }
            } catch (Throwable ignored) {
            } finally {
                speaking = false;
                if (state.equals("speaking")) state = want ? "idle" : "off";
                if (after != null) after.run();
            }
        });
    }

    private static boolean piper(String text) {
        try {
            if (!windows()) return false;
            Path d = dir();
            File exe = d.resolve("piper.exe").toFile();
            if (!exe.exists()) return false;
            ProcessBuilder pb = new ProcessBuilder(exe.getAbsolutePath(), "--model", d.resolve("voice.onnx").toString(),
                    "--output_raw", "--length_scale", "0.95", "--sentence_silence", "0.15", "-q");
            pb.directory(d.toFile());
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process p = pb.start();
            try (OutputStream o = p.getOutputStream()) {
                o.write(text.replace('\n', ' ').replace("«", "").replace("»", "").getBytes(StandardCharsets.UTF_8));
                o.write('\n');
            }
            AudioFormat f = new AudioFormat(22050f, 16, 1, true, false);
            SourceDataLine out = AudioSystem.getSourceDataLine(f);
            out.open(f, 22050);
            out.start();
            byte[] b = new byte[4410];
            try (InputStream in = p.getInputStream()) {
                int n;
                cancelSpeech = false;
                while ((n = in.read(b)) > 0) {
                    if (cancelSpeech) {
                        p.destroy();
                        out.stop();
                        out.flush();
                        out.close();
                        return true;
                    }
                    if ((n & 1) == 1) n--;
                    // volume « Médias » du téléphone, relu en continu (boutons de volume pendant qu'elle parle)
                    float vol = Math.min(1f, ClientPhone.mediaGain() * 1.4f) * ClientBt.hostFactor();
                    for (int i = 0; i + 1 < n; i += 2) {
                        int s = Math.max(-32768, Math.min(32767, (int) ((short) ((b[i] & 0xFF) | (b[i + 1] << 8)) * vol)));
                        b[i] = (byte) s;
                        b[i + 1] = (byte) (s >> 8);
                    }
                    out.write(b, 0, n);
                }
            }
            out.drain();
            out.close();
            p.waitFor();
            return true;
        } catch (Throwable t) {
            MinePhone.LOGGER.warn("Voix de Lumi indisponible : {}", t.toString());
            return false;
        }
    }

    // ---------- YouTube Music en arrière-plan ----------

    static final class Music {
        private static int autoplay;

        static void play(String q) {
            String url = "https://music.youtube.com/search?q=" + java.net.URLEncoder.encode(q, StandardCharsets.UTF_8);
            var e = BackgroundMedia.get("ytmusic");
            if (e != null) e.browser.loadURL(url);
            else {
                if (!com.minephone.client.web.Web.isInitialized()) {
                    reply("Le lecteur n'est pas prêt, réessaie dans un instant.");
                    return;
                }
                try {
                    int w = 600, h = 1100;
                    var b = com.minephone.client.web.Web.createBrowser(url, false, w, h);
                    b.setDevice(com.minephone.client.web.WebBrowser.Device.PHONE);
                    var tex = new net.minecraft.resources.ResourceLocation(MinePhone.MODID, "phone_browser/lumi" + System.nanoTime());
                    var r = b.getRenderer();
                    Minecraft.getInstance().getTextureManager().register(tex, new net.minecraft.client.renderer.texture.AbstractTexture() {
                        @Override
                        public int getId() {
                            return r.getTextureID();
                        }

                        @Override
                        public void load(net.minecraft.server.packs.resources.ResourceManager m) {}

                        @Override
                        public void releaseId() {}
                    });
                    BackgroundMedia.put("ytmusic", b, tex, w, h, "ytmusic");
                } catch (Throwable t) {
                    reply("Je n'arrive pas à ouvrir YouTube Music.");
                    return;
                }
            }
            autoplay = 400;
            MinePhone.LOGGER.info("Lumi : YouTube Music → {}", url);
        }

        /** Le morceau joue : Lumi arrête de cliquer, l'appli est rendue au joueur. */
        /** Écran où diffuser le morceau dès qu'il démarre (demande « mets X sur la télé »). */
        static long castTo, castAfter;

        static void started() {
            autoplay = 0;
            if (castTo != 0 && System.currentTimeMillis() > castAfter) {
                long pos = castTo;
                castTo = 0;
                var e = BackgroundMedia.get("ytmusic");
                if (e != null && e.browser != null) Cast.send(e.browser, pos);
            }
        }

        static void tick() {
            if (autoplay <= 0) return;
            autoplay--;
            if (autoplay % 40 != 0 || autoplay > 360) return;
            var e = BackgroundMedia.get("ytmusic");
            if (e == null) {
                autoplay = 0;
                return;
            }
            // Clique « lecture » sur le meilleur résultat tant que rien ne joue
            e.browser.executeJavaScript("(function(){if(location.pathname!=='/search')return;var v=document.querySelector('video');if(v&&!v.paused&&v.currentTime>0)return;"
                    + "var b=document.querySelector('ytmusic-card-shelf-renderer ytmusic-play-button-renderer,"
                    + "ytmusic-shelf-renderer ytmusic-responsive-list-item-renderer ytmusic-play-button-renderer,"
                    + "ytmusic-responsive-list-item-renderer ytmusic-play-button-renderer');"
                    + "if(b){b.click();}else{var a=document.querySelector('ytmusic-responsive-list-item-renderer a[href*=\"watch\"]');if(a)a.click();}})();", "", 0);
            BackgroundMedia.applyVolume(e.browser);
        }
    }
}
