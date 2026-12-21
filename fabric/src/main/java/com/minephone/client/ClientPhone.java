package com.minephone.client;

import com.minephone.Ringtones;
import com.minephone.client.gui.PhoneScreen;
import com.minephone.item.SimCardItem;
import com.minephone.network.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

/** État du téléphone ouvert côté client + réception des paquets du serveur. */
public final class ClientPhone {
    public static CompoundTag phone = new CompoundTag();
    public static UUID id;
    public static boolean unlocked, blocked, dead;
    /** Code de verrouillage de l'appareil (vérifié par le serveur). */
    public static boolean hasLock, deviceOk;
    public static int lockLen;
    public static String number = "";
    public static CompoundTag contacts = new CompoundTag();
    /** Fiches entreprise des contacts (lignes virtuelles) : num -> {f:[{k,v}]}. */
    public static CompoundTag cards = new CompoundTag();
    /** Photos des contacts : num -> id de photo. */
    public static CompoundTag contactPics = new CompoundTag();
    /** Adresse de chaque contact (numéro → {label, x, y, z}). */
    public static CompoundTag contactAddr = new CompoundTag();
    public static final List<CompoundTag> msgs = new ArrayList<>();
    public static final List<CompoundTag> calls = new ArrayList<>();
    public static long[] gallery = new long[0];
    public static final List<CompoundTag> snaps = new ArrayList<>();
    public static final List<CompoundTag> stories = new ArrayList<>();
    public static CompoundTag scores = new CompoundTag();
    /** MineChats : sabliers (flammes en danger) et souvenirs. */
    public static CompoundTag snapWarn = new CompoundTag();
    public static final List<CompoundTag> snapMem = new ArrayList<>();
    /** Carte Snap : amis visibles et mode fantôme. */
    public static final List<CompoundTag> snapMap = new ArrayList<>();
    public static boolean snapGhost;
    /** Store : notes moyennes et avis reçus du serveur. */
    public static CompoundTag storeAvgs = new CompoundTag();
    public static final Map<String, CompoundTag> storeReviews = new HashMap<>();
    public static CompoundTag online = new CompoundTag();
    /** Accusés de lecture : numéro → {id, ts} du dernier de mes messages qu'il a lu. */
    public static CompoundTag reads = new CompoundTag();
    /** « est en train d'écrire » : "msg:numéro" ou "snap:numéro" → fin d'affichage (ms). */
    public static final java.util.Map<String, Long> typing = new java.util.HashMap<>();

    public static boolean isTyping(String app, String num) {
        Long until = typing.get(app + ":" + num);
        return until != null && until > System.currentTimeMillis();
    }

    private static long lastTypingSent;

    /** Prévient le correspondant que j'écris (au plus toutes les 2 s). */
    public static void sendTyping(String app, String to) {
        long now = System.currentTimeMillis();
        if (!online() || now - lastTypingSent < 2000) return;
        lastTypingSent = now;
        CompoundTag t = action("typing");
        t.putString("to", to);
        t.putString("app", app);
        com.minephone.network.Net.toServer(t);
    }
    // MineGram
    public static final List<CompoundTag> gramPosts = new ArrayList<>();
    public static final java.util.Set<String> gramFollowing = new java.util.HashSet<>();
    public static CompoundTag gramFollowers = new CompoundTag(), gramFollowingCount = new CompoundTag(),
            gramNames = new CompoundTag(), gramBios = new CompoundTag(), gramPfp = new CompoundTag(),
            /** Identifiants @ de chaque compte : clé -> pseudo. */
            gramUsers = new CompoundTag();
    public static final List<CompoundTag> gramActivity = new ArrayList<>();
    public static String gramMe = "";
    /** Messages privés MineGram (directs). */
    public static final List<CompoundTag> gramDms = new ArrayList<>();
    /** Clés des comptes MineGram / MineChats connectés (adresse e-mail), vides si non connecté. */
    public static String gramKey = "", snapKey = "";
    public static final List<CompoundTag> gramStories = new ArrayList<>();

