package com.minephone.client;

import com.minephone.item.PhotoAlbumItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Album ouvert : deux pages par double page, chacune avec son titre et sa description.
 * La barre d'inventaire est dessinée sous le livre : on y glisse une impression jusqu'au livre pour la ranger.
 */
public class AlbumScreen extends Screen {
    private final ListTag pages;
    private final boolean main;
    private int spread;
    private long playing;
    private final EditBox[] title = new EditBox[2], desc = new EditBox[2];
    private int dragSlot = -1;

    private AlbumScreen(ListTag pages, boolean main) {
        super(Component.literal("Album photo"));
        this.pages = pages;
        this.main = main;
    }

    public static void open(ListTag pages, boolean main) {
        Minecraft.getInstance().setScreen(new AlbumScreen(pages, main));
    }

    private int bookW() {
        return Math.min(width - 40, 440);
    }

    private int bookH() {
        return Math.min(height - 96, (int) (bookW() * 0.66f));
    }

    private int bookX() {
        return (width - bookW()) / 2;
    }

    private int bookY() {
        return Math.max(6, (height - bookH()) / 2 - 24);
    }

    @Override
    protected void init() {
        save();
        clearWidgets();
        int bw = bookW(), bh = bookH(), x = bookX(), y = bookY();
        addRenderableWidget(Button.builder(Component.literal("‹"), b -> turn(-1)).bounds(x - 2, y + bh + 6, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b -> turn(1)).bounds(x + bw - 18, y + bh + 6, 20, 20).build());
        for (int side = 0; side < 2; side++) {
            int i = spread * 2 + side;
            title[side] = desc[side] = null;
            if (i >= pages.size()) continue;
            CompoundTag page = pages.getCompound(i);
            int px = x + side * bw / 2 + 10, pw = bw / 2 - 20;
            EditBox t = new EditBox(font, px + 14, y + bh - 40, pw - 28, 12, Component.literal("Titre"));
            t.setBordered(false);
            t.setTextColor(0xFF2E2620);
            t.setMaxLength(40);
            t.setHint(Component.literal("Titre…"));
            t.setValue(page.contains(PhotoAlbumItem.TITLE) ? page.getString(PhotoAlbumItem.TITLE) : printTitle(page));
            EditBox d = new EditBox(font, px + 14, y + bh - 24, pw - 28, 12, Component.literal("Description"));
            d.setBordered(false);
            d.setTextColor(0xFF6A5E50);
            d.setMaxLength(160);
            d.setHint(Component.literal("Petite description…"));
            d.setValue(page.getString(PhotoAlbumItem.DESC));
            title[side] = addRenderableWidget(t);
            desc[side] = addRenderableWidget(d);
            addRenderableWidget(Button.builder(Component.literal("Retirer"), b -> remove(i)).bounds(px + pw / 2 - 28, y + bh + 6, 56, 20).build());
        }
    }

    private static String printTitle(CompoundTag page) {
        ItemStack s = ItemStack.of(page);
        return s.hasTag() ? s.getTag().getString("title") : "";
    }

    /** Envoie les titres et descriptions modifiés de la double page affichée. */
    private void save() {
        for (int side = 0; side < 2; side++) {
            int i = spread * 2 + side;
            if (title[side] == null || i >= pages.size()) continue;
            CompoundTag page = pages.getCompound(i);
            String t = title[side].getValue(), d = desc[side].getValue();
            if (t.equals(page.getString(PhotoAlbumItem.TITLE)) && d.equals(page.getString(PhotoAlbumItem.DESC)) && page.contains(PhotoAlbumItem.TITLE)) continue;
            page.putString(PhotoAlbumItem.TITLE, t);
            page.putString(PhotoAlbumItem.DESC, d);
            CompoundTag a = ClientPhone.action("album_edit");
            a.putInt("i", i);
            a.putBoolean("main", main);
            a.putString("title", t);
            a.putString("desc", d);
            com.minephone.network.Net.toServer(a);
        }
    }

    // ---------- animation de page tournée
    private static final long FLIP = 520;
    private long flipStart;
    private int flipDir, flipFrom;

    private boolean flipping() {
        return flipStart > 0 && System.currentTimeMillis() - flipStart < FLIP;
    }

