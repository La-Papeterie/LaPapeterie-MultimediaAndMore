package com.minephone.client;

import com.minephone.client.gui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Photocopieuse : choisir une photo, une page imprimée ou un livre (et sa page) dans l'inventaire. */
public class CopyScreen extends Screen {
    private final BlockPos pos;
    private int slot = -1, page, copies = 1;
    private boolean bw;

    public CopyScreen(BlockPos pos) {
        super(Component.literal("Photocopie"));
        this.pos = pos;
    }

    private static boolean book(ItemStack s) {
        return s.is(Items.WRITTEN_BOOK) || s.is(Items.WRITABLE_BOOK);
    }

    private static boolean copyable(ItemStack s) {
        return s.is(com.minephone.MinePhone.PRINT_PHOTO.get()) || s.is(com.minephone.MinePhone.PRINT_PAGE.get())
                || book(s) && s.hasTag() && !s.getTag().getList("pages", Tag.TAG_STRING).isEmpty();
    }

    private ItemStack sel() {
        return slot < 0 ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(slot);
    }

    private int pages() {
        ItemStack s = sel();
        return book(s) && s.hasTag() ? s.getTag().getList("pages", Tag.TAG_STRING).size() : 0;
    }

    @Override
    protected void init() {
        int cx = width / 2, y = height / 2;
        addRenderableWidget(Button.builder(Component.literal("‹"), b -> page = Math.max(0, page - 1)).bounds(cx - 60, y + 22, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b -> page = Math.min(Math.max(0, pages() - 1), page + 1)).bounds(cx + 42, y + 22, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Couleur"), b -> bw = false).bounds(cx - 100, y + 44, 98, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Noir et blanc"), b -> bw = true).bounds(cx + 2, y + 44, 98, 18).build());
        addRenderableWidget(Button.builder(Component.literal("−"), b -> copies = Math.max(1, copies - 1)).bounds(cx - 30, y + 66, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> copies = Math.min(16, copies + 1)).bounds(cx + 12, y + 66, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Fermer"), b -> onClose()).bounds(cx - 100, y + 92, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Copier"), b -> {
            if (slot < 0 || !copyable(sel())) return;
            CompoundTag t = ClientPhone.action("printer_copy");
            t.putLong("pos", pos.asLong());
            t.putInt("slot", slot);
            t.putInt("page", page);
            t.putInt("copies", copies);
            t.putBoolean("bw", bw);
            com.minephone.network.Net.toServer(t);
            onClose();
        }).bounds(cx + 2, y + 92, 98, 20).build());
    }

    private int sx(int i) {
        return width / 2 - 90 + i % 9 * 20;
    }

    private int sy(int i) {
        return height / 2 - 78 + i / 9 * 20;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int cx = width / 2, y = height / 2;
        Ui.roundRect(g, cx - 110, y - 108, 220, 228, 8, 0xF8F4F4F6);
        g.drawCenteredString(font, "§lPhotocopie", cx, y - 100, 0xFF222222);
        g.drawString(font, "Choisis ce qu'il faut copier :", cx - 100, y - 90, 0xFF555555, false);
        var inv = minecraft.player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            boolean ok = copyable(s);
            g.fill(sx(i), sy(i), sx(i) + 18, sy(i) + 18, i == slot ? 0xFF3A7BD5 : ok ? 0xFFCFE0F5 : 0xFFE2E2E2);
            g.renderItem(s, sx(i) + 1, sy(i) + 1);
            if (!ok && !s.isEmpty()) g.fill(sx(i), sy(i), sx(i) + 18, sy(i) + 18, 0x90E2E2E2);
        }
        ItemStack s = sel();
        String what = slot < 0 ? "Rien de choisi" : s.getHoverName().getString();
        g.drawCenteredString(font, font.plainSubstrByWidth(what, 200), cx, y + 8, 0xFF222222);
        if (pages() > 0) g.drawCenteredString(font, "Page " + (page + 1) + " / " + pages(), cx, y + 27, 0xFF222222);
        g.drawString(font, (bw ? "N&B" : "Couleur"), cx - 100, y + 71, 0xFF555555, false);
        g.drawCenteredString(font, copies + " ex.", cx, y + 71, 0xFF222222);
        super.render(g, mx, my, pt);
        for (int i = 0; i < 36; i++)
            if (mx >= sx(i) && mx < sx(i) + 18 && my >= sy(i) && my < sy(i) + 18 && !inv.getItem(i).isEmpty())
                g.renderTooltip(font, inv.getItem(i), mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        for (int i = 0; i < 36; i++)
            if (mx >= sx(i) && mx < sx(i) + 18 && my >= sy(i) && my < sy(i) + 18) {
                if (copyable(minecraft.player.getInventory().getItem(i))) {
                    slot = i;
                    page = 0;
                }
                return true;
            }
        return super.mouseClicked(mx, my, b);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