    // Compte MineChats (nom d'utilisateur + amis, indépendants des numéros)
    public static String snapMe = "";
    public static final List<String> snapFriends = new ArrayList<>(), snapIn = new ArrayList<>(), snapOut = new ArrayList<>();
    public static CompoundTag snapUsers = new CompoundTag(), snapPfp = new CompoundTag();

    /** Nom d'utilisateur MineChats d'un numéro (ou son nom de contact à défaut). */
    public static String snapName(String num) {
        if (Groups.is(num)) return Groups.name("snap", num);
        String u = snapUsers.getString(num);
        return u.isEmpty() ? name(num) : u;
    }

    /** Numéro de la conversation affichée (pas de notification pour elle). */
    public static String viewing = "";

    // Appel en cours
    public static String callState = "", callNum = "";
    /** Appel FaceTime, demande reçue, joueur en face (null s'il est inconnu). */
    public static boolean callFt, ftAsked;
    public static java.util.UUID callPeer;
    /** Appel de groupe : nom du groupe ; svc = la voix passe par Simple Voice Chat. */
    public static String callLabel = "";
    public static boolean callSvc;
    public static int callPeople;

    /** Nom affiché de l'appel en cours. */
    public static String callName() {
        return callLabel.isEmpty() ? name(callNum) : "👥 " + callLabel;
    }
    public static long callSince;

    /** Incrémenté à chaque changement : les écrans se rafraîchissent. */
    public static int rev;

    private ClientPhone() {}

    public static CompoundTag settings() {
        if (!phone.contains("set")) phone.put("set", new CompoundTag());
        return phone.getCompound("set");
    }

    public static int setting(String k, int def) {
        CompoundTag s = settings();
        return s.contains(k) ? s.getInt(k) : def;
    }

    /** Volume « Médias » réellement appliqué : courbe douce (le bas du curseur est vraiment faible). */
    public static float mediaGain() {
        float v = setting("mediaVol", 80) / 100f;
        return (float) Math.pow(v, 2.2) * 0.75f;
    }

    public static boolean flag(String k) {
        return settings().getBoolean(k);
    }

    public static boolean dark() {
        return flag("dark");
    }

    public static List<String> apps() {
        List<String> out = new ArrayList<>();
        // Applis supprimées du téléphone (ex. TikTok) ignorées
        for (Tag t : phone.getList("apps", Tag.TAG_STRING))
            if (com.minephone.client.gui.Apps.ALL.containsKey(t.getAsString())) out.add(t.getAsString());
        return out;
    }

    public static void setApps(List<String> apps) {
        ListTag l = new ListTag();
        for (String a : apps) l.add(StringTag.valueOf(a));
        phone.put("apps", l);
        CompoundTag t = action("save");
        t.put("apps", l.copy());
        Net.toServer(t);
    }

    /** Snap de groupe : « ouvert » pour moi si je l'ai déjà lu (liste « seen » tenue par le serveur). */
    private static void groupSeen(CompoundTag sn) {
        if (!Groups.is(sn.getString("t"))) return;
        for (Tag x : sn.getList("seen", Tag.TAG_STRING)) if (x.getAsString().equals(snapKey)) sn.putBoolean("o", true);
    }

    public static void saveSettings() {
        CompoundTag t = action("save");
        t.put("set", settings().copy());
        Net.toServer(t);
        rev++;
    }

    public static void saveNotes(ListTag notes) {
        phone.put("notes", notes);
        CompoundTag t = action("save");
        t.put("notes", notes.copy());
        Net.toServer(t);
    }

    /** Menu « Enregistrer la photo » (clic droit sur une photo reçue) : la photo est ajoutée à la galerie. */
    public static void keepPhotoMenu(com.minephone.client.gui.PhoneScreen os, long pid) {
        os.openMenu(new com.minephone.client.gui.PhoneScreen.MenuItem("Enregistrer la photo", () -> {
            CompoundTag t = action("photo_keep");
            t.putLong("pid", pid);
            com.minephone.network.Net.toServer(t);
        }));
    }

