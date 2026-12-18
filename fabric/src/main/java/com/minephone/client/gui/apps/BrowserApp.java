package com.minephone.client.gui.apps;

import com.minephone.client.web.Web;
import com.minephone.client.web.WebBrowser;
import com.minephone.MinePhone;
import com.minephone.client.ClientPhone;
import com.minephone.client.gui.App;
import com.minephone.client.gui.TextField;
import com.minephone.client.gui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Internet (et YouTube) : un vrai navigateur Chromium (MCEF) au format portrait. */
public class BrowserApp extends App {
    private static final float RES = 2.4f;
    static final String MOBILE_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
    private String mobileFor = "";
    private static int counter;

    private final String home;
    private final boolean appMode;
    private String pending;
    private WebBrowser browser;
    private ResourceLocation tex;
    private int resW, resH, bx, by, bw, bh, wantW, wantH, stable;
    private final TextField url = new TextField("Rechercher ou saisir un site");
    private int ticks;
    private long lastSwipe;
    private static BrowserApp current;
    /** Un champ de saisie de la page a le focus (signalé par la page via la console). */
    public static volatile boolean webInput;
    private static final String FOCUS_JS = "(function(){if(window.__mpFocus)return;window.__mpFocus=1;"
            + "var f=function(){var a=document.activeElement;var t=a&&(a.tagName==='INPUT'||a.tagName==='TEXTAREA'||a.isContentEditable);"
            + "console.log('MPFOCUS|'+(t?1:0));};document.addEventListener('focusin',f,true);document.addEventListener('focusout',function(){setTimeout(f,0);},true);f();})();";

    /** Volume appliqué tout de suite au navigateur ouvert (boutons de volume). */
    public static com.minephone.client.web.WebBrowser currentBrowser() {
        return current == null ? null : current.browser;
    }

    public static void applyVolumeCurrent() {
        if (current != null && current.browser != null) com.minephone.client.BackgroundMedia.applyVolume(current.browser);
    }

    /** Clé de lecture en arrière-plan (null = navigateur fermé en quittant l'appli). */
    private final String persist;

    public BrowserApp(String home, boolean appMode) {
        this(home, appMode, null);
    }

    public BrowserApp(String home, boolean appMode, String persist) {
        this.persist = persist;
        this.home = home;
        this.appMode = appMode;
        url.maxLen = 1024;
        url.onEnter = v -> {
            go(normalize(v));
            os.focused = null;
        };
    }

    @Override
    public void open(String arg) {
        pending = arg.isEmpty() ? home : normalize(arg);
        url.value = pending;
    }

    public static String normalize(String s) {
        s = s.trim();
        if (s.isEmpty()) return "";
        if (s.matches("(?i)^[a-z]+://.*")) return s;
        if (!s.contains(" ") && s.contains(".")) return "https://" + s;
        return "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
    }

    private void go(String u) {
        if (u.isEmpty()) return;
        url.value = u;
        if (browser != null) browser.loadURL(u);
        else pending = u;
    }

    private void layout() {
        bx = x;
        by = y + TOP;
        bw = w;
        bh = h - TOP - (appMode ? 12 : 34);
    }

    private void ensure() {
        if (browser == null && persist != null) {
            var bg = com.minephone.client.BackgroundMedia.get(persist);
            if (bg != null) {
                browser = bg.browser;
                tex = bg.tex;
                resW = bg.resW;
                resH = bg.resH;
                return;
            }
        }
        if (browser != null || !ClientPhone.internet()) return;
        if (!Web.isInitialized()) return;
        layout();
        resW = Math.max(200, (int) (bw * RES));
        resH = Math.max(200, (int) (bh * RES));
        try {
            browser = Web.createBrowser(pending == null ? home : pending, false, resW, resH);
            browser.setDevice(com.minephone.client.web.WebBrowser.Device.PHONE);
            if (persist == null) {
                com.minephone.client.MobileUa.mark(browser);
                browser.loadURL(pending == null ? home : pending);
            }
            tex = new ResourceLocation(MinePhone.MODID, "phone_browser/" + counter++);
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
            if (persist != null) com.minephone.client.BackgroundMedia.put(persist, browser, tex, resW, resH, persist);
        } catch (Throwable t) {
            MinePhone.LOGGER.warn("Navigateur indisponible : {}", t.toString());
        }
    }

