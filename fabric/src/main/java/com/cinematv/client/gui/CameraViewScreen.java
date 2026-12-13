package com.cinematv.client.gui;

import com.cinematv.CinemaTV;
import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.entity.SeatEntity;
import com.cinematv.network.CameraAimPacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Vue à travers une caméra : le monde est rendu depuis la caméra (entité invisible côté client).
 * Glisser la souris = orienter, molette = zoom, flèches / A-D = caméra suivante, Échap = quitter.
 */
public class CameraViewScreen extends Screen {
    /** Zoom (champ de vision) quand une caméra est active ; null = pas de caméra. */
    public static Double activeFov;

    private final List<BlockPos> cams;
    private int index;
    private SeatEntity eye;
    private double fov = 70;
    private boolean dirty;
    private int ticks;

    public CameraViewScreen(List<BlockPos> cams, int index) {
        super(Component.literal("Caméra"));
        this.cams = cams;
        this.index = index;
    }

    private ClubDeviceBlockEntity cam() {
        return minecraft.level.getBlockEntity(cams.get(index)) instanceof ClubDeviceBlockEntity c
                && c.kind() == ClubDeviceBlock.Kind.CAMERA ? c : null;
    }

    @Override
    protected void init() {
        if (eye == null) eye = new SeatEntity(CinemaTV.SEAT.get(), minecraft.level);
        minecraft.setCameraEntity(eye);
        activeFov = fov;
        place(1f);
    }

    /** Place l'œil de la caméra selon la position et l'orientation du bloc. */
    private void place(float pt) {
        ClubDeviceBlockEntity c = cam();
        if (c == null) {
            onClose();
            return;
        }
        double[] v = com.cinematv.client.CameraUtil.eye(c);
        float yaw = (float) v[3], pitch = (float) v[4];
        eye.setPos(v[0], v[1] - eye.getEyeHeight(), v[2]);
        eye.xo = eye.getX(); eye.yo = eye.getY(); eye.zo = eye.getZ();
        eye.setYRot(yaw); eye.yRotO = yaw;
        eye.setXRot(pitch); eye.xRotO = pitch;
    }

    @Override
    public void tick() {
        if (++ticks % 4 == 0 && dirty) {
            ClubDeviceBlockEntity c = cam();
            if (c != null) ModNetwork.CHANNEL.sendToServer(new CameraAimPacket(c.getBlockPos(), c.camYaw, c.camPitch));
            dirty = false;
        }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        ClubDeviceBlockEntity c = cam();
        if (c != null) {
            float sens = (float) (fov / 70.0) * 0.4f;
            c.camYaw = Mth.clamp(c.camYaw + (float) dx * sens, -80, 80);
            c.camPitch = Mth.clamp(c.camPitch + (float) dy * sens, -60, 70);
            dirty = true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        fov = Mth.clamp(fov - delta * 5, 15, 90);
        activeFov = fov;
        return true;
    }

    private void switchCam(int d) {
        index = Math.floorMod(index + d, cams.size());
        place(1f);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) { switchCam(1); return true; }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_Q) { switchCam(-1); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        place(pt); // suit la caméra (et son orientation) en continu
        // Habillage "caméra de surveillance" (pas de fond : on voit le monde depuis la caméra)
        int c = 0xCCFFFFFF, m = 14, l = 18;
        g.fill(m, m, m + l, m + 1, c); g.fill(m, m, m + 1, m + l, c);
        g.fill(width - m - l, m, width - m, m + 1, c); g.fill(width - m - 1, m, width - m, m + l, c);
        g.fill(m, height - m - 1, m + l, height - m, c); g.fill(m, height - m - l, m + 1, height - m, c);
        g.fill(width - m - l, height - m - 1, width - m, height - m, c); g.fill(width - m - 1, height - m - l, width - m, height - m, c);
        boolean blink = (System.currentTimeMillis() / 600) % 2 == 0;
        if (blink) g.drawString(font, "●", m + 8, m + 8, 0xFFE53935);
        g.drawString(font, "REC   CAM " + (index + 1) + "/" + cams.size(), m + 18, m + 8, 0xFFFFFFFF);
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        g.drawString(font, time, width - m - 8 - font.width(time), m + 8, 0xFFFFFFFF);
        String zoom = "x" + String.format(java.util.Locale.ROOT, "%.1f", 70 / fov);
        g.drawString(font, zoom, width - m - 8 - font.width(zoom), height - m - 16, 0xFFFFFFFF);
        g.drawString(font, "Glisser : orienter   Molette : zoom   ◀ ▶ : caméra   Échap : quitter",
                m + 8, height - m - 16, 0xAAFFFFFF);
        // réticule
        g.fill(width / 2 - 6, height / 2, width / 2 + 7, height / 2 + 1, 0x88FFFFFF);
        g.fill(width / 2, height / 2 - 6, width / 2 + 1, height / 2 + 7, 0x88FFFFFF);
    }

    @Override
    public void removed() {
        if (dirty) {
            ClubDeviceBlockEntity c = cam();
            if (c != null) ModNetwork.CHANNEL.sendToServer(new CameraAimPacket(c.getBlockPos(), c.camYaw, c.camPitch));
        }
        activeFov = null;
        if (minecraft.player != null) minecraft.setCameraEntity(minecraft.player);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
