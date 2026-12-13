package com.cinematv.item;

import com.cinematv.compat.Cal;
import com.cinematv.compat.Eco;
import com.cinematv.shop.Subscriptions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Carte d'abonnement : valable tant que l'abonnement est payé. Chaque mois (durée réglée sur le distributeur),
 * le prix est prélevé automatiquement sur le compte bancaire du titulaire. Accroupi + clic droit : résilier.
 */
public class SubscriptionCardItem extends TicketItem {
    public SubscriptionCardItem(Properties props) {
        super(props);
    }

    public static String subId(ItemStack s) {
        return s.hasTag() ? s.getTag().getString("SubId") : "";
    }

    @Override
    public Component getName(ItemStack s) {
        String co = company(s);
        return Component.literal(co.isEmpty() ? "Carte d'abonnement" : "Abonnement · " + co);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (!p.isShiftKeyDown()) return InteractionResultHolder.pass(s);
        if (level instanceof ServerLevel sl) {
            var sub = Subscriptions.get(sl.getServer()).find(subId(s));
            if (sub == null || !sub.player.equals(p.getUUID())) p.displayClientMessage(Component.literal("§cAbonnement introuvable"), true);
            else if (sub.active) {
                sub.active = false;
                Subscriptions.get(sl.getServer()).setDirty();
                p.displayClientMessage(Component.literal("§eAbonnement résilié : la carte reste valable jusqu'au " + Cal.full(sub.paidUntil)), false);
            } else {
                p.displayClientMessage(Component.literal("§7Abonnement déjà résilié. Rachète une carte au distributeur pour te réabonner."), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, Level level, List<Component> tip, TooltipFlag flag) {
        super.appendHoverText(s, level, tip, flag);
        if (s.hasTag() && s.getTag().contains("Price"))
            tip.add(Component.literal("Prélèvement : " + Eco.format(s.getTag().getLong("Price")) + " / " + Cal.span(s.getTag().getInt("Days")))
                    .withStyle(ChatFormatting.AQUA));
        tip.add(Component.literal("Accroupi + clic droit : résilier").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack s) {
        return true;
    }
}
