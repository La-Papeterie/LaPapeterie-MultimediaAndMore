package com.cinematv.client.gui;

import com.minephone.client.web.WebBrowser;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/**
 * Compte Google d'une télé : utiliser celui du téléphone (copie locale des cookies Google/YouTube) ou le retirer.
 * Tout reste sur ce PC : rien n'est envoyé au serveur ni aux autres joueurs (qui voient seulement l'image affichée).
 */
public class AccountScreen extends Screen {
    private final Screen parent;
    private final Supplier<WebBrowser> browser;
    private volatile String status = "";
    private boolean confirm;

    public AccountScreen(Screen parent, Supplier<WebBrowser> browser) {
        super(Component.literal("Compte de la télé"));
        this.parent = parent;
        this.browser = browser;
    }

    @Override
    protected void init() {
        int cx = width / 2, y = height / 2 - 6;
        if (!confirm) {
            addRenderableWidget(Button.builder(Component.literal("Utiliser le compte du téléphone"), b -> {
                confirm = true;
                rebuildWidgets();
            }).bounds(cx - 110, y, 220, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Retirer le compte de cette télé"), b -> {
                var br = browser.get();
                if (br == null) status = "Télé pas prête.";
                else br.removeAccount(s -> status = s);
            }).bounds(cx - 110, y + 24, 220, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Confirmer"), b -> {
                confirm = false;
                var br = browser.get();
                if (br == null) status = "Télé pas prête.";
                else br.usePhoneAccount(s -> status = s);
                rebuildWidgets();
            }).bounds(cx - 110, y + 30, 106, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Annuler"), b -> {
                confirm = false;
                rebuildWidgets();
            }).bounds(cx + 4, y + 30, 106, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Retour"), b -> onClose())
                .bounds(cx - 40, y + 56, 80, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 60, 0xFFFFFF);
        if (confirm) {
            g.drawCenteredString(font, "Cette télé utilisera ton compte Google (connexion par code YouTube).", width / 2, height / 2 - 40, 0xFFD27F);
            g.drawCenteredString(font, "Les joueurs voient ce que tu affiches. Tout reste sur ce PC.", width / 2, height / 2 - 28, 0xFFD27F);
        } else {
            g.drawCenteredString(font, "Compte Google/YouTube de cette télé (gardé sur ton PC uniquement).", width / 2, height / 2 - 36, 0xAAAAAA);
        }
        if (!status.isEmpty()) g.drawCenteredString(font, status, width / 2, height / 2 + 84, 0x7FFF7F);
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
