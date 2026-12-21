package com.minephone.server;

import com.minephone.MinePhone;
import com.minephone.item.PhoneItem;
import com.minephone.network.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** Toutes les actions envoyées par les téléphones des joueurs. */
public final class ServerPhone {
    /** Téléphones dont le code PIN a été saisi depuis le démarrage du serveur (= connectés au réseau). */
    private static final Set<UUID> UNLOCKED = new HashSet<>();
    private static final Map<UUID, Integer> SPAM = new HashMap<>();

    public static final List<String> DEFAULT_APPS = List.of("messages", "phone", "internet", "camera", "photos",
            "settings", "store", "calculator", "notes", "mail", "calendrier", "torch", "lumi");

    private ServerPhone() {}

    public static void playerLeft(UUID player) {
        SPAM.remove(player);
    }

    // ---------- Outils ----------

    static UUID phoneId(ItemStack s) {
        CompoundTag t = s.getOrCreateTag();
        if (!t.hasUUID("pid")) {
            t.putUUID("pid", UUID.randomUUID());
            t.putBoolean("fresh", true); // téléphone neuf : première configuration à faire
            ListTag apps = new ListTag();
            for (String a : DEFAULT_APPS) apps.add(StringTag.valueOf(a));
            t.put("apps", apps);
        }
        // Lampe torche ajoutée aux téléphones existants (une seule fois)
        if (!t.getBoolean("torchApp")) {
            ListTag apps = t.getList("apps", Tag.TAG_STRING);
            boolean has = false;
            for (Tag x : apps) has |= x.getAsString().equals("torch");
            if (!has) apps.add(StringTag.valueOf("torch"));
            t.put("apps", apps);
            t.putBoolean("torchApp", true);
        }
        // Assistant vocal Lumi ajouté aux téléphones existants (une seule fois)
        if (!t.getBoolean("lumiApp")) {
            ListTag apps = t.getList("apps", Tag.TAG_STRING);
            boolean has = false;
            for (Tag x : apps) has |= x.getAsString().equals("lumi");
            if (!has) apps.add(StringTag.valueOf("lumi"));
            t.put("apps", apps);
            t.putBoolean("lumiApp", true);
        }
        // Calendrier ajouté aux téléphones existants (une seule fois)
        if (!t.getBoolean("calApp")) {
            ListTag apps = t.getList("apps", Tag.TAG_STRING);
            boolean has = false;
            for (Tag x : apps) has |= x.getAsString().equals("calendrier");
            if (!has) apps.add(StringTag.valueOf("calendrier"));
            t.put("apps", apps);
            t.putBoolean("calApp", true);
        }
        return t.getUUID("pid");
    }

