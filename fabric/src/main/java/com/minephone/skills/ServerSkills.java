package com.minephone.skills;

import com.minephone.network.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Gains de compétences, soif et vessie, séances de sport, bonus appliqués, synchro du HUD. */
public final class ServerSkills {
    private ServerSkills() {}

    /** Séance de sport en cours : machine, type, ancrage, début ; phase du mouvement et compteur pilotés par le joueur. */
    public static final class Gym {
        final BlockPos pos;
        final String type;
        final Vec3 anchor;
        final long start;
        float phase;
        int count;
        long lastRep, lastPunch;
        boolean dirty, left;
        final float yaw;

        Gym(BlockPos pos, String type, Vec3 anchor, float yaw, long start) {
            this.pos = pos;
            this.type = type;
            this.anchor = anchor;
            this.yaw = yaw;
            this.start = start;
        }
    }

    static final Map<UUID, Gym> GYM = new HashMap<>();
    private static final Map<UUID, Integer> JUMPS = new HashMap<>();
    private static final Map<UUID, Long> CHAT_CD = new HashMap<>(), BLADDER_MSG = new HashMap<>();
    private static final UUID ATK = UUID.fromString("6c1c3b9e-1b0a-4a51-9b51-0f6d2b1e5a01"), SPD = UUID.fromString("6c1c3b9e-1b0a-4a51-9b51-0f6d2b1e5a02"),
            HP = UUID.fromString("6c1c3b9e-1b0a-4a51-9b51-0f6d2b1e5a03");

