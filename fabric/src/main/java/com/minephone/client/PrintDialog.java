package com.minephone.client;

import com.minephone.client.gui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Menu d'impression (téléphone et PC) : imprimante du réseau, couleur ou noir et blanc, nombre d'exemplaires. */
public class PrintDialog extends Screen {
    private final CompoundTag job;
    private final Screen back;
    private long printer;
    private boolean bw;
    private int copies = 1;

    private PrintDialog(CompoundTag job, Screen back) {
        super(Component.literal("Imprimer"));
        this.job = job;
        this.back = back;
        ClientWifi.printers.clear();
        ClientWifi.printersScanned = false;
        CompoundTag t = job.copy();
        ClientWifi.send("wifi_printers", t);
    }

    public static void open(CompoundTag job) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new PrintDialog(job, mc.screen));
    }

    @Override
    protected void init() {
        int cx = width / 2, y = height / 2;
        addRenderableWidget(Button.builder(Component.literal("Couleur"), b -> bw = false).bounds(cx - 100, y + 14, 98, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Noir et blanc"), b -> bw = true).bounds(cx + 2, y + 14, 98, 18).build());
        addRenderableWidget(Button.builder(Component.literal("−"), b -> copies = Math.max(1, copies - 1)).bounds(cx - 30, y + 40, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> copies = Math.min(16, copies + 1)).bounds(cx + 12, y + 40, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Annuler"), b -> onClose()).bounds(cx - 100, y + 70, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Imprimer"), b -> {
            ClientWifi.sendPrint(job.getLong("pc"), job.getString("kind"), job.getString("title"), job.getString("text"), job.getLong("pid"), printer, bw, copies);
            onClose();
        }).bounds(cx + 2, y + 70, 98, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int cx = width / 2, y = height / 2;
        Ui.roundRect(g, cx - 110, y - 92, 220, 192, 8, 0xF8F4F4F6);
        g.drawCenteredString(font, "§lImprimer", cx, y - 84, 0xFF222222);
        g.drawString(font, "Imprimante :", cx - 100, y - 68, 0xFF555555, false);
        int ry = y - 56;
        if (printer == 0 && !ClientWifi.printers.isEmpty()) printer = ClientWifi.printers.get(0).getLong("pos");
        for (CompoundTag p : ClientWifi.printers) {
            boolean sel = p.getLong("pos") == printer;
            g.fill(cx - 100, ry, cx + 100, ry + 16, sel ? 0xFFD6E6FA : 0xFFFFFFFF);
            g.drawString(font, "🖶 " + p.getString("name"), cx - 96, ry + 4, 0xFF222222, false);
            int q = p.getInt("queued");
            String st = q > 0 ? q + " en attente" : "Prête";
            g.drawString(font, st, cx + 96 - font.width(st), ry + 4, q > 0 ? 0xFFB07000 : 0xFF2E8B57, false);
            ry += 18;
            if (ry > y - 4) break;
        }
        if (ClientWifi.printers.isEmpty())
            g.drawString(font, ClientWifi.printersScanned ? "Aucune imprimante sur ce réseau" : "Recherche…", cx - 100, ry + 4, 0xFF888888, false);
        g.drawString(font, "Mode : " + (bw ? "noir et blanc" : "couleur"), cx - 100, y + 2, 0xFF555555, false);
        g.drawString(font, "Exemplaires :", cx - 100, y + 45, 0xFF555555, false);
        g.drawCenteredString(font, String.valueOf(copies), cx, y + 45, 0xFF222222);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        int cx = width / 2, ry = height / 2 - 56;
        for (CompoundTag p : ClientWifi.printers) {
            if (mx >= cx - 100 && mx < cx + 100 && my >= ry && my < ry + 16) {
                printer = p.getLong("pos");
                return true;
            }
            ry += 18;
        }
        return super.mouseClicked(mx, my, b);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
