package com.cinematv.client.gui;

import com.minephone.client.web.WebBrowser;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.client.BrowserManager;
import com.cinematv.client.ClientHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Contrôle le navigateur de l'écran (souris + clavier transmis à Chromium).
 * C'est le même navigateur que celui affiché dans le monde : ce que tu fais ici
 * se voit en direct sur l'écran, et l'URL est partagée avec les autres joueurs.
 */
public class BrowserControlScreen extends Screen {
    private static final int BAR = 24;

    private final Screen parent;
    private final ScreenBlockEntity be;
    private EditBox urlBox;
    private int bx, by, bw, bh; // zone d'affichage du navigateur (coordonnées GUI)
    private int ticks;

    /** Petite fenêtre (télé + télécommande) : le monde reste visible, Entrée rend la main à la télécommande. */
    private final boolean mini;

    public BrowserControlScreen(Screen parent, ScreenBlockEntity be) {
        this(parent, be, false);
    }

    public BrowserControlScreen(Screen parent, ScreenBlockEntity be, boolean mini) {
        super(Component.literal("Navigateur"));
        this.parent = parent;
        this.be = be;
        this.mini = mini;
    }

    private WebBrowser browser() {
        BrowserManager.Entry e = BrowserManager.get().request(be);
        return e == null ? null : e.browser;
    }

