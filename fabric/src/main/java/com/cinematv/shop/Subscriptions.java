package com.cinematv.shop;

import com.cinematv.compat.Cal;
import com.cinematv.compat.Eco;
import com.cinematv.item.SubscriptionCardItem;
import com.cinematv.item.TicketItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Abonnements en cours. À chaque échéance, le prix est prélevé sur le compte du titulaire et versé au gérant ;
 * sans provision (ou après résiliation), l'abonnement s'arrête à la fin de la période payée.
 */
public class Subscriptions extends SavedData {
    public static final class Sub {
        public String id, company = "", playerName = "", ownerName = "";
        public UUID player, owner;
        public long price, paidUntil;
        public int days;
        public boolean active = true;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Id", id);
            t.putString("Company", company);
            t.putString("PlayerName", playerName);
            t.putString("OwnerName", ownerName);
            t.putUUID("Player", player);
            if (owner != null) t.putUUID("Owner", owner);
            t.putLong("Price", price);
            t.putLong("PaidUntil", paidUntil);
            t.putInt("Days", days);
            t.putBoolean("Active", active);
            return t;
        }

        static Sub load(CompoundTag t) {
            Sub s = new Sub();
            s.id = t.getString("Id");
            s.company = t.getString("Company");
            s.playerName = t.getString("PlayerName");
            s.ownerName = t.getString("OwnerName");
            s.player = t.getUUID("Player");
            s.owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
            s.price = t.getLong("Price");
            s.paidUntil = t.getLong("PaidUntil");
            s.days = Math.max(1, t.getInt("Days"));
            s.active = t.getBoolean("Active");
            return s;
        }
    }

    private final Map<String, Sub> subs = new LinkedHashMap<>();

    public static Subscriptions get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(Subscriptions::load, Subscriptions::new, "cinematv_subscriptions");
    }

    static Subscriptions load(CompoundTag t) {
        Subscriptions d = new Subscriptions();
        for (Tag x : t.getList("Subs", Tag.TAG_COMPOUND)) {
            Sub s = Sub.load((CompoundTag) x);
            d.subs.put(s.id, s);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Sub s : subs.values()) l.add(s.save());
        t.put("Subs", l);
        return t;
    }

    public Sub find(String id) {
        return id == null || id.isEmpty() ? null : subs.get(id);
    }

    public Sub create(ServerPlayer p, UUID owner, String ownerName, String company, long price, int days, long now) {
        Sub s = new Sub();
        s.id = UUID.randomUUID().toString();
        s.player = p.getUUID();
        s.playerName = p.getName().getString();
        s.owner = owner;
        s.ownerName = ownerName;
        s.company = company;
        s.price = price;
        s.days = days;
        s.paidUntil = now + days * 24000L;
        subs.put(s.id, s);
        setDirty();
        return s;
    }

    /** Une carte d'abonnement est valable si son abonnement est payé jusqu'à maintenant. */
    public static boolean valid(MinecraftServer server, ItemStack card, long now) {
        Sub s = get(server).find(SubscriptionCardItem.subId(card));
        return s != null && now < s.paidUntil;
    }

    /** Vérifié toutes les 10 s : prélèvements arrivés à échéance. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 200 != 0) return;
        Subscriptions d = get(server);
        long now = server.overworld().getDayTime();
        for (Sub s : d.subs.values().toArray(new Sub[0])) {
            if (now < s.paidUntil) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(s.player);
            if (!s.active) {
                // Fin de la dernière période payée : on oublie l'abonnement au bout de 30 jours
                if (now - s.paidUntil > 30 * 24000L) {
                    d.subs.remove(s.id);
                    d.setDirty();
                }
                continue;
            }
            String label = "Abonnement " + s.company;
            if (Eco.debit(s.player, s.price, label)) {
                Eco.credit(s.owner, s.ownerName, s.price, label + " (" + s.playerName + ")");
                s.paidUntil += s.days * 24000L;
                if (s.paidUntil <= now) s.paidUntil = now + s.days * 24000L;
                if (p != null) {
                    p.displayClientMessage(Component.literal("§b💳 Abonnement " + s.company + " renouvelé : " + Eco.format(s.price)
                            + " prélevés, valable jusqu'au " + Cal.full(s.paidUntil)), false);
                    refreshCards(p, s);
                }
            } else {
                s.active = false;
                if (p != null) p.displayClientMessage(Component.literal("§c💳 Prélèvement de l'abonnement " + s.company
                        + " refusé (solde insuffisant) : abonnement suspendu."), false);
            }
            d.setDirty();
        }
    }

    /** Met à jour la date de fin affichée sur les cartes du joueur. */
    public static void refreshCards(ServerPlayer p, Sub s) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it.getItem() instanceof SubscriptionCardItem && s.id.equals(SubscriptionCardItem.subId(it))) TicketItem.setUntil(it, s.paidUntil);
        }
    }
}