    public static CompoundTag action(String a) {
        CompoundTag t = new CompoundTag();
        t.putString("a", a);
        if (id != null) t.putUUID("id", id);
        return t;
    }

    public static void send(String a) {
        Net.toServer(action(a));
    }

    public static boolean hasSim() {
        return phone.contains("sim");
    }

    /** Accès Internet : Wi-Fi (par défaut) ou données de la SIM, sauf en mode avion. */
    public static boolean internet() {
        return !flag("airplane") && (wifiConnected() || online());
    }

    /** Téléphone connecté au Wi-Fi d'une box, et à portée ? */
    public static boolean wifiConnected() {
        if (flag("noWifi") || flag("airplane")) return false;
        long b = settings().getLong("wifiBox");
        var p = Minecraft.getInstance().player;
        if (b == 0 || p == null) return false;
        return net.minecraft.core.BlockPos.of(b).distSqr(p.blockPosition()) <= 40 * 40;
    }

    public static boolean online() {
        return hasSim() && unlocked && !flag("airplane");
    }

    public static String name(String num) {
        if (num == null || num.isEmpty()) return "";
        if (Groups.is(num)) return Groups.name("msg", num);
        if (contacts.contains(num)) return contacts.getString(num);
        return SimCardItem.format(num);
    }

    /** Données (NBT) du téléphone ouvert : propriétaire, photo de profil… (vide si introuvable). */
    public static CompoundTag phoneTag() {
        var mc = Minecraft.getInstance();
        if (mc.player != null && id != null) {
            for (var s : mc.player.getInventory().items) {
                if (s.getItem() instanceof com.minephone.item.PhoneItem && s.hasTag() && s.getTag().hasUUID("pid")
                        && s.getTag().getUUID("pid").equals(id)) return s.getTag();
            }
        }
        return new CompoundTag();
    }

    public static int phoneColor() {
        var mc = Minecraft.getInstance();
        if (mc.player != null && id != null) {
            for (var s : mc.player.getInventory().items) {
                if (s.getItem() instanceof com.minephone.item.PhoneItem p && s.hasTag() && s.getTag().hasUUID("pid")
                        && s.getTag().getUUID("pid").equals(id)) return p.color;
            }
        }
        return 0x6E2A33;
    }

    // ---------- Sons ----------

    public static void playTone(int tone) {
        int[] notes = Ringtones.tone(tone);
        var mc = Minecraft.getInstance();
        for (int i = 0; i < notes.length; i++) {
            if (notes[i] < 0) continue;
            int n = notes[i];
            Scheduler.later(i * 3, () -> mc.getSoundManager().play(SimpleSoundInstance.forUI(Ringtones.toneInstrument(tone),
                    Ringtones.pitch(n), setting("msgVol", 70) / 100f)));
        }
    }

    // ---------- Paquets ----------

    /** Lampe torche allumée (état renvoyé par le serveur). */
    public static boolean torch;

