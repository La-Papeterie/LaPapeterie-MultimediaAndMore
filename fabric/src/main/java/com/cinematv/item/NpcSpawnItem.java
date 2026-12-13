package com.cinematv.item;

import com.cinematv.CinemaTV;
import com.cinematv.entity.ClubNpc;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/** Fait apparaître un membre du personnel (barman ou danseuse) là où l'on clique. */
public class NpcSpawnItem extends Item {
    private final int role;

    public NpcSpawnItem(int role, Properties p) {
        super(p);
        this.role = role;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel() instanceof ServerLevel sl) {
            ClubNpc n = CinemaTV.CLUB_NPC.get().create(sl);
            if (n == null) return InteractionResult.FAIL;
            var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            float yaw = ctx.getPlayer() == null ? 0 : ctx.getPlayer().getYRot() + 180;
            n.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
            n.setYHeadRot(yaw);
            n.yBodyRot = yaw;
            n.setRole(role);
            n.setOutfit(sl.random.nextInt(ClubNpc.OUTFITS));
            n.home = pos;
            sl.addFreshEntity(n);
            if (ctx.getPlayer() != null && !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(role == ClubNpc.BARMAN ? "Sert les clients à la caisse du bar la plus proche"
                : "Se promène et danse aux barres de pole dance (emote Emotecraft)").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("Outil de réglage sur le personnage : tenue, nom, danse…").withStyle(ChatFormatting.DARK_GRAY));
    }
}