    public static void register() {
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer p)) return;
            float hard = state.getDestroySpeed(level, pos);
            gain(p, Skill.FORCE, hard >= 1.5f ? 2 : hard >= 0.5f ? 1 : 0.3);
        });
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.CHAT_MESSAGE.register((msg, p, params) -> {
            long now = p.server.getTickCount();
            if (now - CHAT_CD.getOrDefault(p.getUUID(), -1000L) < 200) return; // 10 s entre deux gains
            boolean someone = p.serverLevel().players().stream().anyMatch(o -> o != p && o.distanceToSqr(p) < 144);
            if (!someone) return;
            CHAT_CD.put(p.getUUID(), now);
            gain(p, Skill.SOCIABILITE, 3);
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> stopGym(h.player, false));
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> {
            if (alive) return; // retour de l'End
            CompoundTag data = SkillData.get(p.server).of(p.getUUID());
            data.putFloat("thirst", 100); // comme la faim : sinon un mort de soif remourrait aussitôt
            data.putFloat("bladder", 0);
        });
    }

    public static void gain(ServerPlayer p, Skill s, double amount) {
        if (amount <= 0) return;
        int up = SkillData.get(p.server).add(p.getUUID(), s, amount);
        if (up > 0) {
            p.displayClientMessage(Component.literal("⬆ " + s.label + " : niveau " + up).withStyle(ChatFormatting.GOLD), true);
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.12f, 1.4f);
            applyBonuses(p);
        }
    }

    public static int level(ServerPlayer p, Skill s) {
        return Skill.level(SkillData.get(p.server).xp(p.getUUID(), s));
    }

    // ------------------------------------------------ boucle serveur

    public static void tick(MinecraftServer s) {
        long t = s.getTickCount();
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            Gym g = GYM.get(p.getUUID());
            if (g != null) gymTick(p, g, t);
            drinkCheck(p);
            if (t % 20 != 0) continue;
            if (p.isCreative() || p.isSpectator()) {
                sync(p);
                continue;
            }
            SkillData d = SkillData.get(s);
            CompoundTag data = d.of(p.getUUID());
            // gains passifs
            if (p.isSprinting() && g == null) gain(p, Skill.ENDURANCE, 1);
            if (p.isSwimming()) gain(p, Skill.AGILITE, 0.8);
            int jumps = p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP));
            Integer last = JUMPS.put(p.getUUID(), jumps);
            if (last != null && jumps > last) gain(p, Skill.AGILITE, Math.min(5, jumps - last) * 0.4);
            // soif : plus vite en courant, au Nether ou pendant le sport ; l'endurance la ralentit
            float endu = level(p, Skill.ENDURANCE) / 100f;
            float rate = 0.05f * (p.isSprinting() || g != null ? 2.5f : 1f) * (p.level().dimension() == net.minecraft.world.level.Level.NETHER ? 2f : 1f) * (1 - 0.4f * endu);
            float thirst = Math.max(0, data.getFloat("thirst") - rate);
            float bladder = Math.min(100, data.getFloat("bladder") + 0.035f);
            data.putFloat("thirst", thirst);
            data.putFloat("bladder", bladder);
            if (thirst <= 0 && t % 80 == 0) p.hurt(p.damageSources().starve(), 1);
            if (thirst < 15) p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, true, false));
            if (bladder >= 90) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, bladder >= 100 ? 1 : 0, true, false));
                if (t - BLADDER_MSG.getOrDefault(p.getUUID(), -10000L) > 600) {
                    BLADDER_MSG.put(p.getUUID(), t);
                    p.displayClientMessage(Component.literal("Tu as une envie pressante : trouve des toilettes !").withStyle(ChatFormatting.YELLOW), true);
                }
            }
            if (t % 100 == 0) applyBonuses(p);
            sync(p);
        }
    }

    private static final Map<UUID, Integer> USING = new HashMap<>();

    /** Boire une bouteille d'eau ou du lait (ou une potion) : soif en moins, vessie en plus. */
    private static void drinkCheck(ServerPlayer p) {
        if (!p.isUsingItem()) {
            USING.remove(p.getUUID());
            return;
        }
        var it = p.getUseItem();
        boolean water = it.is(Items.POTION), milk = it.is(Items.MILK_BUCKET);
        if (!water && !milk) return;
        if (p.getUseItemRemainingTicks() == 1 && USING.put(p.getUUID(), 1) == null) {
            boolean plain = water && PotionUtils.getPotion(it) == Potions.WATER;
            drink(p, plain ? 35 : 20, milk ? 12 : 10);
        }
    }

    public static void drink(ServerPlayer p, float thirst, float bladder) {
        CompoundTag data = SkillData.get(p.server).of(p.getUUID());
        data.putFloat("thirst", Math.min(100, data.getFloat("thirst") + thirst));
        data.putFloat("bladder", Math.min(100, data.getFloat("bladder") + bladder));
        sync(p);
    }

    /** Toilettes : la vessie se vide. */
    public static boolean relieve(ServerPlayer p) {
        CompoundTag data = SkillData.get(p.server).of(p.getUUID());
        if (data.getFloat("bladder") < 10) return false;
        data.putFloat("bladder", 0);
        sync(p);
        return true;
    }

    // ------------------------------------------------ bonus des compétences

    static void applyBonuses(ServerPlayer p) {
        set(p.getAttribute(Attributes.ATTACK_DAMAGE), ATK, "Force", level(p, Skill.FORCE) * 0.03, AttributeModifier.Operation.ADDITION);
        set(p.getAttribute(Attributes.MOVEMENT_SPEED), SPD, "Agilité", level(p, Skill.AGILITE) * 0.0008, AttributeModifier.Operation.MULTIPLY_BASE);
        set(p.getAttribute(Attributes.MAX_HEALTH), HP, "Endurance", Math.floor(level(p, Skill.ENDURANCE) / 10.0) * 2, AttributeModifier.Operation.ADDITION);
    }

    private static void set(AttributeInstance a, UUID id, String name, double v, AttributeModifier.Operation op) {
        if (a == null) return;
        AttributeModifier m = a.getModifier(id);
        if (m != null && m.getAmount() == v) return;
        if (m != null) a.removeModifier(id);
        if (v != 0) a.addTransientModifier(new AttributeModifier(id, "Compétence " + name, v, op));
    }

    // ------------------------------------------------ salle de sport

    public static void startGym(ServerPlayer p, BlockPos pos, String type, Vec3 anchor, float yaw) {
        if (GYM.containsKey(p.getUUID())) {
            stopGym(p, true);
            return;
        }
        for (Gym g : GYM.values())
            if (g.pos.equals(pos)) {
                p.displayClientMessage(Component.literal("La machine est déjà utilisée"), true);
                return;
            }
        if (SkillData.get(p.server).of(p.getUUID()).getFloat("thirst") < 5) {
            p.displayClientMessage(Component.literal("Tu as trop soif pour faire du sport : bois de l'eau"), true);
            return;
        }
        GYM.put(p.getUUID(), new Gym(pos, type, anchor, yaw, p.server.getTickCount()));
        p.setNoGravity(true); // tenu en place pendant la séance (sinon il retombe et saute en boucle)
        p.setDeltaMovement(Vec3.ZERO);
        p.teleportTo(p.serverLevel(), anchor.x, anchor.y, anchor.z, yaw, 0);
        broadcast(p.server);
    }

    public static void stopGym(ServerPlayer p, boolean msg) {
        Gym g = GYM.remove(p.getUUID());
        if (g == null) return;
        p.setNoGravity(false);
        if (msg) p.displayClientMessage(Component.literal("Séance terminée : " + g.count + (g.type.equals("bag") ? " coups" : g.type.equals("treadmill") ? " s de course" : " répétitions")), true);
        // on se relève à côté de la machine
        BlockPos out = g.pos.relative(p.level().getBlockState(g.pos).getValue(GymBlock.FACING), g.type.equals("bench") ? 2 : 1);
        if (!g.type.equals("treadmill")) p.teleportTo(p.serverLevel(), out.getX() + 0.5, out.getY(), out.getZ() + 0.5, p.getYRot(), p.getXRot());
        broadcast(p.server);
    }

    /** Commandes du joueur pendant la séance (clic droit / gauche), envoyées par le client : phase 0..1, répétition, coup. */
    public static void input(ServerPlayer p, CompoundTag t) {
        Gym g = GYM.get(p.getUUID());
        if (g == null) return;
        long now = p.server.getTickCount();
        g.phase = net.minecraft.util.Mth.clamp(t.getFloat("phase"), 0, 1);
        g.dirty = true;
        if (t.getBoolean("rep") && now - g.lastRep >= 14 && (g.type.equals("pullup") || g.type.equals("bench"))) {
            g.lastRep = now;
            g.count++;
            if (g.type.equals("pullup")) {
                gain(p, Skill.FORCE, 5);
                gain(p, Skill.AGILITE, 3);
            } else {
                gain(p, Skill.FORCE, 6);
                p.level().playSound(null, g.pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5f, 0.7f);
            }
            p.causeFoodExhaustion(0.5f);
            thirst(p, 0.4f);
        }
        if (t.getBoolean("punch") && now - g.lastPunch >= 3 && g.type.equals("bag")) {
            g.lastPunch = now;
            g.left = t.getBoolean("left");
            g.count++;
            gain(p, Skill.FORCE, 1.2);
            p.level().playSound(null, g.pos, SoundEvents.WOOL_HIT, SoundSource.BLOCKS, 1f, 0.6f + p.getRandom().nextFloat() * 0.25f);
            p.level().playSound(null, g.pos, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.35f, 0.8f);
            p.causeFoodExhaustion(0.15f);
            thirst(p, 0.1f);
        }
    }

    private static void thirst(ServerPlayer p, float v) {
        CompoundTag d = SkillData.get(p.server).of(p.getUUID());
        d.putFloat("thirst", Math.max(0, d.getFloat("thirst") - v));
    }

    private static void gymTick(ServerPlayer p, Gym g, long t) {
        boolean gone = !(p.level().getBlockState(g.pos).getBlock() instanceof GymBlock);
        if (p.isShiftKeyDown() || p.isDeadOrDying() || gone) {
            stopGym(p, true);
            return;
        }
        if (p.position().distanceToSqr(g.anchor) > 0.25) p.teleportTo(p.serverLevel(), g.anchor.x, g.anchor.y, g.anchor.z, p.getYRot(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        if (g.type.equals("treadmill") && (t - g.start) % 20 == 19 && g.phase > 0.05f) {
            gain(p, Skill.ENDURANCE, 6 * g.phase);
            p.causeFoodExhaustion(0.4f * g.phase);
            g.count++;
        }
        if (g.dirty && t % 3 == 0) {
            g.dirty = false;
            broadcast(p.server);
        }
    }

    static void broadcast(MinecraftServer s) {
        CompoundTag t = new CompoundTag(), m = new CompoundTag();
        t.putString("a", "gym_states");
        GYM.forEach((id, g) -> {
            CompoundTag e = new CompoundTag();
            e.putString("type", g.type);
            e.putLong("pos", g.pos.asLong());
            e.putFloat("yaw", g.yaw);
            e.putDouble("x", g.anchor.x);
            e.putDouble("y", g.anchor.y);
            e.putDouble("z", g.anchor.z);
            e.putBoolean("left", g.left);
            e.putFloat("phase", g.phase);
            e.putInt("count", g.count);
            m.put(id.toString(), e);
        });
        t.put("states", m);
        for (ServerPlayer p : s.getPlayerList().getPlayers()) Net.toPlayer(p, t.copy());
    }

    public static void join(ServerPlayer p) {
        if (!GYM.containsKey(p.getUUID())) p.setNoGravity(false); // séance coupée par un arrêt du serveur
        broadcast(p.server);
        applyBonuses(p);
        sync(p);
    }

    static void sync(ServerPlayer p) {
        SkillData d = SkillData.get(p.server);
        CompoundTag data = d.of(p.getUUID()), t = new CompoundTag();
        t.putString("a", "skills");
        t.put("xp", data.getCompound("xp").copy());
        t.putFloat("thirst", data.getFloat("thirst"));
        t.putFloat("bladder", data.getFloat("bladder"));
        t.putInt("books", data.getList("books", 8).size());
        Net.toPlayer(p, t);
    }

    // ------------------------------------------------ lecture

    /** Bibliothèque (10 étagères à 4 blocs) ou école (un pupitre à 5 blocs). */
    public static boolean placeToStudy(ServerPlayer p) {
        BlockPos c = p.blockPosition();
        int shelves = 0;
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 3, 5))) {
            var st = p.level().getBlockState(b);
            if (st.getBlock() instanceof DeskBlock) return true;
            if (st.is(Blocks.BOOKSHELF) || st.is(Blocks.CHISELED_BOOKSHELF) || st.is(Blocks.LECTERN)) shelves++;
        }
        return shelves >= 10;
    }

    /** Livre fini : beaucoup d'XP la première fois, un peu ensuite. */
    public static void bookRead(ServerPlayer p, String book) {
        CompoundTag data = SkillData.get(p.server).of(p.getUUID());
        var list = data.getList("books", 8);
        boolean first = list.stream().noneMatch(x -> x.getAsString().equals(book));
        if (first) list.add(net.minecraft.nbt.StringTag.valueOf(book));
        data.put("books", list);
        gain(p, Skill.INTELLIGENCE, first ? 120 : 12);
        p.displayClientMessage(Component.literal(first ? "Livre terminé : tu as appris beaucoup de choses !" : "Révision terminée").withStyle(ChatFormatting.AQUA), true);
    }
}
