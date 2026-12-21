package com.minephone.skills;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Livre de savoir : à lire (30 s, clic droit maintenu) dans une bibliothèque ou à l'école pour gagner de l'intelligence. */
public class KnowledgeBookItem extends Item {
    public static final int READ_TICKS = 600;
    public final String subject, summary;

    public KnowledgeBookItem(Properties p, String subject, String summary) {
        super(p);
        this.subject = subject;
        this.summary = summary;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (!level.isClientSide && !ServerSkills.placeToStudy((ServerPlayer) player)) {
            player.displayClientMessage(Component.literal("Va dans une bibliothèque (étagères) ou à l'école (pupitre) pour étudier"), true);
            return InteractionResultHolder.fail(s);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return READ_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return UseAnim.SPYGLASS; // livre tenu devant les yeux
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity e) {
        if (!level.isClientSide && e instanceof ServerPlayer p) ServerSkills.bookRead(p, subject);
        return s;
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag f) {
        tip.add(Component.literal(summary).withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("Lire en bibliothèque ou à l'école : +Intelligence").withStyle(ChatFormatting.BLUE));
    }
}