    @Override
    public void tick() {
        current = this;
        if (browser != null && ticks % 5 == 0) com.minephone.client.BackgroundMedia.applyVolume(browser);
        if (browser != null && ++ticks % 10 == 0 && os.focused != url) {
            String cur = browser.getURL();
            browser.executeJavaScript(FOCUS_JS, cur == null ? "" : cur, 0);
            // YouTube Music : page d'erreur (« Une erreur s'est produite », hors ligne, plantage du rendu)
            // → rechargement automatique, au plus toutes les 15 s.
            if (persist != null && ticks % 60 == 0) {
                browser.executeJavaScript("(function(){try{var v=document.querySelector('video');if(v&&!v.paused)return;var t=(document.body&&document.body.innerText)||'';"
                        + "var bad=/erreur s.est produite|something went wrong|une erreur est survenue|aw, snap/i.test(t.substring(0,3000))"
                        + "||!!document.querySelector('yt-player-error-message-renderer');"
                        + "if(bad&&!window.__mpReload){window.__mpReload=1;setTimeout(function(){location.reload();},1500);}}catch(e){}})();", cur, 0);
            }
            if (persist == null && cur != null && !cur.isEmpty() && !cur.equals(mobileFor)) {
                mobileFor = cur;
                // Version mobile : user-agent Android (YouTube y sert des vidéos lisibles par Chromium, pas le HLS d'iOS) (détection côté JS) et viewport à la largeur de l'écran.
                browser.executeJavaScript("(function(){try{var ua='" + MOBILE_UA + "';"
                        + "Object.defineProperty(navigator,'userAgent',{get:function(){return ua}});"
                        + "Object.defineProperty(navigator,'platform',{get:function(){return 'Linux armv8l'}});"
                        + "Object.defineProperty(navigator,'maxTouchPoints',{get:function(){return 5}});"
                        + "var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';"
                        + "(document.head||document.documentElement).appendChild(m);}"
                        + "m.content='width=device-width, initial-scale=1';}catch(e){}})();", cur, 0);
            }
            if (cur != null && !cur.isEmpty()) url.value = cur;
        }
    }

    @Override
    public boolean landscapeOk() {
        return home.contains("youtube");
    }

