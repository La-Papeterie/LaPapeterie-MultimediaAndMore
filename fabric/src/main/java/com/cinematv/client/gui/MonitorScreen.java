package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.MonitorLinkPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Moniteur de surveillance : on choisit la caméra affichée en permanence sur l'écran,
 * ou on regarde une caméra en plein écran (et on la pilote).
 */
public class MonitorScreen extends Screen {
    public static final int RANGE = 64;
    private final BlockPos monitor;
    private int ticks;

    public MonitorScreen(BlockPos monitor) {
        super(Component.literal("Moniteur"));
        this.monitor = monitor;
    }

    /** Caméras chargées à moins de 64 blocs, triées par distance (CAM 1 = la plus proche). */
    public static List<BlockPos> cameras(net.minecraft.client.multiplayer.ClientLevel level, BlockPos from) {
        List<BlockPos> out = new ArrayList<>();
        int cx = from.getX() >> 4, cz = from.getZ() >> 4, r = RANGE / 16 + 1;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!level.hasChunk(cx + dx, cz + dz)) continue;
                for (BlockEntity be : level.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    if (be instanceof ClubDeviceBlockEntity c && c.kind() == ClubDeviceBlock.Kind.CAMERA
                            && c.getBlockPos().distSqr(from) <= RANGE * RANGE) {
                        out.add(c.getBlockPos().immutable());
                    }
                }
            }
        }
        out.sort(Comparator.comparingDouble(p -> p.distSqr(from)));
        return out;
    }

    private BlockPos linked() {
        return minecraft.level.getBlockEntity(monitor) instanceof ClubDeviceBlockEntity m ? m.linkedCamera : null;
    }

    private void link(BlockPos cam) {
        ModNetwork.CHANNEL.sendToServer(new MonitorLinkPacket(monitor, cam));
        if (minecraft.level.getBlockEntity(monitor) instanceof ClubDeviceBlockEntity m) m.linkedCamera = cam; // aperçu immédiat
        rebuildWidgets();
    }

    @Override
    protected void init() {
        List<BlockPos> cams = cameras(minecraft.level, monitor);
        BlockPos current = linked();
        int rowW = 240, x0 = width / 2 - rowW / 2, y = 48;
        for (int i = 0; i < cams.size() && i < 8; i++) {
            int idx = i;
            BlockPos p = cams.get(i);
            boolean shown = p.equals(current);
            String custom = minecraft.level.getBlockEntity(p) instanceof com.cinematv.block.NamedDevice d ? d.getDeviceName() : "";
            String label = (shown ? "▶ " : "") + "CAM " + (i + 1) + "   "
                    + (custom.isEmpty() ? p.getX() + " · " + p.getY() + " · " + p.getZ() : custom);
            Button show = addRenderableWidget(Button.builder(Component.literal(label), b -> link(p))
                    .bounds(x0, y, rowW - 76, 20).build());
            show.setTooltip(Tooltip.create(Component.literal("Afficher cette caméra sur l'écran du moniteur")));
            show.active = !shown;
            Button full = addRenderableWidget(Button.builder(Component.literal("Plein écran"),
                    b -> minecraft.setScreen(new CameraViewScreen(cams, idx))).bounds(x0 + rowW - 72, y, 72, 20).build());
            full.setTooltip(Tooltip.create(Component.literal("Voir et piloter la caméra")));
            y += 24;
        }
        if (current != null) {
            addRenderableWidget(Button.builder(Component.literal("Ne plus rien afficher"), b -> link(null))
                    .bounds(x0, y + 6, rowW, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Fermer"), b -> onClose())
                .bounds(width / 2 - 50, height - 30, 100, 20).build());
    }

    @Override
    public void tick() {
        if (++ticks % 40 == 0) rebuildWidgets(); // caméras ajoutées / état venu du serveur
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        g.fillGradient(0, 0, width, height, 0xF00C111B, 0xF0060910);
        for (int y = 0; y < height; y += 3) g.fill(0, y, width, y + 1, 0x08FFFFFF); // lignes de balayage
        g.fillGradient(0, 0, width, 28, 0xFF1A2232, 0xFF0E131D);
        g.fill(0, 28, width, 29, 0xFF2A3346);
        boolean blink = System.currentTimeMillis() / 500 % 2 == 0;
        if (blink) Look.glow(g, 10, 9, 16, 15, 3, 0xFFFF3B30, 3);
        Look.round(g, 10, 9, 16, 15, 3, blink ? 0xFFFF3B30 : 0xFF5A1A18);
        g.drawString(font, "SURVEILLANCE · REC", 22, 10, 0xFFE8ECF2);
        g.drawCenteredString(font, "Choisis la caméra affichée sur l'écran du moniteur", width / 2, 34, 0xFF6B7891);
        if (cameras(minecraft.level, monitor).isEmpty()) {
            g.drawCenteredString(font, "Aucune caméra à moins de " + RANGE + " blocs.", width / 2, height / 2, 0xFF888888);
        }
        g.drawCenteredString(font, "Le moniteur affiche la caméra choisie ; « Plein écran » pour la voir en direct.", width / 2, height - 44, 0xFF6B7891);
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