    private void turn(int d) {
        if (d != 0) { // la page tourne même au bout du livre ou s'il est vide (on reste sur la même double page)
            flipStart = System.currentTimeMillis();
            flipDir = d;
            flipFrom = spread;
            com.minephone.Plat.client(() -> () -> Minecraft.getInstance().getSoundManager().play(
                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1f)));
        }
        save();
        int max = Math.max(0, (pages.size() - 1) / 2);
        spread = Math.max(0, Math.min(max, spread + d));
        playing = 0;
        title[0] = title[1] = desc[0] = desc[1] = null; // déjà sauvés
        init();
    }

    private void remove(int i) {
        save();
        CompoundTag t = ClientPhone.action("album_remove");
        t.putInt("i", i);
        t.putBoolean("main", main);
        com.minephone.network.Net.toServer(t);
        pages.remove(i); // même retrait côté écran, pour suivre sans attendre le serveur
        title[0] = title[1] = desc[0] = desc[1] = null;
        turn(0);
    }

    @Override
    public void removed() {
        save();
    }

    private static long pid(CompoundTag page) {
        ItemStack s = ItemStack.of(page);
        return s.hasTag() ? s.getTag().getLong("pid") : 0;
    }

    // ---------- barre d'inventaire sous le livre

    private int slotX(int i) {
        return width / 2 - 91 + i * 20 + 1;
    }

    private int slotY() {
        return height - 22;
    }

    private int slotAt(double mx, double my) {
        if (my < slotY() || my >= slotY() + 18) return -1;
        for (int i = 0; i < 9; i++) if (mx >= slotX(i) && mx < slotX(i) + 18) return i;
        return -1;
    }

    private static boolean isPrint(ItemStack s) {
        return s.is(com.minephone.MinePhone.PRINT_PHOTO.get());
    }

    /** Une page : papier crème, ombre du pli côté reliure, photo scotchée, titre et description. */
    private void page(GuiGraphics g, int side, int spr, int x, int y, int w, int h, boolean text) {
        g.fill(x, y, x + w, y + h, 0xFFFBF8F1);
        // pli de la reliure : le papier s'assombrit et se creuse vers le centre
        for (int k = 0; k < 18; k++) {
            int a = (int) (70 * Math.pow(1 - k / 18f, 2.2));
            int sx = side == 0 ? x + w - 1 - k : x + k;
            g.fill(sx, y, sx + 1, y + h, a << 24);
        }
        // bord extérieur légèrement éclairé
        g.fill(side == 0 ? x : x + w - 2, y, side == 0 ? x + 2 : x + w, y + h, 0x18FFFFFF);
        int i = spr * 2 + side;
        if (i >= pages.size()) return;
        CompoundTag page = pages.getCompound(i);
        long pid = pid(page);
        int pw = w - 36, ph = h - 70, px = x + 18, py = y + 16;
        boolean video = VideoCache.isVideo(pid);
        ItemStack ps = ItemStack.of(page);
        PhotoCache.Photo p = video ? (playing == pid ? VideoCache.frame(pid) : PhotoCache.thumb(pid)) : ps.hasTag() ? PhotoCache.print(ps.getTag()) : null;
        float rot = ((pid * 2654435761L >>> 16) % 9 - 4) * 0.9f; // chaque photo un peu de travers, toujours pareil
        g.pose().pushPose();
        g.pose().translate(px + pw / 2f, py + ph / 2f, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(rot));
        int dw = pw, dh = ph;
        if (p != null && p.w() > 0) {
            float s = Math.min((pw - 10) / (float) p.w(), (ph - 10) / (float) p.h());
            dw = (int) (p.w() * s);
            dh = (int) (p.h() * s);
        } else {
            dw = pw * 3 / 4;
            dh = dw * 3 / 4;
        }
        int hx = dw / 2, hy = dh / 2;
        g.fill(-hx - 4 + 3, -hy - 4 + 4, hx + 4 + 3, hy + 4 + 4, 0x35000000); // ombre sur le papier
        g.fill(-hx - 4, -hy - 4, hx + 4, hy + 4, 0xFFFFFFFF); // bord blanc du tirage
        if (p != null && p.w() > 0) {
            g.blit(p.tex(), -hx, -hy, dw, dh, 0, 0, p.w(), p.h(), p.w(), p.h());
            if (video && playing != pid) {
                g.fill(-12, -12, 12, 12, 0x90000000);
                g.drawCenteredString(font, "▶", 0, -4, 0xFFFFFFFF);
            }
        } else {
            g.fill(-hx, -hy, hx, hy, 0xFFE8E2D6);
            g.drawCenteredString(font, "…", 0, -4, 0xFF9A8A75);
        }
        // morceaux de scotch translucide en haut, posés de biais
        tape(g, -hx + 2, -hy - 2, -28);
        tape(g, hx - 2, -hy - 2, 28);
        if (dh > 60) tape(g, 0, hy + 1, 4);
        g.pose().popPose();
        if (text) { // pendant l'animation : texte écrit (les champs reviennent à la fin)
            String t = page.contains(PhotoAlbumItem.TITLE) ? page.getString(PhotoAlbumItem.TITLE) : printTitle(page);
            g.drawString(font, font.plainSubstrByWidth(t, w - 36), x + 24, y + h - 40, 0xFF2E2620, false);
            g.drawString(font, font.plainSubstrByWidth(page.getString(PhotoAlbumItem.DESC), w - 36), x + 24, y + h - 24, 0xFF6A5E50, false);
        }
    }

    private static void tape(GuiGraphics g, int cx, int cy, float deg) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(deg));
        g.fill(-13, -4, 13, 4, 0xB8F3EBD2);
        g.fill(-13, -4, 13, -3, 0x40FFFFFF);
        for (int k = -13; k < 13; k += 3) g.fill(k, 3, k + 1, 4, 0x30000000); // bords dentelés
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(0, 0, width, height, 0x60142420); // table vert sombre
        int bw = bookW(), bh = bookH(), x = bookX(), y = bookY(), half = bw / 2, spine = x + half;
        boolean overBook = dragSlot >= 0 && mx >= x && mx < x + bw && my >= y && my < y + bh;
        // ombre portée et couverture rigide (cuir), qui dépasse des pages
        g.fill(x - 4, y + 6, x + bw + 12, y + bh + 16, 0x50000000);
        g.fill(x - 9, y - 7, x + bw + 9, y + bh + 9, overBook ? 0xFF6E4A2E : 0xFF4E3220);
        g.fill(x - 9, y - 7, x + bw + 9, y - 5, 0x30FFFFFF);
        g.fill(spine - 4, y - 7, spine + 4, y + bh + 9, 0xFF3A2416); // dos du livre
        // tranche des pages empilées (épaisseur selon le nombre de pages de chaque côté)
        int done = Math.min(6, spread * 2 / 3 + 1), left = Math.min(6, Math.max(1, (pages.size() - spread * 2) / 3 + 1));
        for (int k = done; k > 0; k--) g.fill(x - k, y + k, spine, y + bh + k, k % 2 == 0 ? 0xFFE6DFD0 : 0xFFD8D0C0);
        for (int k = left; k > 0; k--) g.fill(spine, y + k, x + bw + k, y + bh + k, k % 2 == 0 ? 0xFFE6DFD0 : 0xFFD8D0C0);
        boolean fl = flipping();
        for (EditBox e : title) if (e != null) e.visible = !fl;
        for (EditBox e : desc) if (e != null) e.visible = !fl;
        if (!fl) {
            page(g, 0, spread, x, y, half, bh, false);
            page(g, 1, spread, spine, y, bw - half, bh, false);
        } else {
            float t = (System.currentTimeMillis() - flipStart) / (float) FLIP;
            t = t * t * (3 - 2 * t); // départ et arrivée en douceur
            int from = flipFrom, to = spread;
            if (flipDir > 0) { // la page de droite se soulève vers la gauche
                page(g, 0, from, x, y, half, bh, true);
                page(g, 1, to, spine, y, bw - half, bh, true);
            } else {
                page(g, 0, to, x, y, half, bh, true);
                page(g, 1, from, spine, y, bw - half, bh, true);
            }
            double c = Math.cos(t * Math.PI); // 1 → 0 → -1 : largeur apparente de la page qui tourne
            boolean firstHalf = c > 0;
            float sx = (float) Math.abs(c);
            int side = flipDir > 0 ? (firstHalf ? 1 : 0) : (firstHalf ? 0 : 1);
            int spr = firstHalf ? from : to;
            int px = side == 0 ? x : spine, pw = side == 0 ? half : bw - half;
            float lift = (float) Math.sin(t * Math.PI); // la page se soulève au milieu du mouvement
            g.pose().pushPose();
            g.pose().translate(spine, y + bh / 2f, 150);
            g.pose().scale(sx, 1 + 0.04f * lift, 1);
            g.pose().translate(-spine, -(y + bh / 2f), 0);
            g.fill(side == 0 ? px - 6 : px, y + 4, side == 0 ? px + pw : px + pw + 6, y + bh + 6, (int) (90 * lift) << 24); // ombre sous la page
            page(g, side, spr, px, y, pw, bh, true);
            g.fill(px, y, px + pw, y + bh, (int) (120 * (1 - sx)) << 24); // la page s'assombrit en se redressant
            g.pose().popPose();
        }
        if (pages.isEmpty() && !fl)
            g.drawCenteredString(font, "Glisse une impression de ta barre jusqu'au livre", width / 2, y + bh / 2 - 4, 0xFF8A7A65);
        g.drawCenteredString(font, (pages.isEmpty() ? 0 : spread + 1) + " / " + Math.max(1, (pages.size() + 1) / 2) + "  ·  " + pages.size() + "/" + PhotoAlbumItem.MAX + " photos",
                width / 2, y + bh + 14, 0xFFE8E0D0);
        super.render(g, mx, my, pt);
        // barre d'inventaire : les impressions sont surlignées, à glisser vers le livre
        var inv = Minecraft.getInstance().player.getInventory();
        g.fill(slotX(0) - 3, slotY() - 3, slotX(8) + 21, slotY() + 21, 0xC0000000);
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            g.fill(slotX(i), slotY(), slotX(i) + 18, slotY() + 18, isPrint(s) ? 0xFF3A5A7A : 0xFF2A2A2A);
            if (i != dragSlot) {
                g.renderItem(s, slotX(i) + 1, slotY() + 1);
                g.renderItemDecorations(font, s, slotX(i) + 1, slotY() + 1);
            }
        }
        int hover = slotAt(mx, my);
        if (hover >= 0 && dragSlot < 0 && !inv.getItem(hover).isEmpty()) g.renderTooltip(font, inv.getItem(hover), mx, my);
        if (dragSlot >= 0) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            g.renderItem(inv.getItem(dragSlot), mx - 8, my - 8);
            g.pose().popPose();
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        int s = slotAt(mx, my);
        if (s >= 0) {
            if (isPrint(Minecraft.getInstance().player.getInventory().getItem(s))) dragSlot = s;
            return true;
        }
        if (super.mouseClicked(mx, my, b)) return true;
        int bw = bookW(), bh = bookH(), x = bookX(), y = bookY();
        if (my < y || my > y + bh - 50 || mx < x || mx > x + bw) return false;
        int i = spread * 2 + (mx >= x + bw / 2 ? 1 : 0);
        if (i < pages.size()) {
            long pid = pid(pages.getCompound(i));
            if (VideoCache.isVideo(pid)) {
                playing = pid;
                VideoCache.play(pid);
            }
        }
        setFocused(null);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        if (dragSlot >= 0) {
            int slot = dragSlot;
            dragSlot = -1;
            int bw = bookW(), bh = bookH(), x = bookX(), y = bookY();
            ItemStack s = Minecraft.getInstance().player.getInventory().getItem(slot);
            if (mx >= x && mx < x + bw && my >= y && my < y + bh && isPrint(s) && pages.size() < PhotoAlbumItem.MAX) {
                CompoundTag t = ClientPhone.action("album_add");
                t.putInt("slot", slot);
                t.putBoolean("main", main);
                com.minephone.network.Net.toServer(t);
                save();
                pages.add(s.copyWithCount(1).save(new CompoundTag())); // affichée tout de suite ; le serveur fait le vrai rangement
                title[0] = title[1] = desc[0] = desc[1] = null;
                spread = (pages.size() - 1) / 2;
                init();
            }
            return true;
        }
        return super.mouseReleased(mx, my, b);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        turn(d > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