    @Override
    public void close() {
        webInput = false;
        if (current == this) current = null;
        if (persist != null) {
            // La musique continue : le navigateur reste ouvert en arrière-plan.
            if (browser != null) browser.setFocus(false);
            browser = null;
            return;
        }
        if (browser != null) {
            browser.close();
            browser = null;
        }
        if (tex != null) Minecraft.getInstance().getTextureManager().release(tex);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        layout();
        ensure();
        if (browser != null) {
            // Rotation paysage/portrait : la page est redimensionnée à la nouvelle taille (YouTube Music compris).
            int rw = Math.max(200, (int) (bw * RES)), rh = Math.max(200, (int) (bh * RES));
            // seulement quand la forme change vraiment et que la taille est stable (pas pendant l'animation de rotation)
            if (rw == wantW && rh == wantH) stable++;
            else {
                wantW = rw;
                wantH = rh;
                stable = 0;
            }
            if ((rw > rh) != (resW > resH) && stable >= 10) {
                resW = rw;
                resH = rh;
                browser.resize(rw, rh);
                var bg = persist == null ? null : com.minephone.client.BackgroundMedia.get(persist);
                if (bg != null) {
                    bg.resW = rw;
                    bg.resH = rh;
                }
            }
        }
        g.fill(x, y, x + w, y + h, appMode ? 0xFF0F0F0F : Ui.bg());
        if (browser != null) {
            g.blit(tex, bx, by, bw, bh, 0f, 0f, resW, resH, resW, resH);
        } else {
            String msg = !ClientPhone.internet() ? "Pas de connexion Internet"
                    : !Web.isInitialized() ? "Préparation du navigateur…" : "Chargement…";
            Ui.centered(g, msg, x + w / 2, y + h / 2, Ui.sub());
            if (!ClientPhone.internet())
                Ui.centered(g, "Active le Wi-Fi dans Réglages", x + w / 2, y + h / 2 + 12, Ui.sub());
        }
        // Zone navigateur (clics transmis à Chromium)
        os.hit(bx, by, bw, bh, () -> {});
        renderCast(g, mx, my);
        // Google refuse les navigateurs pilotés : connexion dans une vraie fenêtre du navigateur, même profil
        String cu = browser == null ? null : browser.getURL();
        if (com.minephone.client.web.Web.loggingIn()) {
            Ui.roundRect(g, x + 6, y + h - 56, w - 12, 18, 9, 0xEE1C1C1E);
            Ui.fit(g, "Connecte-toi dans la fenêtre, puis ferme-la", x + w / 2f, y + h - 51, w - 20, 1f, 0xFFFFFFFF, true);
        } else if (cu != null && cu.contains("accounts.google.com")) {
            Ui.roundRect(g, x + 6, y + h - 56, w - 12, 18, 9, Ui.BLUE);
            Ui.fit(g, "Connexion bloquée ? Ouvrir dans le navigateur", x + w / 2f, y + h - 51, w - 20, 1f, 0xFFFFFFFF, true);
            os.hit(x + 6, y + h - 56, w - 12, 18, () -> {
                com.minephone.client.web.Web.login(cu);
                close();
            });
        }
        if (appMode) {
            g.fill(x, y + h - 12, x + w, y + h, 0xFF0F0F0F);
            return;
        }
        int ty = y + h - 34;
        g.fill(x, ty, x + w, y + h, Ui.dark() ? 0xFF1C1C1E : 0xFFF2F2F7);
        url.render(os, g, x + 6, ty + 3, w - 12, 16, Ui.dark() ? 0xFF2C2C2E : 0xFFE3E3E8);
        String[] icons = {"‹", "›", "⟳", "⌂"};
        for (int i = 0; i < 4; i++) {
            int cx = x + w * (2 * i + 1) / 8;
            Ui.centered(g, icons[i], cx, ty + 22, Ui.BLUE);
            int k = i;
            os.hit(cx - w / 8, ty + 20, w / 4, 12, () -> {
                if (browser == null) return;
                switch (k) {
                    case 0 -> browser.goBack();
                    case 1 -> browser.goForward();
                    case 2 -> browser.reload();
                    default -> go(home);
                }
            });
        }
    }

    // ---------- Cast vers un écran CinemaTV ----------

    /** Icône « cast » : écran avec ondes, comme sur YouTube. */
    private static void castIcon(GuiGraphics g, int x, int y, int c) {
        g.fill(x, y, x + 12, y + 1, c);
        g.fill(x + 11, y, x + 12, y + 9, c);
        g.fill(x + 6, y + 8, x + 12, y + 9, c);
        g.fill(x, y, x + 1, y + 3, c);
        g.fill(x, y + 7, x + 2, y + 9, c);
        g.fill(x, y + 4, x + 1, y + 5, c);
        g.fill(x + 1, y + 5, x + 3, y + 6, c);
        g.fill(x + 3, y + 6, x + 4, y + 9, c);
    }

