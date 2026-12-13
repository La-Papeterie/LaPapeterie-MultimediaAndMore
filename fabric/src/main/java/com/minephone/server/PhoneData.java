package com.minephone.server;

import com.minephone.MinePhone;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/**
 * Tout l'opérateur téléphonique du serveur : cartes SIM, contacts, messages, journal d'appels,
 * galeries photo, snaps et stories MineChats. Les photos elles-mêmes sont des fichiers JPEG
 * dans le dossier du monde (minephone_photos/).
 */
public class PhoneData extends SavedData {
    private static final String NAME = "multimedia";
    public static final int MAX_MSGS = 4000;
    public static final long STORY_LIFE = 24L * 3600 * 1000;

    public CompoundTag sims = new CompoundTag();
    public CompoundTag contacts = new CompoundTag();
    public ListTag msgs = new ListTag();
    public ListTag calls = new ListTag();
    public CompoundTag gallery = new CompoundTag();
    public ListTag snaps = new ListTag();
    public ListTag stories = new ListTag();
    public CompoundTag scores = new CompoundTag();
    public CompoundTag gram = new CompoundTag();
    public CompoundTag eco = new CompoundTag();
    public long nextId = 1;
    private Path photoDir;
    private final Random rnd = new Random();

    public static PhoneData get(MinecraftServer server) {
        PhoneData d = server.overworld().getDataStorage().computeIfAbsent(PhoneData::load, PhoneData::new, NAME);
        if (d.photoDir == null) d.photoDir = server.getWorldPath(LevelResource.ROOT).resolve("minephone_photos");
        return d;
    }

    public static PhoneData load(CompoundTag t) {
        PhoneData d = new PhoneData();
        d.sims = t.getCompound("sims");
        d.contacts = t.getCompound("contacts");
        d.msgs = t.getList("msgs", Tag.TAG_COMPOUND);
        d.calls = t.getList("calls", Tag.TAG_COMPOUND);
        d.gallery = t.getCompound("gallery");
        d.snaps = t.getList("snaps", Tag.TAG_COMPOUND);
        d.stories = t.getList("stories", Tag.TAG_COMPOUND);
        d.scores = t.getCompound("scores");
        d.gram = t.getCompound("gram");
        d.eco = t.getCompound("eco");
        d.nextId = Math.max(1, t.getLong("nextId"));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("sims", sims);
        t.put("contacts", contacts);
        t.put("msgs", msgs);
        t.put("calls", calls);
        t.put("gallery", gallery);
        t.put("snaps", snaps);
        t.put("stories", stories);
        t.put("scores", scores);
        t.put("gram", gram);
        t.put("eco", eco);
        t.putLong("nextId", nextId);
        return t;
    }

    public long id() {
        setDirty();
        return nextId++;
    }

    // ---------- SIM ----------

    /** Crée une nouvelle ligne : numéro unique 06/07 + 8 chiffres, PIN 4 chiffres, PUK 8 chiffres. */
    public CompoundTag newSim() {
        String num;
        do {
            StringBuilder sb = new StringBuilder(rnd.nextBoolean() ? "06" : "07");
            for (int i = 0; i < 8; i++) sb.append(rnd.nextInt(10));
            num = sb.toString();
        } while (sims.contains(num));
        CompoundTag s = new CompoundTag();
        s.putString("pin", String.format("%04d", rnd.nextInt(10000)));
        s.putString("puk", String.format("%08d", rnd.nextInt(100_000_000)));
        sims.put(num, s);
        setDirty();
        CompoundTag item = s.copy();
        item.putString("num", num);
        return item;
    }

    public CompoundTag sim(String num) {
        return sims.contains(num) ? sims.getCompound(num) : null;
    }

    public boolean exists(String num) {
        return sims.contains(num);
    }

    // ---------- Contacts ----------

    public CompoundTag contactsOf(String num) {
        if (!contacts.contains(num)) contacts.put(num, new CompoundTag());
        return contacts.getCompound(num);
    }

    // ---------- Galerie ----------

    public long[] galleryOf(String num) {
        return gallery.getLongArray(num);
    }

    public void addToGallery(String num, long pid) {
        long[] old = galleryOf(num);
        long[] n = new long[old.length + 1];
        System.arraycopy(old, 0, n, 0, old.length);
        n[old.length] = pid;
        gallery.putLongArray(num, n);
        setDirty();
    }

    public void removeFromGallery(String num, long pid) {
        gallery.putLongArray(num, java.util.Arrays.stream(galleryOf(num)).filter(p -> p != pid).toArray());
        setDirty();
    }

    // ---------- Photos (fichiers) ----------

    public long storePhoto(byte[] jpeg) {
        long pid = Math.abs(rnd.nextLong() % 1_000_000_000_000L) + 1;
        try {
            Files.createDirectories(photoDir);
            Files.write(photoDir.resolve(pid + ".jpg"), jpeg);
        } catch (IOException e) {
            MinePhone.LOGGER.error("Photo non enregistrée", e);
            return -1;
        }
        return pid;
    }

    public byte[] photo(long pid) {
        try {
            Path p = photoDir.resolve(pid + ".jpg");
            return Files.exists(p) ? Files.readAllBytes(p) : null;
        } catch (IOException e) {
            return null;
        }
    }

    // ---------- Messages ----------

    public CompoundTag addMsg(String from, String to, String type, String text, long pid) {
        CompoundTag m = new CompoundTag();
        m.putLong("id", id());
        m.putString("f", from);
        m.putString("t", to);
        m.putString("ty", type);
        m.putString("tx", text);
        m.putLong("p", pid);
        m.putLong("ts", System.currentTimeMillis());
        msgs.add(m);
        while (msgs.size() > MAX_MSGS) msgs.remove(0);
        setDirty();
        return m;
    }

    public void addCall(String from, String to, String status, int seconds) {
        CompoundTag c = new CompoundTag();
        c.putString("f", from);
        c.putString("t", to);
        c.putString("st", status);
        c.putInt("dur", seconds);
        c.putLong("ts", System.currentTimeMillis());
        calls.add(c);
        while (calls.size() > 1000) calls.remove(0);
        setDirty();
    }

    public void addScore(String a, String b) {
        String k = a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
        scores.putInt(k, scores.getInt(k) + 1);
        setDirty();
    }

    public int score(String a, String b) {
        return scores.getInt(a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a);
    }

    public void pruneStories() {
        long now = System.currentTimeMillis();
        stories.removeIf(t -> now - ((CompoundTag) t).getLong("ts") > STORY_LIFE);
    }
}
