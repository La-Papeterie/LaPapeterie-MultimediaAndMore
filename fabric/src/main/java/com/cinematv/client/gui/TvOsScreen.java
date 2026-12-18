package com.cinematv.client.gui;

import com.minephone.client.web.Web;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.client.ClientHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** L'OS de la télé : écran d'accueil avec applis, barre d'adresse, réglages. */
public class TvOsScreen extends Screen {
    private static final int BG_TOP = 0xF0101828;
    private static final int BG_BOTTOM = 0xF0050810;
    private static final int ACCENT = 0xFF4FA3FF;

    private record App(String name, int color, String url) {}

    private static final App[] APPS = {
            new App("YouTube", 0xFFE62117, "https://www.youtube.com/tv"),
            new App("Twitch", 0xFF9146FF, "https://www.twitch.tv"),
            new App("Dailymotion", 0xFF0066DC, "https://www.dailymotion.com"),
            new App("Navigateur", 0xFF2E7D32, "https://www.google.com"),
            new App("Papeflix", 0xFFE50914, "papeflix:"),
            new App("Radio", 0xFFF57C00, "radio:"),
            new App("Médias", 0xFF00897B, "media:"),
    };

    private final ScreenBlockEntity be;
    private EditBox urlBox;
    private Component notice;

    public TvOsScreen(ScreenBlockEntity be) {
        super(Component.literal("CinemaTV OS"));
        this.be = be;
    }

    @Override
    protected void init() {
        int cx = width / 2;

        urlBox = new EditBox(font, cx - 150, 52, 240, 20, Component.literal("URL"));
        urlBox.setMaxLength(ScreenBlockEntity.MAX_URL);
        urlBox.setHint(Component.literal("Tape une adresse ou une recherche…"));
        if (be.isPowered()) urlBox.setValue(be.getUrl());
        addRenderableWidget(urlBox);
        addRenderableWidget(Button.builder(Component.literal("Ouvrir"), b -> openUrl(urlBox.getValue()))
                .bounds(cx + 94, 52, 56, 20).build());

        // Grille d'applis
        int tileW = 96, tileH = 44, gap = 6, cols = 3;
        int gridW = cols * tileW + (cols - 1) * gap;
        int gx = cx - gridW / 2, gy = 86;
        for (int i = 0; i < APPS.length; i++) {
            App app = APPS[i];
            int x = gx + (i % cols) * (tileW + gap);
            int y = gy + (i / cols) * (tileH + gap);
            addRenderableWidget(new AppTile(x, y, tileW, tileH, app.name, app.color, () -> launch(app)));
        }
        int last = APPS.length;
        addRenderableWidget(new AppTile(gx + (last % cols) * (tileW + gap), gy + (last / cols) * (tileH + gap),
                tileW, tileH, "Réglages", 0xFF546E7A, () -> minecraft.setScreen(new TvSettingsScreen(this, be))));
        int fx = last + 1;
        addRenderableWidget(new AppTile(gx + (fx % cols) * (tileW + gap), gy + (fx / cols) * (tileH + gap),
                tileW, tileH, "Effets audio", 0xFF8E24AA, () -> minecraft.setScreen(new TvAudioScreen(this, be))));

        // Barre du bas
        int by = height - 30;
        addRenderableWidget(Button.builder(Component.literal(be.isPowered() ? "Éteindre" : "Allumer"), b -> togglePower())
                .bounds(cx - 155, by, 100, 20).build());
        Button control = Button.builder(Component.literal("Contrôler"),
                        b -> minecraft.setScreen(new BrowserControlScreen(this, be)))
                .bounds(cx - 50, by, 100, 20).build();
        control.active = be.isPowered() && !be.getUrl().isEmpty();
        addRenderableWidget(control);
        addRenderableWidget(Button.builder(Component.literal("Fermer"), b -> onClose())
                .bounds(cx + 55, by, 100, 20).build());
    }

    private void launch(App app) {
        if ("media:".equals(app.url)) {
            minecraft.setScreen(new MediaLibraryScreen(this, url -> {
                ClientHooks.send(be, url, be.getWidth(), be.getHeight(), be.getVolume(), true);
                minecraft.setScreen(new BrowserControlScreen(this, be));
            }));
            return;
        }
        if ("papeflix:".equals(app.url)) {
            minecraft.setScreen(new PapeflixScreen(this, url -> {
                ClientHooks.send(be, url, be.getWidth(), be.getHeight(), be.getVolume(), true);
                minecraft.setScreen(new BrowserControlScreen(this, be));
            }));
            return;
        }
        if ("radio:".equals(app.url)) {
            minecraft.setScreen(new RadioScreen(this, url -> {
                ClientHooks.send(be, url, be.getWidth(), be.getHeight(), be.getVolume(), true);
                minecraft.setScreen(new BrowserControlScreen(this, be));
            }));
            return;
        }
        openUrl(app.url);
    }

    private void openUrl(String input) {
        String url = normalize(input);
        if (url.isEmpty()) return;
        ClientHooks.send(be, url, be.getWidth(), be.getHeight(), be.getVolume(), true);
        if (!Web.isInitialized()) {
            notice = Component.literal("Le navigateur se prépare (premier lancement : téléchargement de Chromium)…");
            return;
        }
        minecraft.setScreen(new BrowserControlScreen(this, be));
    }

    private void togglePower() {
        boolean on = !be.isPowered();
        String url = be.getUrl().isEmpty() ? "https://www.youtube.com/tv" : be.getUrl();
        ClientHooks.send(be, on ? url : be.getUrl(), be.getWidth(), be.getHeight(), be.getVolume(), on);
        onClose();
    }

    /** "youtube.com" -> https://youtube.com ; "chats drôles" -> recherche Google. */
    public static String normalize(String input) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) return "";
        String lower = s.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) return s;
        if (!s.contains(" ") && s.contains(".")) return "https://" + s;
        return "https://www.google.com/search?q=" + URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (urlBox.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            openUrl(urlBox.getValue());
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
        g.fill(0, 0, width, 22, 0xC0000000);
        g.drawString(font, "CinemaTV OS", 8, 7, ACCENT);
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        g.drawString(font, time, width - font.width(time) - 8, 7, 0xFFFFFFFF);
        String status = be.isPowered() ? "● Allumé" : "○ Éteint";
        g.drawCenteredString(font, status + "  —  " + be.getWidth() + "×" + be.getHeight() + " blocs",
                width / 2, 7, be.isPowered() ? 0xFF7CFC7C : 0xFFAAAAAA);
        g.drawCenteredString(font, "Où veux-tu aller ?", width / 2, 38, 0xFFDDDDDD);
        super.render(g, mouseX, mouseY, partialTick);
        if (notice != null) {
            g.drawCenteredString(font, notice, width / 2, height - 48, 0xFFFFC857);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