    private void renderCast(GuiGraphics g, int mx, int my) {
        if (browser == null) return;
        boolean video = com.minephone.client.Cast.videoId(browser.getURL()) != null;
        boolean casting = com.minephone.client.Cast.castingTo != 0;
        castChip = null;
        remote = null;
        if (!video && !casting && !com.minephone.client.Cast.open) return;
        // bouton flottant à droite, au-dessus de la barre du bas de YouTube (hors des icônes du lecteur)
        int cx = bx + bw - 30, cy = by + bh - 64;
        castChip = new int[]{cx, cy, 24, 24};
        Ui.circle(g, cx + 12, cy + 12, 13, 0x50000000);
        Ui.circle(g, cx + 12, cy + 12, 12, casting ? 0xFF1A73E8 : 0xF0202124);
        castIcon(g, cx + 6, cy + 7, 0xFFFFFFFF);
        os.hit(cx, cy, 24, 24, () -> {
            if (com.minephone.client.Cast.open) com.minephone.client.Cast.open = false;
            else com.minephone.client.Cast.ask();
        });
        if (casting && !com.minephone.client.Cast.open) renderRemote(g, mx, my);
        if (!com.minephone.client.Cast.open) return;
        // feuille de choix de l'écran
        os.hit(x, y, w, h, () -> com.minephone.client.Cast.open = false);
        g.fill(x, y, x + w, y + h, 0x80000000);
        var list = com.minephone.client.Cast.screens;
        int rows = Math.max(1, list.size()) + (casting ? 1 : 0);
        int sh = 30 + rows * 22 + 8, sy = y + h - sh - 6;
        Ui.roundRect(g, x + 6, sy, w - 12, sh, 12, Ui.dark() ? 0xFF2C2C2E : 0xFFFFFFFF);
        os.hit(x + 6, sy, w - 12, sh, () -> {});
        castIcon(g, x + 16, sy + 10, Ui.fg());
        Ui.text(g, "§lDiffuser sur un écran", x + 34, sy + 11, Ui.fg());
        int ry = sy + 28;
        if (com.minephone.client.Cast.loading) {
            Ui.text(g, "Recherche des écrans…", x + 16, ry + 6, Ui.sub());
        } else if (list.isEmpty()) {
            Ui.text(g, "Aucun écran à proximité", x + 16, ry + 6, Ui.sub());
        }
        for (var s : list) {
            long pos = s.getLong("pos");
            boolean cur = pos == com.minephone.client.Cast.castingTo;
            if (Ui.in(mx, my, x + 10, ry, w - 20, 20)) Ui.roundRect(g, x + 10, ry, w - 20, 20, 6, Ui.dark() ? 0x22FFFFFF : 0x11000000);
            Ui.roundRect(g, x + 14, ry + 4, 16, 11, 2, cur ? Ui.BLUE : (s.getBoolean("on") ? 0xFF34C759 : 0xFF8E8E93));
            g.fill(x + 19, ry + 15, x + 25, ry + 16, Ui.sub());
            Ui.text(g, Ui.clip(Ui.font(), s.getString("name"), w - 90), x + 36, ry + 3, Ui.fg());
            Ui.scaled(g, s.getInt("d") + " m" + (cur ? " · diffusion en cours" : ""), x + 36, ry + 12, 0.7f, Ui.sub(), false);
            if (video) os.hit(x + 10, ry, w - 20, 20, () -> com.minephone.client.Cast.send(browser, pos));
            ry += 22;
        }
        if (casting) {
            Ui.roundRect(g, x + 14, ry + 2, w - 28, 18, 9, 0xFFFF3B30);
            Ui.centered(g, "Arrêter la diffusion", x + w / 2, ry + 7, 0xFFFFFFFF);
            os.hit(x + 14, ry + 2, w - 28, 18, com.minephone.client.Cast::stop);
        }
    }

    /** Télécommande de la télé pendant la diffusion : image de l'écran, titre, avance, lecture/pause. */
    private int[] remote;

