package com.cinematv.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Télécommande : clic droit = la prendre en main, puis on clique ses touches à la souris. */
public class RemoteItem extends Item {
    /** Position de la télé liée (clic droit sur la télé avec la télécommande). */
    public static final String TAG = "Tv";

    public RemoteItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            if (stack.hasTag() && stack.getTag().contains(TAG)) {
                long pos = stack.getTag().getLong(TAG);
                com.cinematv.Plat.client(() -> () -> com.cinematv.client.ClientHooks.openRemote(pos));
            } else {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal("Lie d'abord la télécommande : clic droit sur une télé avec"), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
