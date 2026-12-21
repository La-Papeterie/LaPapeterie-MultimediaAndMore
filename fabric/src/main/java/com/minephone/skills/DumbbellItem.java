package com.minephone.skills;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

/** Haltères : clic droit maintenu = flexions des bras (+Force toutes les 2 s). */
public class DumbbellItem extends Item {
    public DumbbellItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return UseAnim.NONE; // les bras sont animés par le modèle du joueur
    }

    @Override
    public void onUseTick(Level level, LivingEntity e, ItemStack s, int left) {
        if (level.isClientSide || !(e instanceof ServerPlayer p)) return;
        int used = 72000 - left;
        if (used % 40 == 39) {
            ServerSkills.gain(p, Skill.FORCE, 2);
            p.causeFoodExhaustion(0.2f);
            level.playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 0.3f, 1.6f);
        }
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag f) {
        tip.add(Component.literal("Clic droit maintenu : flexions (+Force)").withStyle(ChatFormatting.GRAY));
    }
}