    private static String clock(double s) {
        int t = (int) Math.max(0, s);
        return t >= 3600 ? String.format("%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) : String.format("%d:%02d", t / 60, t % 60);
    }

    private void renderRemote(GuiGraphics g, int mx, int my) {
        int pw = bw - 12, ph = 92, px = bx + 6, py = by + bh - 70 - ph;
        remote = new int[]{px, py, pw, ph};
        os.hit(px, py, pw, ph, () -> {});
        Ui.roundRect(g, px - 1, py - 1, pw + 2, ph + 2, 11, 0x60000000);
        Ui.roundRect(g, px, py, pw, ph, 10, 0xF0202124);
        // miniature : ce que montre la télé
        int tw = 72, th = 40;
        var tex = com.minephone.client.Cast.tvTexture();
        g.fill(px + 8, py + 8, px + 8 + tw, py + 8 + th, 0xFF000000);
        if (tex != null) {
            int[] r = com.minephone.client.Cast.tvRes();
            g.blit(tex, px + 8, py + 8, tw, th, 0, 0, r[0], r[1], r[0], r[1]);
        } else Ui.scaled(g, "Écran", px + 8 + tw / 2 - 10, py + 8 + th / 2 - 3, 0.7f, 0xFF8E8E93, false);
        Ui.scaled(g, "Diffusion sur la télé", px + 86, py + 9, 0.65f, 0xFF8AB4F8, false);
        String title = com.minephone.client.Cast.tvTitle.isEmpty() ? "Chargement…" : com.minephone.client.Cast.tvTitle;
        int ly = py + 19;
        for (String l : Ui.wrap(Ui.font(), title, (int) ((pw - 92) / 0.8f)).stream().limit(3).toList()) {
            Ui.scaled(g, l, px + 86, ly, 0.8f, 0xFFFFFFFF, false);
            ly += 8;
        }
        // barre d'avance (cliquable)
        double dur = com.minephone.client.Cast.tvDur, cur = com.minephone.client.Cast.tvTime;
        int barX = px + 10, barW = pw - 20, barY = py + 54;
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF5F6368);
        int fillW = dur > 0 ? (int) (barW * Math.min(1, cur / dur)) : 0;
        g.fill(barX, barY, barX + fillW, barY + 3, 0xFFFF0033);
        Ui.circle(g, barX + fillW, barY + 1, 3, 0xFFFF0033);
        if (dur > 0) os.hit(barX, barY - 4, barW, 11, () -> com.minephone.client.Cast.seekTo(Math.max(0, Math.min(1, (mx - barX) / (double) barW))));
        Ui.scaled(g, clock(cur), barX, barY + 6, 0.6f, 0xFFBDC1C6, false);
        String d = dur > 0 ? clock(dur) : "--:--";
        Ui.scaled(g, d, barX + barW - (int) (Ui.font().width(d) * 0.6f), barY + 6, 0.6f, 0xFFBDC1C6, false);
        // boutons
        int cy = py + ph - 16, mid = px + pw / 2;
        String[][] b = {{"« 10", "-10"}, {com.minephone.client.Cast.tvPaused ? "▶" : "❚❚", "pp"}, {"10 »", "10"}};
        for (int i = 0; i < 3; i++) {
            int bxx = mid + (i - 1) * 40 - 15;
            boolean hov = Ui.in(mx, my, bxx, cy - 8, 30, 16);
            if (i == 1) Ui.circle(g, bxx + 15, cy, 9, 0xFFFFFFFF);
            else if (hov) Ui.roundRect(g, bxx, cy - 8, 30, 16, 8, 0x33FFFFFF);
            Ui.centered(g, b[i][0], bxx + 15, cy - 4, i == 1 ? 0xFF202124 : 0xFFFFFFFF);
            String k = b[i][1];
            os.hit(bxx, cy - 8, 30, 16, () -> {
                if (k.equals("pp")) com.minephone.client.Cast.togglePause();
                else com.minephone.client.Cast.seek(Double.parseDouble(k));
            });
        }
        // arrêter
        Ui.roundRect(g, px + pw - 30, cy - 7, 22, 14, 7, 0xFFFF3B30);
        Ui.centered(g, "■", px + pw - 19, cy - 4, 0xFFFFFFFF);
        os.hit(px + pw - 30, cy - 7, 22, 14, com.minephone.client.Cast::stop);
    }

    // ---------- Entrées transmises au navigateur ----------

    /** Pastille « cast » affichée (zone à ne pas transmettre à la page). */
    private int[] castChip;

    private boolean inside(double mx, double my) {
        if (com.minephone.client.Cast.open) return false; // feuille de choix d'écran ouverte : rien ne passe à la page
        if (remote != null && Ui.in(mx, my, remote[0], remote[1], remote[2], remote[3])) return false;
        if (castChip != null && Ui.in(mx, my, castChip[0] - 2, castChip[1] - 2, castChip[2] + 4, castChip[3] + 4)) return false;
        return browser != null && Ui.in(mx, my, bx, by, bw, bh);
    }

    private int bxOf(double mx) {
        return (int) ((mx - bx) * resW / bw);
    }

    private int byOf(double my) {
        return (int) ((my - by) * resH / bh);
    }

    /** Appelé par l'écran avant les zones cliquables. */
    public boolean press(double mx, double my, int button) {
        if (!inside(mx, my)) return false;
        // Bouton « Ouvrir dans le navigateur » posé sur la page : il passe avant le clic dans la page
        String cu = browser.getURL();
        if (cu != null && cu.contains("accounts.google.com") && !com.minephone.client.web.Web.loggingIn()
                && mx >= x + 6 && mx < x + w - 6 && my >= y + h - 56 && my < y + h - 38) {
            com.minephone.client.web.Web.login(cu);
            close();
            return true;
        }
        os.focused = null;
        browser.setFocus(true);
        browser.sendMousePress(bxOf(mx), byOf(my), button);
        return true;
    }

