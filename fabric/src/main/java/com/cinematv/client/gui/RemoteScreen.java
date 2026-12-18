package com.cinematv.client.gui;

import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.client.BrowserManager;
import com.cinematv.client.ClientHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Télécommande tenue en main : on clique ses touches à la souris. Le jeu reste visible derrière. */
public class RemoteScreen extends Screen {
    private record Key(int x, int y, int w, int h, String label, int color, Runnable action) {}

    private static final int W = 96, H = 250;
    private final ScreenBlockEntity be;
    private final List<Key> keys = new ArrayList<>();
    private int left, top, savedVolume = 50;
    private Key pressed;
    private int pressedTicks;

    public RemoteScreen(ScreenBlockEntity be) {
        super(Component.literal("Télécommande"));
        this.be = be;
    }

    @Override
    protected void init() {
        com.cinematv.client.MediaCache.get().refresh(); // vidéos ajoutées au dossier serveur depuis la dernière fois
        keys.clear();
        left = width - W - 30;
        top = Math.max(4, height / 2 - H / 2);
        int x = left, y = top;
        key(x + 8, y + 8, 14, 14, "⏻", 0xFFD32F2F, this::power);
        key(x + W - 22, y + 8, 14, 14, "⌂", 0xFF424242, () -> go("tvos:home"));
        for (int i = 0; i < 10; i++) {
            int d = i == 9 ? 0 : i + 1, c = i == 9 ? 1 : i % 3, r = i / 3;
            key(x + 12 + c * 25, y + 30 + r * 18, 22, 15, String.valueOf(d), 0xFF2A2A2A, () -> webKey(GLFW.GLFW_KEY_0 + d));
        }
        key(x + 62, y + 84, 22, 15, "⌨", 0xFF1565C0, this::keyboard);
        int cx = x + W / 2, cy = y + 128;
        key(cx - 11, cy - 30, 22, 16, "▲", 0xFF333333, () -> nav("up", GLFW.GLFW_KEY_UP));
        key(cx - 11, cy + 14, 22, 16, "▼", 0xFF333333, () -> nav("down", GLFW.GLFW_KEY_DOWN));
        key(cx - 34, cy - 8, 20, 16, "◀", 0xFF333333, () -> nav("left", GLFW.GLFW_KEY_LEFT));
        key(cx + 14, cy - 8, 20, 16, "▶", 0xFF333333, () -> nav("right", GLFW.GLFW_KEY_RIGHT));
        key(cx - 12, cy - 10, 24, 20, "OK", 0xFF505050, () -> nav("ok", GLFW.GLFW_KEY_ENTER));
        int ry = y + 166;
        key(x + 8, ry, 24, 15, "←", 0xFF2A2A2A, this::back);
        key(x + 36, ry, 24, 15, "⏯", 0xFF2A2A2A, () -> { var e = entry(); if (e != null) e.browser.executeJavaScript(BrowserManager.TOGGLE_JS, e.browser.getURL(), 0); });
        key(x + 64, ry, 24, 15, "🔇", 0xFF2A2A2A, this::mute);
        key(x + 8, ry + 18, 38, 15, "VOL+", 0xFF2A2A2A, () -> volume(1));
        key(x + 50, ry + 18, 38, 15, "VOL-", 0xFF2A2A2A, () -> volume(-1));
        key(x + 8, ry + 40, 38, 13, "PAPEFLIX", 0xFFE50914, () -> go("tvos:papeflix"));
        key(x + 50, ry + 40, 38, 13, "YouTube", 0xFFFFFFFF, () -> go("https://www.youtube.com/tv"));
        key(x + 8, ry + 56, 38, 13, "Twitch", 0xFF9146FF, () -> go("https://www.twitch.tv"));
        key(x + 50, ry + 56, 38, 13, "Accueil", 0xFF1565C0, () -> go("tvos:home"));
    }

    private void key(int x, int y, int w, int h, String label, int color, Runnable action) {
        keys.add(new Key(x, y, w, h, label, color, action));
    }

    private BrowserManager.Entry entry() {
        return be.isPowered() ? BrowserManager.get().request(be) : null;
    }

    private boolean onOs() {
        return be.getUrl().startsWith("tvos:");
    }

    /** Flèches / OK : menus de l'OS, sinon touches clavier pour la page web. */
    private void nav(String osKey, int glfw) {
        var e = entry();
        if (e == null) return;
        if (onOs()) com.cinematv.client.TvOs.key(e, osKey);
        else webKey(glfw);
    }

    private void webKey(int glfw) {
        var e = entry();
        if (e == null || onOs()) return;
        var b = e.browser;
        b.sendKeyPress(Numpad.key(glfw), Numpad.scan(glfw, 0), 0);
        if (glfw == GLFW.GLFW_KEY_ENTER) b.sendKeyTyped((char) 13, 0);
        else if (glfw >= GLFW.GLFW_KEY_0 && glfw <= GLFW.GLFW_KEY_9) b.sendKeyTyped((char) glfw, 0);
        b.sendKeyRelease(Numpad.key(glfw), Numpad.scan(glfw, 0), 0);
    }

