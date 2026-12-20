package com.minephone.server;

import com.minephone.block.BoxBlockEntity;
import com.minephone.block.ComputerBlockEntity;
import com.minephone.network.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Wi-Fi : recherche des box à portée, connexion avec la clé, état de connexion des ordinateurs,
 * administration de la box (192.1.1.18), envoi de photos du téléphone vers un PC du même réseau.
 */
public final class ServerWifi {
    private ServerWifi() {}

    static void send(ServerPlayer p, String a, CompoundTag t) {
        t.putString("a", a);
        Net.toPlayer(p, t);
    }

    static void msg(ServerPlayer p, String text) {
        CompoundTag t = new CompoundTag();
        t.putString("text", text);
        t.putString("app", "settings");
        send(p, "eco_msg", t);
    }

    public static BoxBlockEntity box(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof BoxBlockEntity b ? b : null;
    }

    static boolean inRange(BlockPos a, BlockPos b) {
        return a.distSqr(b) <= (double) BoxBlockEntity.RANGE * BoxBlockEntity.RANGE;
    }

    /** L'ordinateur est-il connecté (box présente, à portée, clé inchangée) ? */
    public static BoxBlockEntity pcBox(Level level, ComputerBlockEntity pc) {
        CompoundTag w = pc.data.getCompound("wifi");
        if (!w.contains("box")) return null;
        BlockPos bp = BlockPos.of(w.getLong("box"));
        BoxBlockEntity b = box(level, bp);
        if (b == null || !inRange(bp, pc.getBlockPos()) || b.gen != w.getInt("gen")) return null;
        return b;
    }

    /** L'imprimante est-elle connectée (box présente, à portée, clé inchangée) ? */
    public static BoxBlockEntity printerBox(Level level, com.minephone.block.PrinterBlock.Entity pr) {
        CompoundTag w = pr.wifi;
        if (!w.contains("box")) return null;
        BlockPos bp = BlockPos.of(w.getLong("box"));
        BoxBlockEntity b = box(level, bp);
        if (b == null || !inRange(bp, pr.getBlockPos()) || b.gen != w.getInt("gen")) return null;
        return b;
    }

    private static com.minephone.block.PrinterBlock.Entity printer(ServerPlayer p, CompoundTag t) {
        if (!t.contains("printer")) return null;
        BlockPos pos = BlockPos.of(t.getLong("printer"));
        if (p.distanceToSqr(pos.getCenter()) > 100) return null;
        return p.level().getBlockEntity(pos) instanceof com.minephone.block.PrinterBlock.Entity e ? e : null;
    }

    /** Box du réseau de l'appareil qui imprime : PC ({@code pc}) ou téléphone ({@code box}). */
    private static BoxBlockEntity senderBox(ServerPlayer p, CompoundTag t, ComputerBlockEntity pc) {
        if (pc != null) return pcBox(p.level(), pc);
        BlockPos bp = BlockPos.of(t.getLong("box"));
        BoxBlockEntity b = box(p.level(), bp);
        return b != null && inRange(bp, p.blockPosition()) ? b : null;
    }

    /** Imprimantes chargées et connectées à cette box. */
    static java.util.List<com.minephone.block.PrinterBlock.Entity> printers(Level level, BoxBlockEntity b) {
        var out = new java.util.ArrayList<com.minephone.block.PrinterBlock.Entity>();
        for (GlobalPos gp : com.minephone.block.PrinterBlock.LOADED)
            if (gp.dimension() == level.dimension() && level.getBlockEntity(gp.pos()) instanceof com.minephone.block.PrinterBlock.Entity e && printerBox(level, e) == b)
                out.add(e);
        return out;
    }

    public static String pcName(ComputerBlockEntity pc) {
        String n = pc.data.getString("name");
        return n.isEmpty() ? "PORTABLE-" + Math.abs(pc.getBlockPos().hashCode() % 9999) : n;
    }

