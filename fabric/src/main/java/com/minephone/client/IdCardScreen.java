package com.minephone.client;

import com.minephone.client.pc.sites.GouvSite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Affiche la carte d'identité physique en grand. */
public class IdCardScreen extends Screen {
    private final CompoundTag id;
    private boolean license;

    private IdCardScreen(CompoundTag id) {
        super(Component.literal("Carte d'identité"));
        this.id = id;
    }

    public static void openLicense(CompoundTag pm) {
        IdCardScreen s = new IdCardScreen(pm);
        s.license = true;
        Minecraft.getInstance().setScreen(s);
    }

    public static void open(CompoundTag id) {
        Minecraft.getInstance().setScreen(new IdCardScreen(id));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0x90000000);
        if (HeldPhoneScreen.realistic()) {
            realCard(g);
            return;
        }
        int w = Math.min(320, width - 40);
        int h = w * 63 / 100;
        g.pose().pushPose();
        if (license) GouvSite.licenseCard(g, id, (width - w) / 2, (height - h) / 2, w);
        else GouvSite.idCard(g, id, (width - w) / 2, (height - h) / 2, w);
        g.pose().popPose();
        g.drawCenteredString(font, "Échap pour fermer", width / 2, (height + h) / 2 + 8, 0xFFAAAAAA);
    }

    /** La même carte qu'en main (texture du pack + photo et texte), en grand ; infos complémentaires dessous. */
    private void realCard(GuiGraphics g) {
        float s = Math.min((width - 40) / 454f, (height - 70) / 280f);
        g.pose().pushPose();
        g.pose().translate(width / 2f - 260 * s, height / 2f - 260 * s - 8, 0);
        g.pose().scale(s, s, 1);
        CardRender.quad(g.pose(), g.bufferSource(), CardRender.texture(license), 0, 0, 512, 512, 0, 0, 0, 512, 512, 512, 0xF000F0);
        if (!id.getString("nom").isEmpty()) {
            g.pose().translate(0, 0, 1);
            CardRender.overlay(g.pose(), g.bufferSource(), id, license, 0xF000F0);
        }
        g.flush();
        g.pose().popPose();
        int below = (int) (height / 2f + 140 * s) - 2;
        String born = id.getString("lieu").isEmpty() ? "" : "Né(e) à " + id.getString("lieu");
        String extra = license
                ? "Points : " + id.getInt("points") + "/12 · " + (id.getBoolean("valid") ? "valide" : "ANNULÉ")
                : id.contains("delivre") ? "Délivrée le " + com.minephone.client.gui.Ui.dateNum(id.getLong("delivre")) : "";
        if (!born.isEmpty()) extra = extra.isEmpty() ? born : born + " · " + extra;
        g.drawCenteredString(font, extra, width / 2, below, license && !id.getBoolean("valid") ? 0xFFFF5555 : 0xFFFFFFFF);
        g.drawCenteredString(font, "Échap pour fermer", width / 2, below + 12, 0xFFAAAAAA);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
