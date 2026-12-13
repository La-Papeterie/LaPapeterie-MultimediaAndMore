package com.cinematv.item;

import com.cinematv.compat.Cal;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Ticket d'entrée daté selon le calendrier du monde (date et heure du jeu) : titulaire, entreprise, soirée,
 * début et fin de validité en ticks du monde. Les anciens tickets (dates réelles) restent lisibles.
 */
public class TicketItem extends Item {
    public static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public TicketItem(Properties props) {
        super(props);
    }

    public static ItemStack make(Item item, String holder, String company, String event, int kind, long from, long until) {
        ItemStack s = new ItemStack(item);
        CompoundTag t = s.getOrCreateTag();
        t.putString("Holder", holder == null ? "" : holder);
        t.putString("Company", company == null ? "" : company);
        t.putString("Event", event == null ? "" : event);
        t.putInt("Kind", kind);
        t.putLong("FromT", from);
        t.putLong("UntilT", until);
        return s;
    }

    public static boolean timed(ItemStack s) {
        return s.hasTag() && s.getTag().contains("UntilT");
    }

    public static long fromT(ItemStack s) {
        return s.hasTag() ? s.getTag().getLong("FromT") : 0;
    }

    public static long untilT(ItemStack s) {
        return s.hasTag() ? s.getTag().getLong("UntilT") : 0;
    }

    public static void setUntil(ItemStack s, long until) {
        s.getOrCreateTag().putLong("UntilT", until);
    }

    public static LocalDate until(ItemStack s) {
        try {
            return s.hasTag() && s.getTag().contains("Until") ? LocalDate.parse(s.getTag().getString("Until")) : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static LocalDate from(ItemStack s) {
        try {
            return s.hasTag() && s.getTag().contains("From") ? LocalDate.parse(s.getTag().getString("From")) : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static String holder(ItemStack s) {
        return s.hasTag() ? s.getTag().getString("Holder") : "";
    }

    public static String event(ItemStack s) {
        return s.hasTag() ? s.getTag().getString("Event") : "";
    }

    public static String company(ItemStack s) {
        return s.hasTag() ? s.getTag().getString("Company") : "";
    }

    /** Valide à l'instant {@code dayTime} du monde. */
    public static boolean valid(ItemStack s, long dayTime) {
        if (timed(s)) return dayTime >= fromT(s) && dayTime < untilT(s);
        LocalDate u = until(s), f = from(s), today = LocalDate.now();
        return u != null && !today.isAfter(u) && (f == null || !today.isBefore(f));
    }

    /** Raison du refus, pour le validateur. */
    public static String refusal(ItemStack s, long dayTime) {
        if (timed(s)) return dayTime < fromT(s) ? "Pas encore valable" : "Expiré depuis le " + Cal.full(untilT(s));
        LocalDate u = until(s);
        return u == null ? "Ticket vierge" : "Expiré (" + u.format(FR) + ")";
    }

    @Override
    public Component getName(ItemStack s) {
        String ev = event(s), co = company(s);
        String what = ev.isEmpty() ? co : ev;
        return Component.literal(what.isEmpty() ? "Ticket d'entrée" : "Ticket · " + what);
    }

    @Override
    public void appendHoverText(ItemStack s, Level level, List<Component> tip, TooltipFlag flag) {
        String co = company(s), h = holder(s);
        if (!co.isEmpty()) tip.add(Component.literal(co).withStyle(ChatFormatting.GOLD));
        if (!h.isEmpty()) tip.add(Component.literal("Titulaire : " + h).withStyle(ChatFormatting.GRAY));
        if (timed(s)) {
            tip.add(Component.literal("Émis le " + Cal.full(fromT(s))).withStyle(ChatFormatting.GRAY));
            long now = level == null ? 0 : level.getDayTime();
            boolean ok = level != null && valid(s, now);
            tip.add(Component.literal("Valable jusqu'au " + Cal.full(untilT(s))).withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
            if (level != null && !ok) tip.add(Component.literal(refusal(s, now)).withStyle(ChatFormatting.RED));
            return;
        }
        LocalDate u = until(s), f = from(s);
        if (u == null) {
            tip.add(Component.literal("Ticket vierge").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        String range = f != null && !f.equals(u) ? "Du " + f.format(FR) + " au " + u.format(FR) : "Valable le " + u.format(FR);
        tip.add(Component.literal(range).withStyle(valid(s, 0) ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
