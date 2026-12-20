package com.minephone.item;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Album photo : on y range des photos et vidéos imprimées.
 * Album en main + impression dans l'autre main, clic droit = la ranger ; sinon clic droit = feuilleter.
 */
public class PhotoAlbumItem extends Item {
    public static final int MAX = 48;

    public PhotoAlbumItem(Properties p) {
        super(p);
    }

    public static ListTag pages(ItemStack album) {
        return album.getOrCreateTag().getList("pages", Tag.TAG_COMPOUND);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack album = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (other.is(com.minephone.MinePhone.PRINT_PHOTO.get())) {
            if (!level.isClientSide) {
                ListTag l = pages(album);
                if (l.size() >= MAX) player.displayClientMessage(Component.literal("Album plein (" + MAX + " pages)"), true);
                else {
                    l.add(other.split(1).save(new CompoundTag()));
                    album.getOrCreateTag().put("pages", l);
                    player.displayClientMessage(Component.literal("Rangée dans l'album (" + l.size() + "/" + MAX + ")"), true);
                }
            }
            return InteractionResultHolder.sidedSuccess(album, level.isClientSide);
        }
        if (level.isClientSide) {
            ListTag l = pages(album).copy();
            com.minephone.Plat.client(() -> () -> com.minephone.client.AlbumScreen.open(l, hand == InteractionHand.MAIN_HAND));
        }
        return InteractionResultHolder.sidedSuccess(album, level.isClientSide);
    }

    /** « Retirer » depuis l'album : la page revient dans l'inventaire (paquet « album_remove »). */
    public static void remove(ServerPlayer p, CompoundTag t) {
        ItemStack album = p.getItemInHand(t.getBoolean("main") ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        if (!(album.getItem() instanceof PhotoAlbumItem)) return;
        ListTag l = pages(album);
        int i = t.getInt("i");
        if (i < 0 || i >= l.size()) return;
        ItemStack page = ItemStack.of(l.getCompound(i));
        l.remove(i);
        album.getOrCreateTag().put("pages", l);
        if (!p.getInventory().add(page)) p.drop(page, false);
    }

    /** Impression glissée depuis la barre d'inventaire dans l'album ouvert (paquet « album_add »). */
    public static void add(ServerPlayer p, CompoundTag t) {
        InteractionHand hand = t.getBoolean("main") ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack album = p.getItemInHand(hand);
        int slot = t.getInt("slot");
        if (!(album.getItem() instanceof PhotoAlbumItem) || slot < 0 || slot > 8) return;
        ItemStack print = p.getInventory().getItem(slot);
        if (!print.is(com.minephone.MinePhone.PRINT_PHOTO.get())) return;
        ListTag l = pages(album);
        if (l.size() >= MAX) return;
        l.add(print.split(1).save(new CompoundTag()));
        album.getOrCreateTag().put("pages", l);
    }

    /** Titre et description d'une page (paquet « album_edit »). */
    public static void edit(ServerPlayer p, CompoundTag t) {
        ItemStack album = p.getItemInHand(t.getBoolean("main") ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        if (!(album.getItem() instanceof PhotoAlbumItem)) return;
        ListTag l = pages(album);
        int i = t.getInt("i");
        if (i < 0 || i >= l.size()) return;
        CompoundTag page = l.getCompound(i);
        page.putString(TITLE, clip(t.getString("title"), 40));
        page.putString(DESC, clip(t.getString("desc"), 160));
        album.getOrCreateTag().put("pages", l);
    }

    public static final String TITLE = "AlbumTitle", DESC = "AlbumDesc";

    private static String clip(String s, int n) {
        s = s.replaceAll("\\p{Cntrl}", "");
        return s.length() > n ? s.substring(0, n) : s;
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(pages(s).size() + " / " + MAX + " pages").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("Impression dans l'autre main + clic droit : la ranger").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.literal("Clic droit : feuilleter").withStyle(ChatFormatting.DARK_GRAY));
    }
}