    private static ComputerBlockEntity pc(ServerPlayer p, CompoundTag t) {
        if (!t.contains("pc")) return null;
        BlockPos pos = BlockPos.of(t.getLong("pc"));
        if (p.distanceToSqr(pos.getCenter()) > 100) return null;
        return p.level().getBlockEntity(pos) instanceof ComputerBlockEntity c ? c : null;
    }

    private static void addClient(BoxBlockEntity b, String type, String name, long pos) {
        ListTag l = b.clients;
        l.removeIf(x -> ((CompoundTag) x).getString("name").equals(name) && ((CompoundTag) x).getString("type").equals(type));
        CompoundTag c = new CompoundTag();
        c.putString("type", type);
        c.putString("name", name);
        c.putLong("pos", pos);
        c.putLong("ts", System.currentTimeMillis());
        l.add(c);
        while (l.size() > 30) l.remove(0);
        b.setChanged();
    }

    public static void handle(ServerPlayer p, CompoundTag t) {
        Level level = p.level();
        String a = t.getString("a");
        ComputerBlockEntity pc = pc(p, t);
        var pr = printer(p, t);
        BlockPos from = pc != null ? pc.getBlockPos() : pr != null ? pr.getBlockPos() : p.blockPosition();
        switch (a) {
            case "wifi_scan" -> {
                ListTag list = new ListTag();
                for (GlobalPos gp : BoxBlockEntity.LOADED) {
                    if (gp.dimension() != level.dimension() || !inRange(gp.pos(), from)) continue;
                    BoxBlockEntity b = box(level, gp.pos());
                    if (b == null) continue;
                    CompoundTag e = new CompoundTag();
                    e.putLong("box", gp.pos().asLong());
                    e.putString("ssid", b.ssid);
                    e.putInt("signal", (int) Math.max(1, 4 - Math.sqrt(gp.pos().distSqr(from)) / (BoxBlockEntity.RANGE / 4.0)));
                    list.add(e);
                }
                CompoundTag r = new CompoundTag();
                r.put("list", list);
                r.putBoolean("pc", pc != null);
                send(p, "wifi_list", r);
            }
            case "wifi_join" -> {
                BlockPos bp = BlockPos.of(t.getLong("box"));
                BoxBlockEntity b = box(level, bp);
                if (b == null || !inRange(bp, from)) {
                    msg(p, "Réseau hors de portée");
                    return;
                }
                if (!b.key.equals(t.getString("key"))) {
                    msg(p, "Clé Wi-Fi incorrecte");
                    return;
                }
                CompoundTag r = new CompoundTag();
                r.putLong("box", bp.asLong());
                r.putString("ssid", b.ssid);
                r.putInt("gen", b.gen);
                if (pr != null) {
                    CompoundTag w = new CompoundTag();
                    w.putLong("box", bp.asLong());
                    w.putString("ssid", b.ssid);
                    w.putInt("gen", b.gen);
                    pr.wifi = w;
                    pr.setChanged();
                    addClient(b, "printer", "Imprimante-" + Math.abs(pr.getBlockPos().hashCode() % 9999), pr.getBlockPos().asLong());
                    r.putBoolean("printer", true);
                } else if (pc != null) {
                    CompoundTag w = new CompoundTag();
                    w.putLong("box", bp.asLong());
                    w.putString("ssid", b.ssid);
                    w.putInt("gen", b.gen);
                    pc.data.put("wifi", w);
                    pc.setChanged();
                    addClient(b, "pc", pcName(pc), pc.getBlockPos().asLong());
                    r.putBoolean("pc", true);
                } else {
                    addClient(b, "phone", "iPhone de " + com.minephone.compat.Names.of(p), 0);
                }
                msg(p, "Connecté à " + b.ssid);
                send(p, "wifi_ok", r);
            }
            case "wifi_leave" -> {
                if (pc != null) {
                    pc.data.remove("wifi");
                    pc.setChanged();
                    CompoundTag r = new CompoundTag();
                    r.putBoolean("pc", true);
                    send(p, "wifi_off", r);
                }
            }
            case "box_admin" -> {
                // Administration : seulement depuis un PC connecté à cette box, avec les identifiants.
                BoxBlockEntity b = pc == null ? null : pcBox(level, pc);
                CompoundTag r = new CompoundTag();
                if (b == null) {
                    r.putString("err", "Box injoignable : connecte d'abord ce PC à son Wi-Fi");
                    send(p, "box_info", r);
                    return;
                }
                if (!b.admin.equals(t.getString("id")) || !b.adminPass.equals(t.getString("pass"))) {
                    r.putString("err", "Identifiant ou mot de passe incorrect");
                    send(p, "box_info", r);
                    return;
                }
                if (t.getString("op").equals("set")) {
                    String ssid = t.getString("ssid").trim(), key = t.getString("key").trim();
                    String na = t.getString("newId").trim(), np = t.getString("newPass").trim();
                    if (!ssid.isEmpty() && ssid.length() <= 24) b.ssid = ssid;
                    if (!key.isEmpty() && !key.equals(b.key)) {
                        if (key.length() < 8) {
                            r.putString("err", "La clé Wi-Fi doit faire au moins 8 caractères");
                            send(p, "box_info", r);
                            return;
                        }
                        b.key = key;
                        b.gen++;
                        // ce PC reste connecté avec la nouvelle clé
                        CompoundTag w = pc.data.getCompound("wifi");
                        w.putInt("gen", b.gen);
                        w.putString("ssid", b.ssid);
                        pc.data.put("wifi", w);
                        pc.setChanged();
                    }
                    if (!na.isEmpty()) b.admin = na.length() > 24 ? na.substring(0, 24) : na;
                    if (!np.isEmpty()) b.adminPass = np.length() > 24 ? np.substring(0, 24) : np;
                    b.setChanged();
                    r.putString("ok", "Paramètres enregistrés");
                }
                r.putString("ssid", b.ssid);
                r.putString("key", b.key);
                r.putString("admin", b.admin);
                r.put("clients", b.clients.copy());
                r.putString("id", b.admin);
                r.putString("pass", b.adminPass);
                send(p, "box_info", r);
            }
            case "wifi_pcs" -> {
                // PC du même réseau que le téléphone
                BlockPos bp = BlockPos.of(t.getLong("box"));
                BoxBlockEntity b = box(level, bp);
                ListTag list = new ListTag();
                if (b != null && inRange(bp, p.blockPosition())) {
                    for (Tag x : b.clients) {
                        CompoundTag c = (CompoundTag) x;
                        if (!c.getString("type").equals("pc")) continue;
                        BlockPos cp = BlockPos.of(c.getLong("pos"));
                        if (level.getBlockEntity(cp) instanceof ComputerBlockEntity cpc && pcBox(level, cpc) == b) {
                            CompoundTag e = new CompoundTag();
                            e.putString("name", pcName(cpc));
                            e.putLong("pos", cp.asLong());
                            list.add(e);
                        }
                    }
                }
                CompoundTag r = new CompoundTag();
                r.put("list", list);
                send(p, "wifi_pcs", r);
            }
            case "wifi_share" -> {
                BlockPos bp = BlockPos.of(t.getLong("box")), cp = BlockPos.of(t.getLong("to"));
                BoxBlockEntity b = box(level, bp);
                if (b == null || !inRange(bp, p.blockPosition()) || !(level.getBlockEntity(cp) instanceof ComputerBlockEntity cpc)
                        || pcBox(level, cpc) != b) {
                    msg(p, "Ordinateur injoignable sur ce réseau");
                    return;
                }
                long[] old = cpc.data.getLongArray("photos");
                long pid = t.getLong("pid");
                for (long o : old) if (o == pid) {
                    msg(p, "Photo déjà sur " + pcName(cpc));
                    return;
                }
                long[] n = new long[old.length + 1];
                System.arraycopy(old, 0, n, 0, old.length);
                n[old.length] = pid;
                cpc.data.putLongArray("photos", n);
                cpc.setChanged();
                msg(p, "Photo envoyée à " + pcName(cpc));
            }
            case "print" -> {
                BoxBlockEntity b = senderBox(p, t, pc);
                if (b == null) {
                    msg(p, "Connecte-toi d'abord au Wi-Fi de la box");
                    return;
                }
                com.minephone.block.PrinterBlock.Entity target = null;
                for (var e : printers(level, b))
                    if (target == null || e.getBlockPos().asLong() == t.getLong("printer")) target = e; // l'imprimante choisie, sinon la première
                if (target == null) {
                    msg(p, "Aucune imprimante sur le réseau " + b.ssid);
                    return;
                }
                boolean photo = t.getString("kind").equals("photo");
                var item = new net.minecraft.world.item.ItemStack(photo ? com.minephone.MinePhone.PRINT_PHOTO.get() : com.minephone.MinePhone.PRINT_PAGE.get());
                CompoundTag it = item.getOrCreateTag();
                String title = t.getString("title");
                if (title.length() > 40) title = title.substring(0, 40);
                it.putString("title", title);
                it.putString("from", p.getGameProfile().getName());
                if (photo) it.putLong("pid", t.getLong("pid"));
                else {
                    String text = t.getString("text");
                    it.putString("text", text.length() > 4000 ? text.substring(0, 4000) : text);
                }
                if (t.getBoolean("bw")) it.putBoolean("bw", true);
                if (!title.isEmpty()) item.setHoverName(net.minecraft.network.chat.Component.literal(title).withStyle(st -> st.withItalic(false)));
                int copies = Math.max(1, Math.min(16, t.getInt("copies")));
                for (int i = 0; i < copies; i++) target.print(item.copy()); // chaque feuille sort à son tour, avec l'animation et les bruits
                target.setChanged();
                msg(p, "Impression envoyée : " + copies + " × " + (photo ? "photo" : "document") + (t.getBoolean("bw") ? " (N&B)" : ""));
            }
            case "wifi_printers" -> {
                BoxBlockEntity b = senderBox(p, t, pc);
                net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
                if (b != null) for (var e : printers(level, b)) {
                    CompoundTag x = new CompoundTag();
                    BlockPos bp = e.getBlockPos();
                    x.putLong("pos", bp.asLong());
                    x.putString("name", "Imprimante " + bp.getX() + " " + bp.getY() + " " + bp.getZ());
                    x.putInt("queued", e.queueSize());
                    x.putString("ssid", b.ssid);
                    l.add(x);
                }
                CompoundTag r = new CompoundTag();
                r.put("list", l);
                send(p, "wifi_printers", r);
            }
            case "pc_photos" -> {
                if (pc == null) return;
                CompoundTag r = new CompoundTag();
                r.putLongArray("photos", pc.data.getLongArray("photos"));
                send(p, "pc_photos", r);
            }
            case "pc_photo_import" -> {
                // image importée depuis l'ordinateur réel du joueur (JPEG déjà réduit côté client)
                if (pc == null) return;
                byte[] img = t.getByteArray("img");
                if (img.length < 100 || img.length > 64000) return;
                long pid = PhoneData.get(p.server).storePhoto(img);
                if (pid < 0) return;
                long[] old = pc.data.getLongArray("photos");
                long[] n = java.util.Arrays.copyOf(old, old.length + 1);
                n[old.length] = pid;
                pc.data.putLongArray("photos", n);
                pc.setChanged();
                CompoundTag r = new CompoundTag();
                r.putLongArray("photos", n);
                send(p, "pc_photos", r);
                if (t.getBoolean("wall")) {
                    CompoundTag w = new CompoundTag();
                    w.putLong("pid", pid);
                    send(p, "pc_wall_photo", w);
                }
            }
            case "pc_photo_del" -> {
                if (pc == null) return;
                long pid = t.getLong("pid");
                pc.data.putLongArray("photos", java.util.Arrays.stream(pc.data.getLongArray("photos")).filter(x -> x != pid).toArray());
                pc.setChanged();
                CompoundTag r = new CompoundTag();
                r.putLongArray("photos", pc.data.getLongArray("photos"));
                send(p, "pc_photos", r);
            }
            default -> {}
        }
    }
}