    public static ItemStack findPhone(ServerPlayer p, UUID id) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof PhoneItem && s.hasTag() && s.getTag().hasUUID("pid") && s.getTag().getUUID("pid").equals(id))
                return s;
        }
        return ItemStack.EMPTY;
    }

    /** Joueurs en ligne joignables sur ce numéro (téléphone avec la SIM, déverrouillé, hors mode avion). */
    public static List<ServerPlayer> owners(MinecraftServer server, String num) {
        if (num.contains("@")) return ServerApps.online(server, num);
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (phoneOf(p, num) != null) out.add(p);
        }
        return out;
    }

    /** Le téléphone de ce joueur qui porte ce numéro et est en ligne sur le réseau. */
    public static ItemStack phoneOf(ServerPlayer p, String num) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof PhoneItem && num.equals(PhoneItem.number(s)) && s.getTag().hasUUID("pid")
                    && UNLOCKED.contains(s.getTag().getUUID("pid")) && !s.getTag().getCompound("set").getBoolean("airplane"))
                return s;
        }
        return null;
    }

    public static void send(ServerPlayer p, String action, CompoundTag t) {
        t.putString("a", action);
        if (action.equals("gallery") && !t.contains("bytes")) ServerVideo.storage(p.server, t.getLongArray("gallery"), t);
        Net.toPlayer(p, t);
    }

    /** Le téléphone n'a pas encore de propriétaire : ce joueur le devient (nom RP affiché dans Réglages). */
    /** Le joueur équipe le téléphone (main) : identifiant créé, et premier équipement = propriétaire. */
    public static void equip(ServerPlayer p, ItemStack stack) {
        phoneId(stack);
        claim(p, stack.getTag());
    }

    private static void claim(ServerPlayer p, CompoundTag pt) {
        if (pt.hasUUID("ownerId")) return;
        pt.putUUID("ownerId", p.getUUID());
        pt.putString("owner", com.minephone.compat.Names.of(p));
    }

    static void toast(ServerPlayer p, String text) {
        CompoundTag t = new CompoundTag();
        t.putString("text", text);
        send(p, "toast", t);
    }

    static void sendToNumber(MinecraftServer server, String num, String action, CompoundTag t) {
        for (ServerPlayer o : owners(server, num)) send(o, action, t.copy());
    }

    // ---------- Code de verrouillage de l'appareil ----------

    /** Sessions déverrouillées : téléphone + joueur → dernière activité (ms). */
    private static final Map<String, Long> DEVICE = new HashMap<>();
    private static final long DEVICE_LIFE = 90_000;

    private static String key(ServerPlayer p, ItemStack s) {
        return s.getTag().getUUID("pid") + ":" + p.getUUID();
    }

    static boolean deviceOk(ServerPlayer p, ItemStack s) {
        if (!s.hasTag() || !s.getTag().contains("lock")) return true;
        Long last = DEVICE.get(key(p, s));
        return last != null && System.currentTimeMillis() - last < DEVICE_LIFE;
    }

    public static String hash(UUID pid, String code) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] b = md.digest((pid + "|" + code).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(b);
        } catch (Exception e) {
            return code;
        }
    }

    // ---------- Ouverture ----------

    /** Clé de la galerie du téléphone ; reprend une ancienne galerie rangée par numéro de SIM. */
    public static String galleryKey(ItemStack phone) {
        return "p:" + phone.getTag().getUUID("pid");
    }

    static void migrateGallery(PhoneData d, ItemStack phone) {
        String num = PhoneItem.number(phone);
        if (num.isEmpty() || d.galleryOf(num).length == 0) return;
        String gk = galleryKey(phone);
        for (long pid : d.galleryOf(num)) d.addToGallery(gk, pid);
        d.gallery.remove(num);
        d.setDirty();
    }

    public static void open(ServerPlayer p, ItemStack stack) {
        phoneId(stack);
        CompoundTag t = new CompoundTag();
        CompoundTag copy = stack.getTag().copy();
        copy.remove("lock");
        copy.remove("lockFails");
        copy.remove("lockUntil");
        t.put("phone", copy);
        t.putBoolean("hasLock", stack.getTag().contains("lock"));
        t.putInt("lockLen", stack.getTag().getInt("lockLen"));
        t.putBoolean("deviceOk", deviceOk(p, stack));
        t.putBoolean("unlocked", UNLOCKED.contains(stack.getTag().getUUID("pid")));
        String num = PhoneItem.number(stack);
        if (!num.isEmpty()) {
            CompoundTag sim = PhoneData.get(p.server).sim(num);
            t.putBoolean("blocked", sim != null && sim.getBoolean("blocked"));
            t.putBoolean("dead", sim == null);
        }
        PhoneData pd = PhoneData.get(p.server);
        migrateGallery(pd, stack);
        t.putLongArray("gallery", pd.galleryOf(galleryKey(stack)));
        send(p, "open", t);
    }

    // ---------- Réception ----------

    public static void handle(ServerPlayer p, CompoundTag t) {
        String a = t.getString("a");
        if (a.equals("frame_size")) { // cadre photo (pas besoin d'un téléphone)
            com.minephone.block.PhotoFrameBlock.size(p, t);
            return;
        }
        if (a.equals("gym_input")) {
            com.minephone.skills.ServerSkills.input(p, t);
            return;
        }
        if (a.equals("printer_copy")) {
            com.minephone.block.PrinterBlock.copy(p, t);
            return;
        }
        if (a.equals("album_add")) {
            com.minephone.item.PhotoAlbumItem.add(p, t);
            return;
        }
        if (a.equals("album_edit")) {
            com.minephone.item.PhotoAlbumItem.edit(p, t);
            return;
        }
        if (a.equals("album_remove")) {
            com.minephone.item.PhotoAlbumItem.remove(p, t);
            return;
        }
        if (t.hasUUID("id")) Devices.use(p, t.getUUID("id"));
        MinecraftServer server = p.server;
        PhoneData data = PhoneData.get(server);
        if (a.startsWith("gps_")) {
            ServerGps.handle(p, t);
            return;
        }
        if (a.startsWith("cast")) {
            ServerCast.handle(p, t);
            return;
        }
        if (a.startsWith("lumi_")) {
            ServerLumi.handle(p, t);
            return;
        }
        if (a.startsWith("store_")) {
            ServerStore.handle(p, t);
            return;
        }
        if (a.equals("held_screen")) {
            ServerHeldScreen.relay(p, t.getByteArray("img"));
            return;
        }
        if (a.equals("call_speaker")) {
            com.minephone.compat.PhoneVoice.speaker(p.getUUID(), t.getBoolean("on"));
            return;
        }
        if (a.equals("airpods")) {
            ServerAirPods.set(p, t.getBoolean("on"));
            return;
        }
        if (a.startsWith("bt_")) {
            ServerSpeaker.handle(p, t);
            return;
        }
        if (a.startsWith("wx_")) {
            ServerWeather.handle(p, t);
            return;
        }
        if (ServerApps.isAccountAction(a) || (a.equals("typing") && t.getString("app").equals("snap"))) {
            if (a.equals("typing")) {
                String key = ServerApps.session(p, "snap");
                String to = t.getString("to");
                if (key == null || to.equals(key)) return;
                CompoundTag r = new CompoundTag();
                r.putString("from", key);
                r.putString("app", "snap");
                ServerSnap.sendToKey(server, to, "typing", r);
                return;
            }
            ServerApps.handle(p, t);
            return;
        }
        if (a.equals("open")) {
            ItemStack s = p.getItemInHand(InteractionHand.MAIN_HAND);
            if (!(s.getItem() instanceof PhoneItem)) s = p.getItemInHand(InteractionHand.OFF_HAND);
            if (!(s.getItem() instanceof PhoneItem)) {
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize() && !(s.getItem() instanceof PhoneItem); i++) s = inv.getItem(i);
            }
            if (s.getItem() instanceof PhoneItem) open(p, s);
            else p.displayClientMessage(net.minecraft.network.chat.Component.literal("Tu n'as pas de téléphone sur toi."), true);
            return;
        }
        if (a.startsWith("vid_")) {
            ServerVideo.handle(p, t);
            return;
        }
        if (a.equals("pc_close")) {
            Devices.leavePc(p);
            return;
        }
        if (a.equals("pc_save")) {
            var pos = net.minecraft.core.BlockPos.of(t.getLong("pos"));
            if (p.distanceToSqr(pos.getCenter()) < 100 && p.level().getBlockEntity(pos) instanceof com.minephone.block.ComputerBlockEntity be) {
                CompoundTag n = t.getCompound("set");
                // Wi-Fi et photos reçues sont gérés par le serveur : on ne les écrase pas.
                for (String k : new String[]{"wifi", "photos", "owner", "ownerName"}) {
                    if (be.data.contains(k)) n.put(k, be.data.get(k).copy());
                    else n.remove(k);
                }
                be.data = n;
                be.setChanged();
            }
            return;
        }
        if (a.startsWith("wifi_") || a.startsWith("box_") || a.startsWith("pc_photo") || a.equals("print") || a.equals("wifi_printers")) {
            ServerWifi.handle(p, t);
            return;
        }
        if (a.startsWith("mail_") || a.startsWith("pro_")) {
            ServerMail.handle(p, t);
            return;
        }
        if (a.startsWith("job_")) {
            ServerJobs.handle(p, t);
            return;
        }
        if (a.startsWith("biz_")) {
            ServerBusiness.handle(p, t);
            return;
        }
        if (a.startsWith("eco_")) {
            ServerEco.handle(p, t);
            return;
        }
        if (a.startsWith("pc_gram")) {
            CompoundTag t2 = t.copy();
            t2.putString("a", a.equals("pc_gram") ? "gram_sync" : a.substring(3));
            ServerApps.handle(p, t2);
            return;
        }
        if (a.equals("photo_get")) {
            long pid = t.getLong("pid");
            byte[] b = data.photo(pid);
            if (b == null && ServerVideo.isVideo(pid)) b = ServerVideo.legacyThumb(p.server, pid);
            CompoundTag r = new CompoundTag();
            r.putLong("pid", pid);
            if (b != null) r.putByteArray("img", b);
            send(p, "photo", r);
            return;
        }
        if (!t.hasUUID("id")) return;
        UUID id = t.getUUID("id");
        ItemStack phone = findPhone(p, id);
        if (phone.isEmpty()) return;
        CompoundTag pt = phone.getTag();
        // Propriétaire : le premier qui déverrouille le téléphone (sans code : le premier qui s'en sert).
        if (!pt.contains("lock")) claim(p, pt);

        if (a.equals("phone_pfp")) {
            // Photo de profil du propriétaire (Réglages), prise dans la galerie du téléphone ; 0 = retirer.
            if (!pt.hasUUID("ownerId") || !pt.getUUID("ownerId").equals(p.getUUID())) {
                toast(p, "Seul le propriétaire peut changer la photo");
                return;
            }
            long pid = t.getLong("pid");
            if (pid > 0 && data.photo(pid) == null) return;
            if (pid > 0) pt.putLong("ownerPfp", pid);
            else pt.remove("ownerPfp");
            return;
        }

        if (a.equals("unlock_phone")) {
            CompoundTag r = new CompoundTag();
            long now = System.currentTimeMillis();
            if (!pt.contains("lock")) r.putString("res", "ok");
            else if (pt.getLong("lockUntil") > now) {
                r.putString("res", "wait");
                r.putInt("secs", (int) ((pt.getLong("lockUntil") - now) / 1000) + 1);
            } else if (hash(id, t.getString("code")).equals(pt.getString("lock"))) {
                pt.putInt("lockFails", 0);
                DEVICE.put(key(p, phone), now);
                claim(p, pt);
                r.putString("res", "ok");
            } else {
                int fails = pt.getInt("lockFails") + 1;
                pt.putInt("lockFails", fails);
                if (fails >= 5) {
                    int secs = 60 * (1 << Math.min(4, fails - 5));
                    pt.putLong("lockUntil", now + secs * 1000L);
                    r.putString("res", "wait");
                    r.putInt("secs", secs);
                } else {
                    r.putString("res", "bad");
                    r.putInt("left", 5 - fails);
                }
            }
            send(p, "unlock_phone", r);
            return;
        }
        // Galerie : liée au téléphone (pas à la SIM), marche sans carte SIM.
        if (a.equals("photo_up") || a.equals("photo_del") || a.equals("photo_keep") || a.equals("photo_bt")) {
            if (!deviceOk(p, phone)) {
                send(p, "device_locked", new CompoundTag());
                return;
            }
            String gk = galleryKey(phone);
            if (a.equals("photo_up")) {
                if (isSpam(p, a)) return;
                byte[] img = t.getByteArray("img");
                if (img.length < 100 || img.length > 64000) return;
                if (ServerVideo.mediaBytes(p.server, data.galleryOf(gk)) + t.getLong("apps") + img.length > ServerVideo.CAPACITY) {
                    toast(p, "Stockage du téléphone saturé");
                    return;
                }
                long pid = data.storePhoto(img);
                if (pid < 0) return;
                if (!t.getCompound("ctx").getBoolean("nogal")) data.addToGallery(gk, pid);
                CompoundTag r = new CompoundTag();
                r.putLong("pid", pid);
                r.put("ctx", t.getCompound("ctx"));
                send(p, "photo_saved", r);
            } else if (a.equals("photo_bt")) {
                // Photo envoyée depuis un ordinateur par Bluetooth
                long pid = t.getLong("pid");
                if (pid <= 0 || data.photo(pid) == null) return;
                if (java.util.Arrays.stream(data.galleryOf(gk)).anyMatch(x -> x == pid)) {
                    toast(p, "Photo déjà sur le téléphone");
                    return;
                }
                data.addToGallery(gk, pid);
                toast(p, "Photo reçue par Bluetooth");
            } else if (a.equals("photo_keep")) {
                // Photo reçue (message, discussion) enregistrée dans la galerie de ce téléphone
                long pid = t.getLong("pid");
                if (pid <= 0 || data.photo(pid) == null && !ServerVideo.isVideo(pid)) return;
                if (java.util.Arrays.stream(data.galleryOf(gk)).noneMatch(x -> x == pid)) data.addToGallery(gk, pid);
                toast(p, (ServerVideo.isVideo(pid) ? "Vidéo" : "Photo") + " enregistrée dans la galerie");
            } else data.removeFromGallery(gk, t.getLong("pid"));
            CompoundTag g = new CompoundTag();
            g.putLongArray("gallery", data.galleryOf(gk));
            send(p, "gallery", g);
            return;
        }
        if (a.equals("torch")) {
            ServerTorch.toggle(p);
            return;
        }
        boolean exempt = a.equals("call_answer") || a.equals("call_hangup");
        if (!exempt && !deviceOk(p, phone)) {
            send(p, "device_locked", new CompoundTag());
            return;
        }
        if (pt.contains("lock")) DEVICE.put(key(p, phone), System.currentTimeMillis());

        switch (a) {
            case "lock_now" -> {
                DEVICE.remove(key(p, phone));
                return;
            }
            case "set_lock" -> {
                String code = t.getString("code");
                if (pt.contains("lock") && !hash(id, t.getString("old")).equals(pt.getString("lock"))) {
                    toast(p, "Code actuel incorrect");
                    return;
                }
                if (code.isEmpty()) {
                    pt.remove("lock");
                    pt.remove("lockLen");
                    toast(p, "Code de verrouillage désactivé");
                } else if (code.matches("\\d{4}|\\d{6}")) {
                    pt.putString("lock", hash(id, code));
                    pt.putInt("lockLen", code.length());
                    toast(p, "Code de verrouillage enregistré");
                } else {
                    toast(p, "Le code doit faire 4 ou 6 chiffres");
                    return;
                }
                open(p, phone);
                return;
            }
            case "save" -> {
                if (t.contains("set")) pt.put("set", t.getCompound("set"));
                if (t.contains("apps")) pt.put("apps", t.getList("apps", Tag.TAG_STRING));
                if (t.contains("notes")) pt.put("notes", t.getList("notes", Tag.TAG_STRING));
                return;
            }
            case "insert_sim" -> {
                if (pt.contains("sim")) return;
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack s = inv.getItem(i);
                    if (s.getItem() == MinePhone.SIM.get() && s.hasTag() && s.getTag().contains("num")) {
                        CompoundTag sim = new CompoundTag();
                        sim.putString("num", s.getTag().getString("num"));
                        pt.put("sim", sim);
                        inv.removeItem(i, 1);
                        UNLOCKED.remove(id);
                        open(p, phone);
                        return;
                    }
                }
                toast(p, "Aucune carte SIM activée dans ton inventaire");
                return;
            }
            case "remove_sim" -> {
                String num = PhoneItem.number(phone);
                if (num.isEmpty()) return;
                CallManager.hangupNumber(server, num);
                pt.remove("sim");
                UNLOCKED.remove(id);
                ItemStack sim = new ItemStack(MinePhone.SIM.get());
                CompoundTag st = new CompoundTag();
                st.putString("num", num);
                CompoundTag info = data.sim(num);
                if (info != null) {
                    st.putString("pin", info.getString("pin"));
                    st.putString("puk", info.getString("puk"));
                }
                sim.setTag(st);
                if (!p.getInventory().add(sim)) p.drop(sim, false);
                open(p, phone);
                return;
            }
            case "unlock" -> {
                String num = PhoneItem.number(phone);
                CompoundTag sim = data.sim(num);
                if (sim == null) return;
                CompoundTag r = new CompoundTag();
                if (sim.getBoolean("blocked")) {
                    r.putString("res", "blocked");
                } else if (sim.getString("pin").equals(t.getString("pin"))) {
                    sim.putInt("tries", 0);
                    UNLOCKED.add(id);
                    r.putString("res", "ok");
                } else {
                    int tries = sim.getInt("tries") + 1;
                    sim.putInt("tries", tries);
                    if (tries >= 3) sim.putBoolean("blocked", true);
                    r.putString("res", tries >= 3 ? "blocked" : "bad");
                    r.putInt("left", 3 - tries);
                }
                data.setDirty();
                send(p, "unlock", r);
                if (UNLOCKED.contains(id)) sync(p, num);
                return;
            }
            case "puk" -> {
                String num = PhoneItem.number(phone);
                CompoundTag sim = data.sim(num);
                if (sim == null) return;
                CompoundTag r = new CompoundTag();
                String np = t.getString("newpin");
                if (sim.getString("puk").equals(t.getString("puk")) && np.matches("\\d{4}")) {
                    sim.putBoolean("blocked", false);
                    sim.putInt("tries", 0);
                    sim.putString("pin", np);
                    UNLOCKED.add(id);
                    r.putString("res", "ok");
                } else r.putString("res", "badpuk");
                data.setDirty();
                send(p, "unlock", r);
                if (UNLOCKED.contains(id)) sync(p, num);
                return;
            }
        }

        // ----- Actions qui exigent une SIM déverrouillée -----
        String me = PhoneItem.number(phone);
        if (me.isEmpty() || !UNLOCKED.contains(id)) {
            send(p, "locked", new CompoundTag());
            return;
        }
        if (a.startsWith("grp_")) {
            String app = t.getString("app");
            ServerGroups.handle(p, app.equals("msg") ? me : ServerApps.session(p, app), t);
            return;
        }
        if (pt.getCompound("set").getBoolean("airplane") && !a.equals("sync") && !a.startsWith("contact")
                && !a.equals("change_pin") && !a.equals("photo_del")) {
            toast(p, "Mode avion activé");
            return;
        }
        if (isSpam(p, a)) return;

        switch (a) {
            case "sync" -> sync(p, me);
            case "change_pin" -> {
                CompoundTag sim = data.sim(me);
                CompoundTag r = new CompoundTag();
                if (sim != null && sim.getString("pin").equals(t.getString("old")) && t.getString("new").matches("\\d{4}")) {
                    sim.putString("pin", t.getString("new"));
                    data.setDirty();
                    r.putString("res", "ok");
                } else r.putString("res", "bad");
                send(p, "pin_changed", r);
            }
            case "contact_set" -> {
                String num = t.getString("num").replaceAll("\\D", "");
                String name = t.getString("name").trim();
                if (num.length() != 10 || name.isEmpty()) return;
                data.contactsOf(me).putString(num, name.length() > 32 ? name.substring(0, 32) : name);
                // Adresse du contact (facultative) : libellé + coordonnées
                CompoundTag all = data.gram.getCompound("caddr");
                CompoundTag mine = all.getCompound(me);
                if (t.contains("addr")) {
                    CompoundTag ad = t.getCompound("addr");
                    String lab = ad.getString("label").trim();
                    CompoundTag v = new CompoundTag();
                    v.putString("label", lab.length() > 48 ? lab.substring(0, 48) : lab);
                    v.putInt("x", ad.getInt("x"));
                    v.putInt("y", ad.getInt("y"));
                    v.putInt("z", ad.getInt("z"));
                    mine.put(num, v);
                } else mine.remove(num);
                all.put(me, mine);
                data.gram.put("caddr", all);
                data.setDirty();
                sync(p, me);
            }
            case "contact_pic" -> {
                // Photo d'un contact (prise dans la galerie) ; 0 = retirer.
                String num = t.getString("num").replaceAll("\\D", "");
                if (num.length() != 10) return;
                CompoundTag all = data.gram.getCompound("cpics");
                CompoundTag mine = all.getCompound(me);
                if (t.getLong("pid") > 0) mine.putLong(num, t.getLong("pid"));
                else mine.remove(num);
                all.put(me, mine);
                data.gram.put("cpics", all);
                data.setDirty();
                sync(p, me);
            }
            case "contact_del" -> {
                data.contactsOf(me).remove(t.getString("num"));
                data.setDirty();
                sync(p, me);
            }
            case "send_msg" -> {
                if (ServerGroups.isGroup(t.getString("to"))) {
                    String gid = t.getString("to");
                    if (!ServerGroups.member(data, "msg", gid, me)) return;
                    String type = t.getString("type");
                    if (!type.equals("text") && !type.equals("photo") && !type.equals("link") && !type.equals("contact")) return;
                    if (type.equals("contact") && !t.getString("text").matches("\\d{10}\\|.{1,32}")) return; // fiche contact : numéro|nom
                    String text = t.getString("text");
                    if (text.length() > 512) text = text.substring(0, 512);
                    CompoundTag r = new CompoundTag();
                    r.put("m", data.addMsg(me, gid, type, text, t.getLong("pid")));
                    ServerGroups.broadcast(server, data, "msg", gid, "msg", r);
                    return;
                }
                String to = t.getString("to").replaceAll("\\D", "");
                if (!data.exists(to)) {
                    toast(p, "Numéro inconnu sur le réseau");
                    return;
                }
                String type = t.getString("type");
                if (!type.equals("text") && !type.equals("photo") && !type.equals("link") && !type.equals("contact")) return;
                if (type.equals("contact") && !t.getString("text").matches("\\d{10}\\|.{1,32}")) return; // fiche contact : numéro|nom
                String text = t.getString("text");
                if (text.length() > 512) text = text.substring(0, 512);
                CompoundTag m = data.addMsg(me, to, type, text, t.getLong("pid"));
                CompoundTag r = new CompoundTag();
                r.put("m", m);
                sendToNumber(server, me, "msg", r);
                if (!to.equals(me)) sendToNumber(server, to, "msg", r);
                if (type.equals("text") && com.minephone.api.VirtualLines.isVirtual(server, to) && com.minephone.api.VirtualLines.handler() != null)
                    com.minephone.api.VirtualLines.handler().onMessage(server, to, me, text);
            }
            case "del_conv" -> {
                String other = t.getString("num");
                data.msgs.removeIf(x -> {
                    CompoundTag m = (CompoundTag) x;
                    return (m.getString("f").equals(me) && m.getString("t").equals(other))
                            || (m.getString("t").equals(me) && m.getString("f").equals(other));
                });
                data.setDirty();
                sync(p, me);
            }
            case "call" -> CallManager.start(p, me, t.getString("to").replaceAll("\\D", ""), t.getBoolean("ft"));
            case "game" -> {
                // Jeux à deux : relais vers le numéro de l'adversaire (état de partie limité en taille).
                String to = t.getString("to").replaceAll("[^0-9]", "");
                CompoundTag d = t.getCompound("d");
                if (to.equals(me) || !data.exists(to) || d.toString().length() > 4000) return;
                CompoundTag r = new CompoundTag();
                r.putString("from", me);
                r.putString("g", t.getString("g"));
                r.putString("k", t.getString("k"));
                r.put("d", d);
                sendToNumber(server, to, "game", r);
            }
            case "call_ft" -> CallManager.facetime(p, me, t.getString("w"));
            case "call_answer" -> {
                if (!GroupCalls.answer(p)) CallManager.answer(p, me);
            }
            case "call_hangup" -> {
                if (!GroupCalls.hangup(p)) CallManager.hangupNumber(server, me);
            }
            case "typing" -> {
                // « est en train d'écrire » : simplement relayé au correspondant.
                String to = t.getString("to");
                if (to.equals(me) || !data.exists(to)) return;
                CompoundTag r = new CompoundTag();
                r.putString("from", me);
                r.putString("app", t.getString("app"));
                sendToNumber(server, to, "typing", r);
            }
            case "msg_read" -> {
                // Accusé de lecture iMessage : dernier message de « other » lu par moi.
                String other = t.getString("num");
                long max = 0, ts = 0;
                for (Tag x : data.msgs) {
                    CompoundTag m = (CompoundTag) x;
                    if (m.getString("f").equals(other) && m.getString("t").equals(me) && m.getLong("id") > max) {
                        max = m.getLong("id");
                        ts = System.currentTimeMillis();
                    }
                }
                if (max == 0) return;
                CompoundTag reads = data.gram.getCompound("reads");
                String key = me + "|" + other;
                if (reads.getCompound(key).getLong("id") >= max) return;
                CompoundTag rd = new CompoundTag();
                rd.putLong("id", max);
                rd.putLong("ts", ts);
                reads.put(key, rd);
                data.gram.put("reads", reads);
                data.setDirty();
                CompoundTag r = new CompoundTag();
                r.putString("by", me);
                r.put("rd", rd);
                sendToNumber(server, other, "msg_read", r);
            }
            default -> {
                if (!ServerSnap.handle(p, me, a, t)) ServerGram.handle(p, me, a, t);
            }
        }
    }


    /** Snaps, chats et stories MineChats ; {@code me} = clé du compte (adresse e-mail). */
    public static void snapAction(ServerPlayer p, String me, String a, CompoundTag t) {
        MinecraftServer server = p.server;
        PhoneData data = PhoneData.get(server);
        if (isSpam(p, a)) return;
        switch (a) {
            case "snap_send" -> {
                long pid = t.getLong("pid");
                String cap = t.getString("cap");
                if (cap.length() > 80) cap = cap.substring(0, 80);
                int secs = Math.max(1, Math.min(10, t.getInt("secs")));
                for (Tag x : t.getList("to", Tag.TAG_STRING)) {
                    String to = x.getAsString();
                    if (!ServerSnap.exists(data, to) || !ServerSnap.friends(data, me, to)) continue;
                    CompoundTag s = new CompoundTag();
                    s.putLong("id", data.id());
                    s.putString("f", me);
                    s.putString("t", to);
                    s.putLong("p", pid);
                    s.putString("cap", cap);
                    s.putInt("s", secs);
                    s.putLong("ts", System.currentTimeMillis());
                    s.putLong("gt", p.level().getDayTime()); // heure Minecraft
                    data.snaps.add(s);
                    data.addScore(me, to);
                    if (SnapStreaks.sent(server, data, me, to)) {
                        for (ServerPlayer o : ServerApps.online(server, me)) if (me.equals(ServerApps.session(o, "snap"))) ServerSnap.syncSnap(o, me);
                        for (ServerPlayer o : ServerApps.online(server, to)) if (to.equals(ServerApps.session(o, "snap"))) ServerSnap.syncSnap(o, to);
                    }
                    CompoundTag r = new CompoundTag();
                    r.put("s", s);
                    ServerSnap.sendToKey(server, to, "snap", r);
                    ServerSnap.sendToKey(server, me, "snap", r.copy());
                }
                if (t.getBoolean("story") || !t.getList("to", Tag.TAG_STRING).isEmpty()) SnapStreaks.remember(server, data, me, pid, cap);
                if (t.getBoolean("story")) {
                    CompoundTag st = new CompoundTag();
                    st.putLong("id", data.id());
                    st.putString("f", me);
                    st.putString("name", p.getGameProfile().getName());
                    st.putLong("p", pid);
                    st.putString("cap", cap);
                    st.putLong("ts", System.currentTimeMillis());
                    st.putLong("gt", p.level().getDayTime()); // heure Minecraft
                    st.putBoolean("pub", t.getBoolean("pub"));
                    data.stories.add(st);
                    ServerSnap.broadcastStory(server, data, st);
                }
                data.setDirty();
            }
            case "snap_text" -> {
                String to = t.getString("to");
                String tx = t.getString("tx").trim();
                boolean grp = ServerGroups.isGroup(to);
                if (grp ? !ServerGroups.member(data, "snap", to, me) || tx.isEmpty()
                        : !ServerSnap.exists(data, to) || tx.isEmpty() || !ServerSnap.friends(data, me, to)) return;
                if (tx.length() > 300) tx = tx.substring(0, 300);
                CompoundTag s = new CompoundTag();
                s.putLong("id", data.id());
                s.putString("f", me);
                s.putString("t", to);
                s.putString("ty", "text");
                s.putString("tx", tx);
                s.putLong("ts", System.currentTimeMillis());
                s.putLong("gt", p.level().getDayTime()); // heure Minecraft
                data.snaps.add(s);
                data.setDirty();
                CompoundTag r = new CompoundTag();
                r.put("s", s);
                if (grp) {
                    ServerGroups.broadcast(server, data, "snap", to, "snap", r);
                    return;
                }
                ServerSnap.sendToKey(server, to, "snap", r);
                ServerSnap.sendToKey(server, me, "snap", r.copy());
            }
            case "snap_open" -> {
                long sid = t.getLong("sid");
                for (Tag x : data.snaps) {
                    CompoundTag s = (CompoundTag) x;
                    // Message de groupe : on retient qui l'a lu (pour ne plus l'afficher comme nouveau)
                    if (s.getLong("id") == sid && ServerGroups.isGroup(s.getString("t")) && !s.getString("f").equals(me)
                            && ServerGroups.member(data, "snap", s.getString("t"), me)) {
                        ListTag seen = s.getList("seen", Tag.TAG_STRING);
                        boolean has = false;
                        for (Tag y : seen) has |= y.getAsString().equals(me);
                        if (!has) {
                            seen.add(StringTag.valueOf(me));
                            s.put("seen", seen);
                            data.setDirty();
                        }
                        continue;
                    }
                    if (s.getLong("id") == sid && s.getString("t").equals(me) && !s.getBoolean("o")) {
                        s.putBoolean("o", true);
                        CompoundTag r = new CompoundTag();
                        r.put("s", s);
                        ServerSnap.sendToKey(server, s.getString("f"), "snap", r);
                        ServerSnap.sendToKey(server, me, "snap", r.copy());
                        data.setDirty();
                    }
                }
            }
            default -> {}
        }
    }

    private static boolean isSpam(ServerPlayer p, String a) {
        if (!a.equals("send_msg") && !a.equals("photo_up") && !a.equals("snap_send") && !a.equals("gram_post") && !a.equals("gram_comment") && !a.equals("snap_text")) return false;
        int tick = p.server.getTickCount();
        Integer last = SPAM.get(p.getUUID());
        if (last != null && tick - last < 4) return true;
        SPAM.put(p.getUUID(), tick);
        return false;
    }

    /** Envoie au joueur tout ce que le réseau sait de sa ligne. */
    public static void sync(ServerPlayer p, String me) {
        PhoneData data = PhoneData.get(p.server);
        data.pruneStories();
        CompoundTag r = new CompoundTag();
        r.putString("num", me);
        r.put("contacts", data.contactsOf(me).copy());
        r.put("cpics", data.gram.getCompound("cpics").getCompound(me).copy());
        r.put("caddr", data.gram.getCompound("caddr").getCompound(me).copy());
        CompoundTag cards = new CompoundTag();
        for (String cn : data.contactsOf(me).getAllKeys()) {
            CompoundTag sim = data.sim(cn);
            if (sim != null && sim.contains("card")) cards.put(cn, sim.getCompound("card").copy());
        }
        r.put("cards", cards);
        ListTag msgs = new ListTag();
        for (Tag x : data.msgs) {
            CompoundTag m = (CompoundTag) x;
            if (m.getString("f").equals(me) || m.getString("t").equals(me) || ServerGroups.member(data, "msg", m.getString("t"), me)) msgs.add(m);
        }
        while (msgs.size() > 600) msgs.remove(0);
        r.put("msgs", msgs);
        ListTag calls = new ListTag();
        for (Tag x : data.calls) {
            CompoundTag c = (CompoundTag) x;
            if (c.getString("f").equals(me) || c.getString("t").equals(me)) calls.add(c);
        }
        while (calls.size() > 60) calls.remove(0);
        r.put("calls", calls);
        ListTag snaps = new ListTag();
        long now = System.currentTimeMillis();
        for (Tag x : data.snaps) {
            CompoundTag s = (CompoundTag) x;
            if ((s.getString("f").equals(me) || s.getString("t").equals(me)) && now - s.getLong("ts") < 7L * 24 * 3600 * 1000)
                snaps.add(s);
        }
        while (snaps.size() > 200) snaps.remove(0);
        r.put("snaps", snaps);
        ListTag stories = new ListTag();
        for (Tag x : data.stories) if (ServerSnap.canSee(data, (CompoundTag) x, me)) stories.add(x.copy());
        r.put("stories", stories);
        CompoundTag scores = new CompoundTag();
        for (String k : data.scores.getAllKeys()) {
            String[] ab = k.split("\\|");
            if (ab.length == 2 && (ab[0].equals(me) || ab[1].equals(me)))
                scores.putInt(ab[0].equals(me) ? ab[1] : ab[0], data.scores.getInt(k));
        }
        r.put("scores", scores);
        // Accusés de lecture de mes messages : « X|moi » = ce que X a lu de moi.
        CompoundTag reads = new CompoundTag(), all = data.gram.getCompound("reads");
        for (String k : all.getAllKeys()) {
            String[] ab = k.split("\\|");
            if (ab.length == 2 && ab[1].equals(me)) reads.put(ab[0], all.getCompound(k).copy());
        }
        r.put("reads", reads);
        CompoundTag names = new CompoundTag();
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) {
            var inv = o.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                String n = PhoneItem.number(inv.getItem(i));
                if (!n.isEmpty()) names.putString(n, com.minephone.compat.Names.of(o));
            }
        }
        for (String n : data.sims.getAllKeys())
            if (data.sims.getCompound(n).getBoolean("virt")) names.putString(n, data.sims.getCompound(n).getString("name"));
        r.put("online", names);
        send(p, "sync", r);
        ServerGroups.sendList(p.server, "msg", me);
    }

    @SuppressWarnings("unused")
    private static LongTag unusedLong() { return LongTag.valueOf(0); }
}