    /** Retour : menu précédent de l'OS ; une vidéo Papeflix revient au catalogue ; une page web recule, sinon accueil. */
    /** Écran d'accueil de YouTube TV : là, Retour ramène à l'OS au lieu de la page. */
    private String lastYtBack() {
        var e = entry();
        String u = e == null ? null : e.browser.getURL();
        return u != null && u.matches(".*youtube\\.com/tv/?(#/?)?(browse.*)?$") ? "tv" : "";
    }

    private void back() {
        var e = entry();
        if (e == null) return;
        if (onOs()) com.cinematv.client.TvOs.key(e, "back");
        else if (be.getUrl().startsWith("media:")) go("tvos:papeflix");
        else if (be.getUrl().contains("youtube.com/tv") && !"tv".equals(lastYtBack())) webKey(GLFW.GLFW_KEY_ESCAPE); // YouTube TV gère son propre « retour »
        else if (e.browser.canGoBack()) e.browser.goBack();
        else go("tvos:home");
    }

    private void go(String url) {
        if (!be.isPowered()) return;
        var e = entry();
        // Déjà sur l'OS : simple changement d'ancre, la page ne se recharge pas -> on lui dit où aller
        if (url.startsWith("tvos:") && onOs() && e != null)
            e.browser.executeJavaScript("window.tvGo && tvGo('" + url.substring(5) + "');", e.browser.getURL(), 0);
        ClientHooks.send(be, url, be.getWidth(), be.getHeight(), be.getVolume(), true);
        if (!url.startsWith("tvos:")) keyboard();
    }

    /** Page web : petite recopie de l'écran pour utiliser clavier et souris. */
    private void keyboard() {
        if (be.isPowered() && !onOs()) minecraft.setScreen(new BrowserControlScreen(this, be, true));
    }

    private void power() {
        boolean on = !be.isPowered();
        ClientHooks.send(be, on ? "tvos:" : be.getUrl(), be.getWidth(), be.getHeight(), be.getVolume(), on);
    }

    private void volume(int d) {
        if (!be.isPowered()) return;
        int v = Math.max(0, Math.min(100, be.getVolume() + d));
        ClientHooks.send(be, be.getUrl(), be.getWidth(), be.getHeight(), v, true);
        var e = entry();
        if (e != null) com.cinematv.client.TvOs.volumeOverlay(e, v);
    }

    private void mute() {
        int v = be.getVolume();
        if (v > 0) savedVolume = v;
        volume((v > 0 ? 0 : savedVolume) - v);
    }

    /** Le clavier marche aussi : flèches, Entrée, Retour arrière. */
    @Override
    public boolean keyPressed(int k, int scan, int mods) {
        switch (k) {
            case GLFW.GLFW_KEY_UP -> nav("up", k);
            case GLFW.GLFW_KEY_DOWN -> nav("down", k);
            case GLFW.GLFW_KEY_LEFT -> nav("left", k);
            case GLFW.GLFW_KEY_RIGHT -> nav("right", k);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> nav("ok", GLFW.GLFW_KEY_ENTER);
            case GLFW.GLFW_KEY_BACKSPACE -> back();
            default -> { return super.keyPressed(k, scan, mods); }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (Key k : keys) {
            if (mx >= k.x && mx < k.x + k.w && my >= k.y && my < k.y + k.h) {
                pressed = k;
                pressedTicks = 3;
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.8f, 0.15f));
                k.action.run();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void tick() {
        if (pressedTicks > 0 && --pressedTicks == 0) pressed = null;
        if (be.isRemoved()) onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        // Boîtier
        g.fill(left + 2, top, left + W - 2, top + H, 0xFF151515);
        g.fill(left, top + 2, left + W, top + H - 2, 0xFF151515);
        g.fill(left + 3, top + 3, left + W - 3, top + 5, 0xFF2C2C2C);
        int cx = left + W / 2, cy = top + 128;
        g.fill(cx - 38, cy - 34, cx + 38, cy + 34, 0xFF222222);
        for (Key k : keys) {
            boolean hover = mx >= k.x && mx < k.x + k.w && my >= k.y && my < k.y + k.h;
            int off = k == pressed ? 1 : 0;
            g.fill(k.x, k.y + off, k.x + k.w, k.y + k.h + off, hover ? brighten(k.color) : k.color);
            int txt = k.color == 0xFFFFFFFF ? 0xFFE62117 : 0xFFFFFFFF;
            g.pose().pushPose();
            float s = font.width(k.label) > k.w - 2 ? 0.6f : 1f;
            g.pose().translate(k.x + k.w / 2f, k.y + off + k.h / 2f - 4 * s + 0.5f, 0);
            g.pose().scale(s, s, 1);
            g.drawCenteredString(font, k.label, 0, 0, txt);
            g.pose().popPose();
        }
        g.drawCenteredString(font, "CINEMATV", cx, top + H - 14, 0xFF777777);
        g.drawCenteredString(font, (be.isPowered() ? "● " : "○ ") + "Vol " + be.getVolume(), cx, top + H + 4,
                be.isPowered() ? 0xFF7CFC7C : 0xFFAAAAAA);
    }

    private static int brighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 40), gr = Math.min(255, ((c >> 8) & 255) + 40), b = Math.min(255, (c & 255) + 40);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    @Override
    public void renderBackground(GuiGraphics g) {}

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
