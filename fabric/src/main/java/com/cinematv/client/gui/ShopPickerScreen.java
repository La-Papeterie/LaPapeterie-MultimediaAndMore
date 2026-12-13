package com.cinematv.client.gui;

import com.cinematv.block.ShopBlockEntity;
import com.cinematv.client.ClientHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Appli « Billetterie » ou « Bar » de l'ordinateur de gestion : liste des appareils à régler. */
public class ShopPickerScreen extends Screen {
    private final Screen parent;
    private final BlockPos pos;
    private final int range;
    private final Predicate<BlockEntity> filter;

    public ShopPickerScreen(Screen parent, BlockPos pos, int range, String title, Predicate<BlockEntity> filter) {
        super(Component.literal(title));
        this.parent = parent;
        this.pos = pos;
        this.range = range;
        this.filter = filter;
    }

    @Override
    protected void init() {
        List<ShopBlockEntity> found = new ArrayList<>();
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4, r = range / 16 + 1;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (!minecraft.level.hasChunk(cx + dx, cz + dz)) continue;
                for (BlockEntity be : minecraft.level.getChunk(cx + dx, cz + dz).getBlockEntities().values())
                    if (be instanceof ShopBlockEntity s && filter.test(be) && be.getBlockPos().distSqr(pos) <= range * range) found.add(s);
            }
        found.sort(Comparator.comparingDouble(s -> s.getBlockPos().distSqr(pos)));
        int y = 44;
        for (ShopBlockEntity s : found) {
            if (y > height - 50) break;
            BlockPos p = s.getBlockPos();
            String label = s.company() + "  ·  " + p.getX() + " " + p.getY() + " " + p.getZ();
            addRenderableWidget(Button.builder(Component.literal(label), b -> ClientHooks.openShopSettings(p)).bounds(width / 2 - 140, y, 280, 20).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.literal("‹ Bureau"), b -> onClose()).bounds(width / 2 - 50, height - 26, 100, 20).build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 37);
        Look.header(g, font, width, title.getString(), children().size() <= 1 ? "Aucun appareil à " + range + " blocs" : "Choisis l'appareil à régler", Look.BLUE);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