    @Override
    protected void init() {
        // Ouvrir le contrôle = devenir le diffuseur : son navigateur tourne ici et l'image/le son partent aux autres.
        var me = minecraft.player;
        if (me != null && !me.getUUID().equals(be.getController())) {
            com.cinematv.client.ClientHooks.send(be, be.getUrl(), be.getWidth(), be.getHeight(), be.getVolume(), true);
            be.clientClaim(me.getUUID());
        }
        int x = 4;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> { var br = browser(); if (br != null) br.goBack(); })
                .bounds(x, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { var br = browser(); if (br != null) br.goForward(); })
                .bounds(x += 22, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("↻"), b -> { var br = browser(); if (br != null) br.reload(); })
                .bounds(x += 22, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Accueil"), b -> minecraft.setScreen(parent))
                .bounds(x += 22, 2, 50, 20).build());
        x += 54;
        addRenderableWidget(Button.builder(Component.literal("Compte"), b -> minecraft.setScreen(new AccountScreen(this, this::browser)))
                .bounds(width - 100, 2, 56, 20).build());
        urlBox = new EditBox(font, x, 4, width - x - 104, 16, Component.literal("URL"));
        urlBox.setMaxLength(ScreenBlockEntity.MAX_URL);
        urlBox.setValue(be.getUrl());
        addRenderableWidget(urlBox);
        addRenderableWidget(Button.builder(Component.literal("OK"), b -> go())
                .bounds(width - 40, 2, 36, 20).build());
        layoutBrowser();
        // Celui qui pilote l'écran devient la référence de synchro pour les autres joueurs.
        if (be.isPowered() && !be.getUrl().isEmpty()) {
            ClientHooks.send(be, be.getUrl(), be.getWidth(), be.getHeight(), be.getVolume(), true);
        }
        var br = browser();
        if (br != null) br.setFocus(true);
    }

    /** Garde le format de l'écran (bandes noires si besoin). */
    private void layoutBrowser() {
        int availW = mini ? width * 3 / 5 : width - 8, availH = height - BAR - 4;
        double ratio = mini ? 9 / 16.0 : (double) be.getHeight() / be.getWidth();
        bw = availW;
        bh = (int) (availW * ratio);
        if (bh > availH) {
            bh = availH;
            bw = (int) (availH / ratio);
        }
        bx = mini ? 8 : (width - bw) / 2;
        by = BAR + (availH - bh) / 2;
    }

    private void go() {
        String url = TvOsScreen.normalize(urlBox.getValue());
        if (url.isEmpty()) return;
        BrowserManager.Entry e = BrowserManager.get().browser(be.getBlockPos(), 0);
        if (e != null) {
            e.loadedUrl = url;
            e.browser.loadURL(url);
        }
        ClientHooks.send(be, url, be.getWidth(), be.getHeight(), be.getVolume(), true);
        urlBox.setFocused(false);
        setFocused(null);
    }

    @Override
    public void tick() {
        // Partage la page courante avec les autres joueurs quand on navigue par clics.
        if (++ticks % 20 != 0) return;
        BrowserManager.Entry e = BrowserManager.get().browser(be.getBlockPos(), 0);
        if (e == null) return;
        String cur = e.browser.getURL();
        if (cur != null && !cur.isEmpty() && !cur.equals(be.getUrl())
                && !ScreenBlockEntity.sanitizeUrl(cur).isEmpty()) {
            e.loadedUrl = cur;
            ClientHooks.send(be, cur, be.getWidth(), be.getHeight(), be.getVolume(), true);
            if (!urlBox.isFocused()) urlBox.setValue(cur);
        }
    }

    private boolean inBrowser(double mx, double my) {
        return mx >= bx && mx < bx + bw && my >= by && my < by + bh;
    }

    private int toBrowserX(double mx) {
        BrowserManager.Entry e = BrowserManager.get().browser(be.getBlockPos(), 0);
        return e == null ? 0 : (int) ((mx - bx) * e.resW / bw);
    }

    private int toBrowserY(double my) {
        BrowserManager.Entry e = BrowserManager.get().browser(be.getBlockPos(), 0);
        return e == null ? 0 : (int) ((my - by) * e.resH / bh);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        var br = browser();
        if (br != null && inBrowser(mx, my)) {
            urlBox.setFocused(false);
            setFocused(null);
            br.setFocus(true);
            br.sendMousePress(toBrowserX(mx), toBrowserY(my), button);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        var br = browser();
        if (br != null && inBrowser(mx, my)) {
            br.sendMouseRelease(toBrowserX(mx), toBrowserY(my), button);
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        var br = browser();
        if (br != null && inBrowser(mx, my)) br.sendMouseMove(toBrowserX(mx), toBrowserY(my));
        super.mouseMoved(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        var br = browser();
        if (br != null && inBrowser(mx, my)) {
            br.sendMouseMove(toBrowserX(mx), toBrowserY(my));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        var br = browser();
        if (br != null && inBrowser(mx, my)) {
            br.sendMouseWheel(toBrowserX(mx), toBrowserY(my), delta, 0);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (mini && !urlBox.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            var br = browser();
            if (br != null) {
                br.sendKeyPress(Numpad.key(key), Numpad.scan(key, scan), mods);
                br.sendKeyTyped((char) 13, mods);
                br.sendKeyRelease(Numpad.key(key), Numpad.scan(key, scan), mods);
            }
            minecraft.setScreen(parent);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (urlBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                go();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        var br = browser();
        if (br != null) {
            br.sendKeyPress(Numpad.key(key), Numpad.scan(key, scan), mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        var br = browser();
        if (!urlBox.isFocused() && br != null) {
            br.sendKeyRelease(Numpad.key(key), Numpad.scan(key, scan), mods);
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c == 0) return false;
        var br = browser();
        if (!urlBox.isFocused() && br != null) {
            br.sendKeyTyped(c, mods);
            return true;
        }
        return super.charTyped(c, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        if (mini) {
            g.fill(0, 0, width, BAR, 0xC01A2233);
            g.fill(bx - 3, by - 3, bx + bw + 3, by + bh + 3, 0xFF101010);
            g.drawString(font, "Clavier + souris actifs  ·  Entrée : retour à la télécommande", bx, by + bh + 6, 0xFFDDDDDD);
        } else {
            g.fill(0, 0, width, height, 0xFF000000);
            g.fill(0, 0, width, BAR, 0xFF1A2233);
        }
        BrowserManager.Entry e = BrowserManager.get().request(be);
        if (e != null) {
            g.blit(e.texture, bx, by, bw, bh, 0f, 0f, e.resW, e.resH, e.resW, e.resH);
        } else {
            g.drawCenteredString(font, "Chargement du navigateur…", width / 2, height / 2, 0xFFAAAAAA);
        }
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public void removed() {
        BrowserManager.Entry e = BrowserManager.get().browser(be.getBlockPos(), 0);
        if (e != null) e.browser.setFocus(false);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
