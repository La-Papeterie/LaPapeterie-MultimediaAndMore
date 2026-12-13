package com.cinematv.drink;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/** Bouteille : clic droit sur un verre (posé ou dans l'autre main) pour le remplir d'une dose. */
public class BottleItem extends Item {
    public final Drink drink;

    public BottleItem(Drink drink, Properties p) {
        super(p.durability(drink.servings));
        this.drink = drink;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        var pos = ctx.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof GlassBlockEntity) && ctx.getClickedFace() == net.minecraft.core.Direction.UP
                && level.getBlockEntity(pos.above()) instanceof GlassBlockEntity) pos = pos.above();
        if (empty(ctx.getItemInHand()) && level.getBlockEntity(pos) instanceof GlassBlockEntity) {
            if (ctx.getPlayer() != null && !level.isClientSide) ctx.getPlayer().displayClientMessage(Component.literal("La bouteille est vide"), true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.getBlockEntity(pos) instanceof GlassBlockEntity be) {
            int i = be.nearest(ctx.getClickLocation(), false);
            if (i >= 0 && be.isGlass(i)) {
                GlassContents c = be.glass(i);
                if (c.full()) {
                    if (ctx.getPlayer() != null && !level.isClientSide) ctx.getPlayer().displayClientMessage(Component.literal("Le verre est plein"), true);
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
                if (!level.isClientSide) {
                    c.doses.add(drink);
                    be.setGlass(i, c);
                    pour(level, ctx.getPlayer(), ctx.getItemInHand(), ctx.getHand());
                    level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.7f, 1.3f);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return Placing.place(ctx);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        // Verre tenu dans l'autre main
        if (empty(p.getItemInHand(hand))) {
            if (!level.isClientSide) p.displayClientMessage(Component.literal("La bouteille est vide"), true);
            return InteractionResultHolder.fail(p.getItemInHand(hand));
        }
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack glass = p.getItemInHand(other);
        if (!(glass.getItem() instanceof GlassItem)) {
            // Clic droit dans le vide : on boit au goulot
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(p.getItemInHand(hand));
        }
        GlassContents c = GlassItem.contents(glass);
        if (c.full()) return InteractionResultHolder.fail(p.getItemInHand(hand));
        if (!level.isClientSide) {
            if (glass.getCount() > 1) {
                // On remplit un seul verre de la pile
                ItemStack one = glass.split(1);
                c.doses.add(drink);
                GlassItem.setContents(one, c);
                if (!p.getInventory().add(one)) p.drop(one, false);
            } else {
                c.doses.add(drink);
                GlassItem.setContents(glass, c);
            }
            pour(level, p, p.getItemInHand(hand), hand);
            level.playSound(null, p.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.7f, 1.3f);
        }
        return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public net.minecraft.world.item.UseAnim getUseAnimation(ItemStack s) {
        return net.minecraft.world.item.UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return 32;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, net.minecraft.world.entity.LivingEntity e) {
        if (!level.isClientSide && e instanceof net.minecraft.server.level.ServerPlayer p) {
            GlassContents c = new GlassContents();
            c.doses.add(drink);
            Drunk.drank(p, c);
            // Une gorgée = un verre en moins (aussi en créatif) ; vide, la bouteille reste (vide).
            s.setDamageValue(Math.min(s.getMaxDamage(), s.getDamageValue() + 1));
        }
        return s;
    }

    private static void pour(Level level, Player p, ItemStack bottle, InteractionHand hand) {
        bottle.setDamageValue(Math.min(bottle.getMaxDamage(), bottle.getDamageValue() + 1));
    }

    @Override
    public void appendHoverText(ItemStack s, Level level, List<Component> tip, TooltipFlag flag) {
        int left = s.getMaxDamage() - s.getDamageValue();
        if (left <= 0) {
            tip.add(Component.literal("Bouteille vide").withStyle(ChatFormatting.RED));
            return;
        }
        tip.add(Component.literal(left + " verre" + (left > 1 ? "s" : "") + " restant" + (left > 1 ? "s" : "")).withStyle(ChatFormatting.GRAY));
        if (drink.alcohol) tip.add(Component.literal(drink.degree + "° · à consommer avec modération").withStyle(ChatFormatting.DARK_PURPLE));
        tip.add(Component.literal("Clic droit maintenu dans le vide : boire au goulot").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.literal("Clic droit sur un verre pour le servir").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static boolean empty(ItemStack s) {
        return s.getDamageValue() >= s.getMaxDamage();
    }

    @Override
    public boolean isBarVisible(ItemStack s) {
        return s.isDamaged();
    }

    @Override
    public int getBarColor(ItemStack s) {
        return drink.color;
    }
}
