package com.cinematv.drink;

import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Étagères du bar : 5 emplacements en haut, 5 en bas. Bouteille (ou verre) en main : rangée dans la case visée ;
 * main vide : on reprend l'objet visé. Coordonnées « modèle » : étagère tournée vers le nord.
 */
public final class Shelf {
    /** Centre (x en pixels) des colonnes et base (y en pixels) des deux rangées. */
    public static final float[] COLS = {2.2f, 5.1f, 8f, 10.9f, 13.8f}, ROWS = {2f, 9f};
    public static final float DEPTH = 12f; // z (pixels) des objets

    private Shelf() {}

    /** Point du monde → (x, y) en pixels dans le repère de l'étagère orientée nord. */
    static float[] local(Vec3 hit, net.minecraft.core.BlockPos pos, Direction facing) {
        double x = hit.x - pos.getX() - 0.5, z = hit.z - pos.getZ() - 0.5, y = hit.y - pos.getY();
        double mx = switch (facing) {
            case SOUTH -> -x;
            case EAST -> z;
            case WEST -> -z;
            default -> x;
        };
        return new float[]{(float) ((mx + 0.5) * 16), (float) (y * 16)};
    }

    static int slotAt(float[] l) {
        int row = l[1] >= 8.5f ? 1 : 0, col = 0;
        float bd = 99;
        for (int c = 0; c < COLS.length; c++) {
            float d = Math.abs(l[0] - COLS[c]);
            if (d < bd) {
                bd = d;
                col = c;
            }
        }
        return row * 5 + col;
    }

    public static InteractionResult use(ClubDeviceBlockEntity be, boolean bottles, Direction facing, Player p, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = p.getItemInHand(hand);
        boolean fits = bottles ? held.getItem() instanceof BottleItem : held.getItem() instanceof GlassItem;
        if (!held.isEmpty() && !fits) return InteractionResult.PASS;
        int slot = slotAt(local(hit.getLocation(), be.getBlockPos(), facing));
        var level = be.getLevel();
        if (level == null) return InteractionResult.PASS;
        if (held.isEmpty()) {
            int s = slot;
            if (be.shelf[s].isEmpty()) s = nearest(be, slot, false);
            if (s < 0) return InteractionResult.PASS;
            if (!level.isClientSide) {
                ItemStack it = be.shelf[s];
                be.shelf[s] = ItemStack.EMPTY;
                p.setItemInHand(hand, it);
                be.shelfChanged();
                level.playSound(null, be.getBlockPos(), SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 0.5f, 1.5f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        int s = slot;
        if (!be.shelf[s].isEmpty()) s = nearest(be, slot, true);
        if (s < 0) {
            if (!level.isClientSide) p.displayClientMessage(net.minecraft.network.chat.Component.literal("L'étagère est pleine"), true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            be.shelf[s] = held.split(1);
            if (p.getAbilities().instabuild && held.isEmpty()) held.grow(1);
            be.shelfChanged();
            level.playSound(null, be.getBlockPos(), SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.5f, 1.4f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Case libre (ou occupée) la plus proche, dans la même rangée d'abord. */
    private static int nearest(ClubDeviceBlockEntity be, int slot, boolean free) {
        int row = slot / 5, col = slot % 5;
        for (int d = 1; d < 5; d++)
            for (int c : new int[]{col - d, col + d})
                if (c >= 0 && c < 5 && be.shelf[row * 5 + c].isEmpty() == free) return row * 5 + c;
        for (int c = 0; c < 5; c++) if (be.shelf[(1 - row) * 5 + c].isEmpty() == free) return (1 - row) * 5 + c;
        return -1;
    }
}
