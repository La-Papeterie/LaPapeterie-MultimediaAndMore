package com.minephone.skills;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Compétences, soif, envie d'aller aux toilettes et livres lus de chaque joueur (sauvegarde du monde). */
public class SkillData extends SavedData {
    private static final String NAME = "multimedia_skills";
    private CompoundTag players = new CompoundTag();

    public static SkillData get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(SkillData::load, SkillData::new, NAME);
    }

    static SkillData load(CompoundTag t) {
        SkillData d = new SkillData();
        d.players = t.getCompound("players");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("players", players);
        return t;
    }

    public CompoundTag of(UUID id) {
        String k = id.toString();
        if (!players.contains(k)) {
            CompoundTag p = new CompoundTag();
            p.putFloat("thirst", 100);
            p.putFloat("bladder", 0);
            players.put(k, p);
        }
        setDirty();
        return players.getCompound(k);
    }

    public double xp(UUID id, Skill s) {
        return of(id).getCompound("xp").getDouble(s.key());
    }

    /** Ajoute de l'XP ; renvoie le nouveau niveau si on vient de monter, sinon -1. */
    public int add(UUID id, Skill s, double amount) {
        CompoundTag p = of(id), xp = p.getCompound("xp");
        double before = xp.getDouble(s.key()), after = before + amount;
        xp.putDouble(s.key(), after);
        p.put("xp", xp);
        int l0 = Skill.level(before), l1 = Skill.level(after);
        return l1 > l0 ? l1 : -1;
    }
}