    public static void handle(CompoundTag t) {
        var mc = Minecraft.getInstance();
        String a = t.getString("a");
        switch (a) {
            case "open" -> {
                CompoundTag ph = t.getCompound("phone");
                UUID nid = ph.hasUUID("pid") ? ph.getUUID("pid") : null;
                boolean same = nid != null && nid.equals(id);
                phone = ph;
                id = nid;
                unlocked = t.getBoolean("unlocked");
                blocked = t.getBoolean("blocked");
                dead = t.getBoolean("dead");
                hasLock = t.getBoolean("hasLock");
                deviceOk = t.getBoolean("deviceOk");
                lockLen = t.getInt("lockLen");
                if (!same || !hasSim()) clearAccount();
                number = hasSim() ? ph.getCompound("sim").getString("num") : "";
                gallery = t.getLongArray("gallery");
                if (unlocked) send("sync");
                if (mc.screen instanceof PhoneScreen ps) ps.refresh();
                else mc.setScreen(new PhoneScreen());
            }
            case "unlock" -> {
                String res = t.getString("res");
                if (res.equals("ok")) {
                    unlocked = true;
                    blocked = false;
                } else if (res.equals("blocked")) blocked = true;
                if (mc.screen instanceof PhoneScreen ps) ps.onUnlock(res, t.getInt("left"));
            }
            case "unlock_phone" -> {
                if (mc.screen instanceof PhoneScreen ps) ps.onDeviceUnlock(t.getString("res"), t.getInt("left"), t.getInt("secs"));
            }
            case "device_locked" -> {
                deviceOk = false;
                if (mc.screen instanceof PhoneScreen ps) ps.refresh();
            }
            case "locked" -> {
                unlocked = false;
                if (mc.screen instanceof PhoneScreen ps) ps.refresh();
            }
            case "sync" -> {
                number = t.getString("num");
                contacts = t.getCompound("contacts");
                cards = t.getCompound("cards");
                contactPics = t.getCompound("cpics");
                contactAddr = t.getCompound("caddr");
                fill(msgs, t.getList("msgs", Tag.TAG_COMPOUND));
                fill(calls, t.getList("calls", Tag.TAG_COMPOUND));
                online = t.getCompound("online");
                reads = t.getCompound("reads");
            }
            case "msg" -> {
                CompoundTag m = t.getCompound("m");
                typing.remove("msg:" + m.getString("f"));
                msgs.add(m);
                String from = m.getString("f");
                boolean grpMsg = Groups.is(m.getString("t"));
                if (!from.equals(number) && !(grpMsg ? m.getString("t") : from).equals(viewing)) {
                    String body = switch (m.getString("ty")) {
                        case "photo" -> "Photo";
                        case "items" -> com.minephone.client.gui.ItemList.preview();
                        case "link" -> "Lien : " + m.getString("tx");
                        default -> m.getString("tx");
                    };
                    notify("messages", grpMsg ? name(m.getString("t")) : name(from), grpMsg ? name(from) + " : " + body : body);
                }
            }
            case "gallery" -> {
                gallery = t.getLongArray("gallery");
                if (t.contains("bytes")) {
                    ClientStorage.media = t.getLong("bytes");
                    ClientStorage.photos = t.getLong("photoBytes");
                    ClientStorage.videos = t.getLong("videoBytes");
                }
            }
            case "vid_ack" -> {
                VideoRecorder.ack(t);
                if (!t.getBoolean("ok")) notify("camera", "Appareil photo", "Stockage du téléphone saturé : vidéo non enregistrée");
            }
            case "photo" -> PhotoCache.receive(t.getLong("pid"), t.getByteArray("img"));
            case "vid" -> VideoCache.receive(t);
            case "photo_saved" -> {
                long pid = t.getLong("pid");
                CompoundTag ctx = t.getCompound("ctx");
                String kind = ctx.getString("kind");
                if (kind.equals("msg")) {
                    CompoundTag m = action("send_msg");
                    m.putString("to", ctx.getString("to"));
                    m.putString("type", "photo");
                    m.putLong("pid", pid);
                    Net.toServer(m);
                    mc.setScreen(PhoneScreen.openApp("messages", "conv:" + ctx.getString("to")));
                } else if (kind.equals("gramstory")) {
                    mc.setScreen(PhoneScreen.openApp("minegram", "story:" + pid));
                } else if (kind.equals("gram")) {
                    mc.setScreen(PhoneScreen.openApp("minegram", "post:" + pid));
                } else if (kind.equals("snap")) {
                    mc.setScreen(PhoneScreen.openApp("minechats", "send:" + pid + (ctx.contains("to") ? ":" + ctx.getString("to") : "")));
                } else {
                    notify("photos", "Photos", "Photo enregistrée dans la galerie");
                }
            }
            case "game" -> GameNet.handle(t);
            case "call_ft" -> {
                callFt = t.getBoolean("on");
                callPeer = t.hasUUID("peer") ? t.getUUID("peer") : null;
                ftAsked = false;
            }
            case "call_ft_req" -> {
                ftAsked = true;
                notify("phone", "FaceTime", callName() + " demande à passer en FaceTime");
            }
            case "call" -> {
                String st = t.getString("state");
                String num = t.getString("num");
                if (st.equals("end")) {
                    if (callState.equals("in") && !num.isEmpty()) notify("phone", "Appel manqué", callName());
                    callState = "";
        callLabel = "";
                    callLabel = "";
                    VoiceClient.stop();
                    callFt = false;
                    ftAsked = false;
                    callPeer = null;
                } else {
                    boolean wasActive = callState.equals("active");
                    callState = st;
                    callNum = num;
                    callLabel = t.getString("label");
                    callSvc = t.getBoolean("svc");
                    callPeople = t.getInt("people");
                    if (st.equals("active") && !wasActive) {
                        callSince = System.currentTimeMillis();
                        // Avec Simple Voice Chat, c'est lui qui transporte la voix (groupe d'appel).
                        if (!callSvc) VoiceClient.start();
                    }
                    if (st.equals("in")) notify("phone", callLabel.isEmpty() ? "Appel entrant" : "Appel de groupe", callName() + " — touche " + ClientSetup.keyName() + " pour répondre");
                }
                if (mc.screen instanceof PhoneScreen ps) ps.onCall();
            }
            case "snap_sync" -> {
                snapKey = t.getString("key");
                fill(snaps, t.getList("snaps", Tag.TAG_COMPOUND));
                for (CompoundTag sn : snaps) groupSeen(sn);
                fill(stories, t.getList("stories", Tag.TAG_COMPOUND));
                scores = t.getCompound("scores");
                snapWarn = t.getCompound("warn");
                snapMem.clear();
                for (Tag x : t.getList("mem", Tag.TAG_COMPOUND)) snapMem.add((CompoundTag) x);
                CompoundTag acc = t.getCompound("snapacc");
                snapMe = snapKey.isEmpty() ? "" : acc.getString("me");
                snapUsers = acc.getCompound("users");
                snapPfp = t.getCompound("pfp");
                fillStr(snapFriends, acc.getList("friends", Tag.TAG_STRING));
                fillStr(snapIn, acc.getList("in", Tag.TAG_STRING));
                fillStr(snapOut, acc.getList("out", Tag.TAG_STRING));
            }
            case "snap" -> {
                CompoundTag s = t.getCompound("s");
                groupSeen(s);
                if (s.getString("ty").equals("text")) typing.remove("snap:" + s.getString("f"));
                snaps.removeIf(x -> x.getLong("id") == s.getLong("id"));
                snaps.add(s);
                boolean text = s.getString("ty").equals("text");
                if (text) {
                    if (s.getString("t").equals(snapKey) && !s.getBoolean("o") && !viewing.equals("mc:" + s.getString("f")))
                        notify("minechats", name(s.getString("f")), s.getString("tx"));
                    else if (Groups.is(s.getString("t")) && !s.getString("f").equals(snapKey) && !viewing.equals("mc:" + s.getString("t")))
                        notify("minechats", snapName(s.getString("t")), snapName(s.getString("f")) + " : " + s.getString("tx"));
                } else if (s.getString("t").equals(snapKey) && !s.getBoolean("o") && !s.getString("f").equals(snapKey))
                    notify("minechats", "MineChats", name(s.getString("f")) + " t'a envoyé un snap !");
                else if (s.getBoolean("o") && s.getString("f").equals(snapKey))
                    notify("minechats", "MineChats", name(s.getString("t")) + " a ouvert ton snap");
            }
            case "eco" -> ClientEco.update(t);
            case "wx_zones" -> ClientWeather.receive(t);
            case "airpods" -> AirPods.handle(t);
            case "held_screen" -> HeldPhoneScreen.remote(t.getUUID("p"), t.getByteArray("img"));
            case "store_reviews" -> {
                storeAvgs = t.getCompound("avgs");
                storeReviews.put(t.getString("app"), t);
            }
            case "snap_map" -> {
                snapMap.clear();
                for (Tag x : t.getList("l", Tag.TAG_COMPOUND)) snapMap.add((CompoundTag) x);
                snapGhost = t.getBoolean("ghost");
            }
            case "grp", "grp_open" -> Groups.handle(a, t);
            case "bt_list", "bt_state", "bt_play", "bt_stop" -> ClientBt.handle(a, t);
            case "gps_roads" -> Roads.load(t);
            case "lumi_cmds" -> Lumi.load(t);
            case "cast_list" -> com.minephone.client.Cast.list(t.getList("l", net.minecraft.nbt.Tag.TAG_COMPOUND));
            case "gps_places" -> {
                Gps.PLACES.clear();
                for (Tag x : t.getList("places", Tag.TAG_COMPOUND)) Gps.PLACES.add((CompoundTag) x);
                Gps.admin = t.getBoolean("admin");
            }
            case "eco_msg" -> ClientEco.message(t.getString("app").isEmpty() ? "bank" : t.getString("app"), t.getString("text"));
            case "biz" -> ClientBiz.update(t);
            case "jobs" -> ClientJobs.update(t);
            case "skills", "gym_states" -> com.minephone.skills.client.ClientSkills.receive(a, t);
            case "job_tags" -> {
                com.minephone.JobTags.CLIENT.clear();
                CompoundTag m = t.getCompound("tags");
                for (String k : m.getAllKeys()) com.minephone.JobTags.CLIENT.put(java.util.UUID.fromString(k), m.getString(k));
            }
            case "biz_msg" -> ClientBiz.message(t.getString("text"));
            case "pro" -> ClientEco.pro(t);
            case "mail_new" -> {
                if (apps().contains("mail")) notify("mail", "MineMail · " + t.getString("from"), t.getString("subj"));
            }
            case "pc_open" -> {
                var pc = new com.minephone.client.pc.ComputerScreen(
                        net.minecraft.core.BlockPos.of(t.getLong("pos")), t.getCompound("set"), t.getBoolean("laptop"), t.getBoolean("tower"));
                pc.online = t.getBoolean("online");
                pc.ssid = t.getString("ssid");
                mc.setScreen(pc);
            }
            case "wifi_list", "wifi_pcs", "box_info", "pc_photos", "wifi_printers" -> ClientWifi.receive(a, t);
            case "printer_open" -> mc.setScreen(new PrinterScreen(net.minecraft.core.BlockPos.of(t.getLong("pos")),
                    t.getString("ssid"), t.getBoolean("online"), t.getBoolean("owner")));
            case "wifi_ok" -> {
                if (t.getBoolean("printer")) {
                    if (mc.screen instanceof PrinterScreen ps) ps.connected(t.getString("ssid"));
                    rev++;
                    return;
                }
                if (t.getBoolean("pc")) {
                    if (mc.screen instanceof com.minephone.client.pc.ComputerScreen pc) {
                        pc.online = true;
                        pc.ssid = t.getString("ssid");
                    }
                } else {
                    settings().putLong("wifiBox", t.getLong("box"));
                    settings().putString("wifiSsid", t.getString("ssid"));
                    settings().putBoolean("noWifi", false);
                    saveSettings();
                }
            }
            case "wifi_off" -> {
                if (mc.screen instanceof com.minephone.client.pc.ComputerScreen pc) {
                    pc.online = false;
                    pc.ssid = "";
                }
            }
            case "typing" -> typing.put(t.getString("app") + ":" + t.getString("from"), System.currentTimeMillis() + 3500);
            case "msg_read" -> reads.put(t.getString("by"), t.getCompound("rd"));
            case "gram" -> {
                fill(gramPosts, t.getList("posts", Tag.TAG_COMPOUND));
                gramFollowing.clear();
                for (Tag x : t.getList("following", Tag.TAG_STRING)) gramFollowing.add(x.getAsString());
                gramFollowers = t.getCompound("followers");
                gramFollowingCount = t.getCompound("followingCount");
                gramNames = t.getCompound("names");
                gramBios = t.getCompound("bios");
                gramPfp = t.getCompound("pfp");
                gramUsers = t.getCompound("users");
                fill(gramActivity, t.getList("activity", Tag.TAG_COMPOUND));
                gramMe = t.getString("me");
                gramKey = gramMe.isEmpty() ? "" : t.getString("num");
                fill(gramStories, t.getList("stories", Tag.TAG_COMPOUND));
                fill(gramDms, t.getList("dms", Tag.TAG_COMPOUND));
            }
            case "gram_post" -> {
                CompoundTag post = t.getCompound("post");
                long pid = post.getLong("id");
                int idx = -1;
                for (int i = 0; i < gramPosts.size(); i++) if (gramPosts.get(i).getLong("id") == pid) idx = i;
                if (t.getBoolean("del")) {
                    if (idx >= 0) gramPosts.remove(idx);
                } else if (idx >= 0) gramPosts.set(idx, post);
                else {
                    gramPosts.add(post);
                    gramNames.putString(post.getString("f"), post.getString("name"));
                }
            }
            case "gram_notif" -> {
                notify("minegram", "MineGram", t.getString("text"));
                if (!gramKey.isEmpty()) send("gram_sync");
            }
            case "gram_dm" -> {
                CompoundTag m = t.getCompound("m");
                gramDms.removeIf(x -> x.getLong("id") == m.getLong("id"));
                gramDms.add(m);
                if (!t.getString("name").isEmpty()) gramNames.putString(m.getString("f"), t.getString("name"));
                if (m.getString("t").equals(gramKey) && !viewing.equals("mg:" + m.getString("f")))
                    notify("minegram", t.getString("name"), m.getString("tx"));
                else if (Groups.is(m.getString("t")) && !m.getString("f").equals(gramKey) && !viewing.equals("mg:" + m.getString("t")))
                    notify("minegram", Groups.name("gram", m.getString("t")), t.getString("name") + " : " + m.getString("tx"));
            }
            case "story" -> {
                CompoundTag s = t.getCompound("st");
                stories.add(s);
                if (!t.getString("user").isEmpty()) snapUsers.putString(s.getString("f"), t.getString("user"));
            }
            case "snap_notif" -> {
                notify("minechats", "MineChats", t.getString("text"));
            }
            case "gram_story" -> gramStories.add(t.getCompound("st"));
            case "torch" -> torch = t.getBoolean("on");
            case "toast" -> notify("settings", "iPhone", t.getString("text"));
            case "pin_changed" -> notify("settings", "Carte SIM", t.getString("res").equals("ok")
                    ? "Code PIN modifié" : "Code PIN incorrect");
            default -> {}
        }
        rev++;
    }

    private static void fillStr(List<String> list, ListTag tags) {
        list.clear();
        for (Tag x : tags) list.add(x.getAsString());
    }

    private static void fill(List<CompoundTag> list, ListTag tags) {
        list.clear();
        for (Tag x : tags) list.add((CompoundTag) x);
    }

    private static void clearAccount() {
        contacts = new CompoundTag();
        contactPics = new CompoundTag();
        contactAddr = new CompoundTag();
        msgs.clear();
        calls.clear();
        gallery = new long[0];
        snaps.clear();
        stories.clear();
        scores = new CompoundTag();
        callState = "";
        callLabel = "";
    }

    public static void notify(String app, String title, String text) {
        boolean dnd = flag("dnd") || flag("silent");
        Banners.push(app, title, text);
        if (!dnd && !app.equals("phone")) playTone(setting("msgTone", 0));
    }
}
