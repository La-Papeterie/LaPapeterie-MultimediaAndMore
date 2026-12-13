package com.cinematv.item;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.StageLightBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Outil de réglage : on choisit couleur / mode / synchro une fois (clic droit dans le vide),
 * puis chaque clic droit sur un appareil lui applique ces réglages.
 * Accroupi + clic droit sur un appareil : copie ses réglages dans l'outil (pipette).
 */
public class ConfigToolItem extends Item {

    public ConfigToolItem(Properties props) {
        super(props);
    }

    public static int color(ItemStack s) {
        CompoundTag t = s.getTag();
        return t != null && t.contains("Color") ? Mth.clamp(t.getInt("Color"), 0, StageLightBlock.RAINBOW) : StageLightBlock.RAINBOW;
    }

    public static int mode(ItemStack s) {
        CompoundTag t = s.getTag();
        return t != null ? Mth.clamp(t.getInt("Mode"), 0, StageLightBlock.Mode.values().length - 1) : 0;
    }

    public static boolean sync(ItemStack s) {
        CompoundTag t = s.getTag();
        return t == null || !t.contains("Sync") || t.getBoolean("Sync");
    }

    public static void set(ItemStack s, int color, int mode, boolean sync) {
        CompoundTag t = s.getOrCreateTag();
        t.putInt("Color", Mth.clamp(color, 0, StageLightBlock.RAINBOW));
        t.putInt("Mode", Mth.clamp(mode, 0, StageLightBlock.Mode.values().length - 1));
        t.putBoolean("Sync", sync);
    }

    private static boolean configurable(BlockState st) {
        return st.hasProperty(StageLightBlock.COLOR) && st.hasProperty(StageLightBlock.MODE);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        BlockState st = level.getBlockState(ctx.getClickedPos());
        ItemStack stack = ctx.getItemInHand();
        var clicked = level.getBlockEntity(ctx.getClickedPos());
        boolean sneak = player != null && player.isShiftKeyDown();
        if (clicked instanceof com.cinematv.block.VideoScreenBlockEntity && !sneak) {
            var pos = ctx.getClickedPos();
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openVideoScreen(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (clicked instanceof com.cinematv.block.VideoScreenBlockEntity) {
            if (!level.isClientSide) {
                stack.getOrCreateTag().putLong("LinkScreen", ctx.getClickedPos().asLong());
                if (player != null) player.displayClientMessage(Component.literal("Screen sélectionné : clic droit sur une table DJ pour le lier"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (clicked instanceof com.cinematv.block.ClubDeviceBlockEntity dj && dj.kind() == ClubDeviceBlock.Kind.DJ_BOOTH
                && stack.hasTag() && stack.getTag().contains("LinkScreen")) {
            if (!level.isClientSide) {
                var sp = net.minecraft.core.BlockPos.of(stack.getTag().getLong("LinkScreen"));
                stack.getTag().remove("LinkScreen");
                if (level.getBlockEntity(sp) instanceof com.cinematv.block.VideoScreenBlockEntity v) {
                    v.configure(v.width, v.height, ctx.getClickedPos());
                    if (player != null) player.displayClientMessage(Component.literal("Screen lié à cette table DJ"), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!configurable(st)) return InteractionResult.PASS;
        if (!sneak) {
            // clic direct : ouvre les réglages de CET appareil
            var pos = ctx.getClickedPos();
            boolean speaker = clicked instanceof com.cinematv.block.ClubDeviceBlockEntity c && c.kind().isSpeaker();
            if (level.isClientSide) {
                com.cinematv.Plat.client(() -> () -> {
                    if (speaker) com.cinematv.client.ClientHooks.openSpeakerSound(pos);
                    else com.cinematv.client.ClientHooks.openDeviceConfig(pos);
                });
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            {
                BlockState next = st.setValue(StageLightBlock.COLOR, color(stack))
                        .setValue(StageLightBlock.MODE, StageLightBlock.Mode.values()[mode(stack)]);
                if (next.hasProperty(ClubDeviceBlock.SYNC)) next = next.setValue(ClubDeviceBlock.SYNC, sync(stack));
                level.setBlock(ctx.getClickedPos(), next, Block.UPDATE_ALL);
                if (player != null) player.displayClientMessage(Component.literal("Réglages appliqués : ").append(describe(stack)), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openToolConfig(hand));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    public static Component describe(ItemStack s) {
        int c = color(s);
        String colorName = c == StageLightBlock.RAINBOW ? "arc-en-ciel" : DyeColor.byId(c).getName();
        return Component.literal(colorName + ", " + StageLightBlock.Mode.values()[mode(s)].label()
                + ", synchro " + (sync(s) ? "oui" : "non"));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(describe(stack).copy().withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Clic droit sur un appareil : ses réglages").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Accroupi + clic droit : appliquer les réglages de l'outil").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Clic droit dans le vide : réglages de l'outil").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return color(stack) == StageLightBlock.RAINBOW;
    }
}