    @Override
    public void release(double mx, double my) {
        if (inside(mx, my)) browser.sendMouseRelease(bxOf(mx), byOf(my), 0);
    }

    public void mouseMoved(double mx, double my) {
        if (inside(mx, my)) browser.sendMouseMove(bxOf(mx), byOf(my));
    }

    @Override
    public boolean drag(double mx, double my, double dx, double dy) {
        if (!inside(mx, my)) return false;
        browser.sendMouseMove(bxOf(mx), byOf(my));
        return true;
    }

    @Override
    public boolean scroll(double mx, double my, double d) {
        if (!inside(mx, my) || browser == null) return false;
        String cu = browser.getURL();
        if (cu != null && cu.contains("/shorts")) {
            // YouTube Shorts ignore la molette : on fait défiler nous-mêmes le conteneur de la vidéo visible.
            long now = System.currentTimeMillis();
            if (now - lastSwipe < 400) return true;
            lastSwipe = now;
            browser.executeJavaScript("(function(){var d=" + (d < 0 ? 1 : -1) + ";var h=innerHeight;"
                    + "var v=[].slice.call(document.querySelectorAll('video')).filter(function(x){var r=x.getBoundingClientRect();return r.bottom>h*0.3&&r.top<h*0.7;})[0];"
                    + "var e=v;while(e&&e!==document.body){var o=getComputedStyle(e).overflowY;if(e.scrollHeight>e.clientHeight+10&&(o==='auto'||o==='scroll'))break;e=e.parentElement;}"
                    + "if(!e||e===document.body)e=document.scrollingElement||document.documentElement;"
                    + "e.scrollBy({top:d*(e.clientHeight||h),behavior:'smooth'});})();", browser.getURL(), 0);
            return true;
        }
        browser.sendMouseWheel(bxOf(mx), byOf(my), d, 0);
        return true;
    }

    @Override
    public boolean key(int key, int scan, int mods) {
        if (browser == null) return false;
        int k = numpad(key);
        browser.sendKeyPress(k, k == key ? scan : org.lwjgl.glfw.GLFW.glfwGetKeyScancode(k), mods);
        return true;
    }

    public boolean keyReleased(int key, int scan, int mods) {
        if (browser == null) return false;
        int k = numpad(key);
        browser.sendKeyRelease(k, k == key ? scan : org.lwjgl.glfw.GLFW.glfwGetKeyScancode(k), mods);
        return true;
    }

    /**
     * MCEF ne reconnaît pas les touches du pavé numérique : on les envoie comme les touches
     * équivalentes du clavier principal (le caractère, lui, arrive par chr()).
     */
    public static int numpad(int key) {
        if (key >= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0 && key <= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_9)
            return org.lwjgl.glfw.GLFW.GLFW_KEY_0 + key - org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0;
        return switch (key) {
            case org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER -> org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
            case org.lwjgl.glfw.GLFW.GLFW_KEY_KP_DECIMAL -> org.lwjgl.glfw.GLFW.GLFW_KEY_PERIOD;
            case org.lwjgl.glfw.GLFW.GLFW_KEY_KP_DIVIDE -> org.lwjgl.glfw.GLFW.GLFW_KEY_SLASH;
            case org.lwjgl.glfw.GLFW.GLFW_KEY_KP_SUBTRACT -> org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS;
            case org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ADD, org.lwjgl.glfw.GLFW.GLFW_KEY_KP_EQUAL -> org.lwjgl.glfw.GLFW.GLFW_KEY_EQUAL;
            case org.lwjgl.glfw.GLFW.GLFW_KEY_KP_MULTIPLY -> org.lwjgl.glfw.GLFW.GLFW_KEY_8;
            default -> key;
        };
    }

    @Override
    public boolean chr(char c) {
        if (browser == null || c == 0) return false;
        browser.sendKeyTyped(c, 0);
        return true;
    }

    @Override
    public boolean back() {
        if (browser != null && browser.canGoBack()) {
            browser.goBack();
            return true;
        }
        return false;
    }

    @Override
    public boolean lightStatus() {
        return appMode || Ui.dark();
    }
}
