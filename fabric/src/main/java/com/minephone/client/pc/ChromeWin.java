package com.minephone.client.pc;

import com.minephone.client.web.Web;
import com.minephone.client.web.WebBrowser;
import com.minephone.MinePhone;
import com.minephone.client.gui.Ui;
import com.minephone.client.gui.apps.BrowserApp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Chrome : le vrai navigateur (Chromium) sur l'ordinateur. Il faut le Wi-Fi ; le son passe aussi par le Bluetooth. */
public class ChromeWin extends Win {
    public static ChromeWin current;
    private static int counter;
    private WebBrowser browser;
    private ResourceLocation tex;
    private int resW, resH, bx, by, bw, bh, ticks;
    private final PcField url = new PcField("Rechercher sur Google ou saisir une URL");
    private String pending = "https://www.google.com";

    public ChromeWin() {
        super("Chrome", "chrome", 420, 280);
        url.maxLen = 1024;
        url.onEnter = v -> {
            go(BrowserApp.normalize(v));
            if (os != null) os.focused = null;
        };
    }

    public static WebBrowser currentBrowser() {
        return current == null ? null : current.browser;
    }

    private void go(String u) {
        if (u.isEmpty()) return;
        url.value = u;
        if (browser != null) browser.loadURL(u);
        else pending = u;
    }

    private void ensure() {
        if (browser != null || os == null || !os.online || !Web.isInitialized()) return;
        resW = Math.max(320, bw * 2);
        resH = Math.max(240, bh * 2);
        try {
            browser = Web.createBrowser(pending, false, resW, resH);
            browser.setDevice(com.minephone.client.web.WebBrowser.Device.PC);
            tex = new ResourceLocation(MinePhone.MODID, "pc_chrome/" + counter++);
            var r = browser.getRenderer();
            Minecraft.getInstance().getTextureManager().register(tex, new AbstractTexture() {
                @Override
                public int getId() {
                    return r.getTextureID();
                }

                @Override
                public void load(ResourceManager m) {}

                @Override
                public void releaseId() {}
            });
        } catch (Throwable t) {
            MinePhone.LOGGER.warn("Chrome indisponible : {}", t.toString());
        }
    }

    @Override
    public void render(GuiGraphics g, int cx, int cy, int cw, int ch, int mx, int my) {
        // Barre d'adresse
        g.fill(cx, cy, cx + cw, cy + 22, 0xFFDEE1E6);
        String[] ic = {"‹", "›", "⟳"};
        for (int i = 0; i < 3; i++) {
            int k = i;
            Pc.centered(g, ic[i], cx + 10 + i * 16, cy + 7, 0xFF444444);
            os.hit(cx + 2 + i * 16, cy + 2, 16, 18, () -> {
                if (browser == null) return;
                switch (k) {
                    case 0 -> browser.goBack();
                    case 1 -> browser.goForward();
                    default -> browser.reload();
                }
            });
        }
        url.render(os, g, cx + 52, cy + 3, cw - 58, 16);
        bx = cx;
        by = cy + 22;
        bw = cw;
        bh = ch - 22;
        if (os.online) ensure();
        if (!os.online) {
            g.fill(bx, by, bx + bw, by + bh, 0xFFFFFFFF);
            Pc.centered(g, "Aucune connexion Internet", bx + bw / 2, by + bh / 2 - 10, 0xFF333333);
            Pc.centered(g, "Connecte l'ordinateur au Wi-Fi (Paramètres → Réseau)", bx + bw / 2, by + bh / 2 + 4, 0xFF777777);
            return;
        }
        if (browser == null) {
            g.fill(bx, by, bx + bw, by + bh, 0xFFFFFFFF);
            Pc.centered(g, Web.isInitialized() ? "Chargement…" : "Préparation du navigateur…", bx + bw / 2, by + bh / 2, 0xFF777777);
            return;
        }
        if (Math.abs(resW - bw * 2) > 8 || Math.abs(resH - bh * 2) > 8) {
            resW = Math.max(320, bw * 2);
            resH = Math.max(240, bh * 2);
            browser.resize(resW, resH);
        }
        g.blit(tex, bx, by, bw, bh, 0f, 0f, resW, resH, resW, resH);
    }

    private boolean inside(double mx, double my) {
        return browser != null && Ui.in(mx, my, bx, by, bw, bh);
    }

    private int px(double mx) {
        return (int) ((mx - bx) * resW / bw);
    }

    private int py(double my) {
        return (int) ((my - by) * resH / bh);
    }

    @Override
    public boolean press(double mx, double my, int b) {
        if (!inside(mx, my)) return false;
        os.focused = null;
        browser.setFocus(true);
        browser.sendMousePress(px(mx), py(my), b);
        return true;
    }

    @Override
    public void release(double mx, double my, int b) {
        if (inside(mx, my)) browser.sendMouseRelease(px(mx), py(my), b);
    }

    @Override
    public void move(double mx, double my) {
        if (inside(mx, my)) browser.sendMouseMove(px(mx), py(my));
    }

    @Override
    public boolean scrollAt(double mx, double my, double d) {
        if (!inside(mx, my)) return false;
        browser.sendMouseWheel(px(mx), py(my), d, 0);
        return true;
    }

    @Override
    public boolean keyFull(int key, int scan, int mods) {
        if (browser == null) return false;
        int k = BrowserApp.numpad(key);
        browser.sendKeyPress(k, k == key ? scan : org.lwjgl.glfw.GLFW.glfwGetKeyScancode(k), mods);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (browser == null) return false;
        int k = BrowserApp.numpad(key);
        browser.sendKeyRelease(k, k == key ? scan : org.lwjgl.glfw.GLFW.glfwGetKeyScancode(k), mods);
        return true;
    }

    @Override
    public boolean chr(char c) {
        if (browser == null || c == 0) return false;
        browser.sendKeyTyped(c, 0);
        return true;
    }

    @Override
    public void tick() {
        current = this;
        if (browser == null) return;
        if (++ticks % 5 == 0) com.minephone.client.BackgroundMedia.applyVolume(browser);
        if (ticks % 10 == 0 && os.focused != url) {
            String cur = browser.getURL();
            if (cur != null && !cur.isEmpty()) url.value = cur;
        }
        if (!os.online) closeBrowser();
    }

    private void closeBrowser() {
        if (browser != null) browser.close();
        browser = null;
        if (tex != null) Minecraft.getInstance().getTextureManager().release(tex);
        tex = null;
    }

    @Override
    public void closed() {
        if (current == this) current = null;
        closeBrowser();
    }
}
