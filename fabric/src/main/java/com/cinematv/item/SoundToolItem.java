package com.cinematv.item;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Outil son. Tenu en main : les zones de toutes les enceintes s'affichent.
 * Clic droit sur une enceinte : ses réglages de son.
 * Accroupi + clic droit sur une enceinte : l'ajouter à la sélection (déjà sélectionnée : la retirer et la délier).
 * Puis clic droit sur une table DJ ou un SmartScreen : les enceintes sélectionnées ne jouent plus que cette source.
 * Accroupi + clic droit dans le vide : vider la sélection.
 */
public class SoundToolItem extends Item {
    public SoundToolItem(Properties props) {
        super(props);
    }

    public static List<BlockPos> selection(ItemStack s) {
        List<BlockPos> out = new ArrayList<>();
        CompoundTag t = s.getTag();
        if (t == null) return out;
        for (Tag e : t.getList("Sel", Tag.TAG_LONG)) out.add(BlockPos.of(((LongTag) e).getAsLong()));
        return out;
    }

    private static void setSelection(ItemStack s, List<BlockPos> sel) {
        ListTag l = new ListTag();
        for (BlockPos p : sel) l.add(LongTag.valueOf(p.asLong()));
        s.getOrCreateTag().put("Sel", l);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        BlockPos pos = ctx.getClickedPos();
        ItemStack stack = ctx.getItemInHand();
        var be = level.getBlockEntity(pos);
        boolean speaker = be instanceof ClubDeviceBlockEntity c && c.kind().isSpeaker();
        boolean source = be instanceof ScreenBlockEntity
                || be instanceof ClubDeviceBlockEntity d && d.kind() == ClubDeviceBlock.Kind.DJ_BOOTH;
        if (!speaker && !source) return InteractionResult.PASS;
        boolean sneak = player != null && player.isShiftKeyDown();

        if (speaker && !sneak) {
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openSpeakerSound(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;

        List<BlockPos> sel = selection(stack);
        if (speaker) {
            ClubDeviceBlockEntity spk = (ClubDeviceBlockEntity) be;
            if (sel.remove(pos)) {
                spk.setLinkedSource(null);
                msg(player, "Enceinte retirée et déliée (elle joue la source la plus proche) — " + sel.size() + " sélectionnée(s)");
            } else {
                sel.add(pos.immutable());
                msg(player, "Enceinte sélectionnée (" + sel.size() + ") — clic droit sur une table DJ ou un SmartScreen pour la lier");
            }
            setSelection(stack, sel);
        } else {
            if (sel.isEmpty()) {
                msg(player, "Aucune enceinte sélectionnée (accroupi + clic droit sur une enceinte)");
                return InteractionResult.SUCCESS;
            }
            int n = 0;
            for (BlockPos p : sel) {
                if (level.getBlockEntity(p) instanceof ClubDeviceBlockEntity s && s.kind().isSpeaker()) {
                    s.setLinkedSource(pos);
                    n++;
                }
            }
            setSelection(stack, new ArrayList<>());
            msg(player, n + " enceinte(s) liée(s) à " + (be instanceof ScreenBlockEntity ? "ce SmartScreen" : "cette table DJ"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && !level.isClientSide && !selection(stack).isEmpty()) {
            setSelection(stack, new ArrayList<>());
            msg(player, "Sélection vidée");
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static void msg(Player p, String s) {
        if (p != null) p.displayClientMessage(Component.literal(s), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        int n = selection(stack).size();
        if (n > 0) tooltip.add(Component.literal(n + " enceinte(s) sélectionnée(s)").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("En main : affiche les zones de son").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Clic droit sur une enceinte : régler le son").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Accroupi + clic droit sur une enceinte : sélectionner").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Puis clic droit sur une table DJ / SmartScreen : lier").withStyle(ChatFormatting.GRAY));
    }
}
