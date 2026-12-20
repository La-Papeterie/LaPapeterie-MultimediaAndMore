package com.minephone.client.pc;

import com.minephone.client.ClientEco;
import com.minephone.client.gui.Ui;
import com.minephone.network.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** L'ordinateur allumé : bureau façon Windows 11, fenêtres, barre des tâches, menu Démarrer. */
public class ComputerScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable r, Object owner) {}

    public final BlockPos pos;
    public final CompoundTag set;
    public final boolean laptop, tower;
    /** Connecté à une box (Wi-Fi) : sinon pas d'internet. */
    public boolean online;
    public String ssid = "";
    private final List<Win> wins = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<int[]> clips = new ArrayList<>();
    private Object owner = "desktop";
    public PcField focused;
    private boolean start;
    private Win dragWin;
    private int dragDX, dragDY;
    private final long bootAt = System.currentTimeMillis();
    private int dragIcon = -1;
    private boolean dragMoved;
    private double pressX, pressY;

    /** Raccourcis du bureau : {url (vide = navigateur), name, icon, x, y}. */
    public net.minecraft.nbt.ListTag desk() {
        if (!set.contains("desk")) {
            net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
            CompoundTag b = new CompoundTag();
            b.putString("url", "");
            b.putInt("x", 10);
            b.putInt("y", 10);
            l.add(b);
            set.put("desk", l);
        }
        return set.getList("desk", net.minecraft.nbt.Tag.TAG_COMPOUND);
    }

    /** Ajoute un raccourci de site sur le bureau, à la première place libre. */
    public void addShortcut(String url, String name, String icon) {
        var desk = desk();
        for (int i = 0; i < desk.size(); i++)
            if (desk.getCompound(i).getString("url").equals(url)) {
                ClientEco.lastMsg = "Ce raccourci est déjà sur le bureau";
                ClientEco.lastMsgAt = System.currentTimeMillis();
                return;
            }
        int[] p = freeSpot();
        CompoundTag d = new CompoundTag();
        d.putString("url", url);
        d.putString("name", name.length() > 24 ? name.substring(0, 24) : name);
        d.putString("icon", icon);
        d.putInt("x", p[0]);
        d.putInt("y", p[1]);
        desk.add(d);
        save();
        ClientEco.lastMsg = "Raccourci ajouté au bureau";
        ClientEco.lastMsgAt = System.currentTimeMillis();
    }

    private static final int GX = 50, GY = 46;

    private int[] snap(double x, double y) {
        int cx = (int) Math.round((x - 10) / GX), cy = (int) Math.round((y - 10) / GY);
        cx = Math.max(0, Math.min((width - 60) / GX, cx));
        cy = Math.max(0, Math.min((height - 24 - 50) / GY, cy));
        return new int[]{10 + cx * GX, 10 + cy * GY};
    }

    private boolean taken(int x, int y, int except) {
        var desk = desk();
        for (int i = 0; i < desk.size(); i++)
            if (i != except && desk.getCompound(i).getInt("x") == x && desk.getCompound(i).getInt("y") == y) return true;
        return false;
    }

    private int[] freeSpot() {
        for (int cx = 0; cx < 20; cx++)
            for (int cy = 0; 10 + cy * GY < height - 24 - 40; cy++)
                if (!taken(10 + cx * GX, 10 + cy * GY, -1)) return new int[]{10 + cx * GX, 10 + cy * GY};
        return new int[]{10, 10};
    }

    private int iconAt(double mx, double my) {
        var desk = desk();
        for (int i = desk.size() - 1; i >= 0; i--) {
            CompoundTag d = desk.getCompound(i);
            if (Ui.in(mx, my, d.getInt("x") - 4, d.getInt("y") - 2, 44, 38)) return i;
        }
        return -1;
    }
    private static final Object TASKBAR = "taskbar", START = "start";

    public ComputerScreen(BlockPos pos, CompoundTag set, boolean laptop, boolean tower) {
        super(Component.literal("Ordinateur"));
        this.pos = pos;
        this.set = set;
        this.laptop = laptop;
        this.tower = tower;
        ClientEco.request();
        Pc.accent = set.contains("accent") ? set.getInt("accent") : 0xFF0067C0;
        Pc.smooth = set.getBoolean("hdFont");
    }

    // ---------- Réglages ----------

    public boolean dark() {
        return !set.getBoolean("light");
    }

    public int fg() {
        return dark() ? 0xFFF2F2F2 : 0xFF1B1B1B;
    }

    public int sub() {
        return dark() ? 0xFFA8A8A8 : 0xFF5E5E5E;
    }

    public int winBg() {
        return dark() ? 0xFF202020 : 0xFFF3F3F3;
    }

    public int card() {
        return dark() ? 0xFF2B2B2B : 0xFFFBFBFB;
    }

    public int sep() {
        return dark() ? 0xFF3A3A3A : 0xFFE0E0E0;
    }

    public int setting(String k, int def) {
        return set.contains(k) ? set.getInt(k) : def;
    }

    public void save() {
        if (embedded) return;
        CompoundTag t = new CompoundTag();
        t.putString("a", "pc_save");
        t.putLong("pos", pos.asLong());
        t.put("set", set.copy());
        Net.toServer(t);
    }

    // ---------- Fenêtres ----------

    public void open(Win w) {
        if (embedded) {
            if (w instanceof BrowserWin) return;
            return;
        }
        for (Win o : wins) {
            if (o.getClass() == w.getClass() && !(w instanceof BrowserWin)) {
                o.minimized = false;
                front(o);
                return;
            }
        }
        w.os = this;
        int n = wins.size();
        w.w = Math.min(w.w, width - 20);
        w.h = Math.min(w.h, height - 40);
        w.x = Math.max(4, (width - w.w) / 2 + n * 14 - 20);
        w.y = Math.max(4, (height - 24 - w.h) / 2 + n * 12 - 16);
        wins.add(w);
        start = false;
    }

    public void openApp(String id) {
        switch (id) {
            case "browser" -> open(new BrowserWin(""));
            case "chrome" -> open(new ChromeWin());
            case "settings" -> open(new SettingsWin());
            case "notepad" -> open(new NotepadWin());
            case "bank" -> open(new BrowserWin("creditcraft.fr"));
            case "gov" -> open(new BrowserWin("info.gouv.fr"));
            case "photos" -> open(new PhotosWin());
            case "gps" -> open(new GpsAdminWin());
            case "lumi" -> open(new LumiStudioWin());
            case "network" -> {
                SettingsWin s = new SettingsWin();
                s.page = "network";
                open(s);
            }
            default -> {}
        }
    }

    private void front(Win w) {
        wins.remove(w);
        wins.add(w);
    }

    public void close(Win w) {
        w.closed();
        wins.remove(w);
        if (focused != null) focused = null;
    }

    private Win top() {
        for (int i = wins.size() - 1; i >= 0; i--) if (!wins.get(i).minimized) return wins.get(i);
        return null;
    }

    // ---------- Zones cliquables ----------

    public void hit(int x, int y, int w, int h, Runnable r) {
        int[] c = clips.isEmpty() ? null : clips.get(clips.size() - 1);
        if (c != null) {
            int x0 = Math.max(x, c[0]), y0 = Math.max(y, c[1]), x1 = Math.min(x + w, c[2]), y1 = Math.min(y + h, c[3]);
            if (x1 <= x0 || y1 <= y0) return;
            x = x0;
            y = y0;
            w = x1 - x0;
            h = y1 - y0;
        }
        hits.add(new Hit(x, y, w, h, r, owner));
    }

    /** Échelle virtuelle quand l'interface de Minecraft est trop grande (tout reste accessible). */
    private float k = 1;

    public void refreshFont() {
        this.font = Pc.font();
    }

    @Override
    protected void init() {
        Pc.smooth = set.getBoolean("hdFont");
        this.font = Pc.font();
        if (minecraft != null && !embedded) {
            int rw = minecraft.getWindow().getGuiScaledWidth(), rh = minecraft.getWindow().getGuiScaledHeight();
            k = 1; // la taille d'interface est adaptée par GuiFit (texte net)
            if (k > 0.999f) k = 1;
            width = Math.round(rw / k);
            height = Math.round(rh / k);
        }
        super.init();
    }

    private com.minephone.client.gui.SoftwareUpdate update = com.minephone.client.gui.SoftwareUpdate.pending("pc", "Windows La Papeterie", 0xFF3D8BFF);

    @Override
    public void render(GuiGraphics base, int mx, int my, float pt) {
        com.minephone.client.gui.FitGraphics g = com.minephone.client.gui.FitGraphics.of(base);
        g.pose().pushPose();
        if (k != 1) g.pose().scale(k, k, 1);
        render0(g, (int) (mx / k), (int) (my / k), pt);
        g.pose().popPose();
        g.flush();
        if (update != null && update.done()) update = null;
        if (update != null) update.render(base, width, height, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (update != null) {
            update.click(mx, my, width, height);
            return true;
        }
        return mouseClicked0(mx / k, my / k, b);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        return mouseDragged0(mx / k, my / k, b, dx / k, dy / k);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        return mouseReleased0(mx / k, my / k, b);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        if (update != null) {
            update.scroll(d);
            return true;
        }
        return mouseScrolled0(mx / k, my / k, d);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        mouseMoved0(mx / k, my / k);
    }

    public void pushClip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        int[] p = clips.isEmpty() ? null : clips.get(clips.size() - 1);
        if (p != null) {
            x0 = Math.max(x0, p[0]);
            y0 = Math.max(y0, p[1]);
            x1 = Math.min(x1, p[2]);
            y1 = Math.min(y1, p[3]);
        }
        clips.add(new int[]{x0, y0, x1, y1});
        if (embedded) {
            int sx0 = (int) (ex + x0 * es), sy0 = (int) (ey + y0 * es), sx1 = (int) Math.ceil(ex + x1 * es), sy1 = (int) Math.ceil(ey + y1 * es);
            float q = com.minephone.client.gui.PhoneScreen.SCALE;
            g.enableScissor((int) (sx0 * q), (int) (sy0 * q), (int) Math.ceil(Math.max(sx0, sx1) * q), (int) Math.ceil(Math.max(sy0, sy1) * q));
        } else g.enableScissor((int) (x0 * k), (int) (y0 * k), (int) Math.ceil(Math.max(x0, x1) * k), (int) Math.ceil(Math.max(y0, y1) * k));
    }

    public void popClip(GuiGraphics g) {
        clips.remove(clips.size() - 1);
        g.disableScissor();
    }

    // ---------- Mode intégré (navigateur dans le téléphone) ----------

    private boolean embedded;
    private float es = 1;
    private int ex, ey;
    private Win embeddedWin;

    /** Écran virtuel pour afficher une fenêtre ailleurs (ex. intranet du téléphone). */
    public static ComputerScreen embedded(Win w) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        ComputerScreen s = new ComputerScreen(mc.player == null ? BlockPos.ZERO : mc.player.blockPosition(), new CompoundTag(), false, false);
        s.embedded = true;
        s.minecraft = mc;
        s.font = Pc.font();
        w.os = s;
        s.embeddedWin = w;
        s.wins.add(w);
        return s;
    }

    /** Dessine la fenêtre intégrée dans le rectangle (x, y, w, h) réel, à la largeur virtuelle {@code vw}. */
    public void renderEmbedded(GuiGraphics g, int x, int y, int w, int h, int vw, int mx, int my) {
        hits.clear();
        clips.clear();
        es = w / (float) vw;
        ex = x;
        ey = y;
        int vh = (int) (h / es);
        width = vw;
        height = vh;
        owner = embeddedWin;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(es, es, 1);
        pushClip(g, 0, 0, vw, vh);
        embeddedWin.render(g, 0, 0, vw, vh, (int) ((mx - x) / es), (int) ((my - y) / es));
        popClip(g);
        g.pose().popPose();
    }

    public boolean isEmbedded() {
        return embedded;
    }

    public boolean clickEmbedded(double mx, double my) {
        double vx = (mx - ex) / es, vy = (my - ey) / es;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (Ui.in(vx, vy, h.x(), h.y(), h.w(), h.h())) {
                focused = null;
                h.r().run();
                return true;
            }
        }
        focused = null;
        return false;
    }

    public boolean keyEmbedded(int key) {
        if (focused != null) return focused.key(key);
        return embeddedWin.key(key);
    }

    public boolean charEmbedded(char c) {
        if (focused != null) return focused.chr(c);
        return embeddedWin.chr(c);
    }

    public void button(GuiGraphics g, String label, int x, int y, int w, int h, boolean primary, Runnable r) {
        Pc.round(g, x, y, w, h, 4, primary ? Pc.accent() : card());
        if (!primary) Pc.outline(g, x, y, w, h, sep());
        Pc.centered(g, Pc.clip(label, w - 6), x + w / 2, y + (h - 8) / 2, primary ? 0xFFFFFFFF : fg());
        hit(x, y, w, h, r);
    }

    public static void click() {
        net.minecraft.client.Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.15f));
    }

    // ---------- Rendu ----------

    public static void wallpaper(GuiGraphics g, int idx, int x, int y, int w, int h) {
        if (idx >= 0 && idx <= 4) {
            com.minephone.client.Hd.cover(g, com.minephone.client.Hd.wall("pc" + idx), 1920, 1080, x, y, w, h);
            return;
        }
        switch (idx) {
            case 1 -> g.fillGradient(x, y, x + w, y + h, 0xFF101828, 0xFF000000);
            case 2 -> {
                g.fillGradient(x, y, x + w, y + h / 2, 0xFF5B86E5, 0xFF36D1DC);
                g.fillGradient(x, y + h / 2, x + w, y + h, 0xFF36D1DC, 0xFF1E5A6A);
            }
            case 3 -> g.fillGradient(x, y, x + w, y + h, 0xFFF7971E, 0xFF6A1B4D);
            case 4 -> g.fillGradient(x, y, x + w, y + h, 0xFF2E7D32, 0xFF0B2A12);
            default -> {
                // « Bloom » bleu
                g.fillGradient(x, y, x + w, y + h, 0xFF0A2A5C, 0xFF061733);
                int cx = x + w / 2, cy = y + h / 2;
                int r = Math.min(w, h) / 3;
                for (int i = 6; i > 0; i--) {
                    int rr = r * i / 6;
                    int a = 40 + (6 - i) * 25;
                    for (int p = 0; p < 4; p++) {
                        double ang = Math.PI / 4 + p * Math.PI / 2;
                        int px = cx + (int) (Math.cos(ang) * rr * 0.45), py = cy + (int) (Math.sin(ang) * rr * 0.45);
                        Ui.circle(g, px, py, Math.max(2, rr / 2), (Math.min(255, a) << 24) | 0x4FA8FF);
                    }
                }
                Ui.circle(g, cx, cy, Math.max(2, r / 5), 0xC0D6ECFF);
            }
        }
    }

    private void render0(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        clips.clear();
        long boot = System.currentTimeMillis() - bootAt;
        if (boot < 1600) {
            g.fill(0, 0, width, height, 0xFF000000);
            Pc.winLogo(g, width / 2 - 12, height / 2 - 30, 24, 0xFF4FA8FF);
            for (int i = 0; i < 5; i++) {
                double a = boot / 180.0 + i * 0.5;
                Ui.circle(g, width / 2 + (int) (Math.cos(a) * 9), height / 2 + 14 + (int) (Math.sin(a) * 9), 1, 0xFFFFFFFF);
            }
            return;
        }
        int tb = 24;
        wallpaper(g, setting("wall", 0), 0, 0, width, height);
        long wp = set.getLong("wallPhoto");
        if (wp > 0) {
            var ph = com.minephone.client.PhotoCache.get(wp);
            if (ph != null) {
                float s = Math.max(width / (float) ph.w(), height / (float) ph.h());
                int dw = (int) (ph.w() * s), dh = (int) (ph.h() * s);
                g.blit(ph.tex(), (width - dw) / 2, (height - dh) / 2, dw, dh, 0, 0, ph.w(), ph.h(), ph.w(), ph.h());
            }
        }
        // Raccourcis du bureau (déplaçables, glisser-déposer)
        owner = "desktop";
        var desk = desk();
        for (int i = 0; i < desk.size(); i++) {
            CompoundTag d = desk.getCompound(i);
            int ix = d.getInt("x"), iy = d.getInt("y");
            if (i == dragIcon && dragMoved) {
                ix = mx - 22;
                iy = my - 16;
            }
            boolean browser = d.getString("url").isEmpty();
            if (Ui.in(mx, my, ix - 4, iy - 2, 44, 38) && dragIcon < 0) Pc.round(g, ix - 4, iy - 2, 44, 38, 4, 0x40FFFFFF);
            if (browser) Pc.icon(g, "browser", ix + 8, iy, 20);
            else {
                com.minephone.client.pc.sites.Sites.siteIcon(g, d.getString("icon"), ix + 8, iy, 20);
                // petite flèche de raccourci
                g.fill(ix + 8, iy + 14, ix + 14, iy + 20, 0xFFFFFFFF);
                Pc.scaled(g, "↗", ix + 9, iy + 14, 0.6f, 0xFF0067C0);
            }
            String name = browser ? "Navigateur" : d.getString("name");
            int ly = iy + 24;
            for (String l : Pc.wrap(name, 46)) {
                if (ly > iy + 34) break;
                g.drawString(Pc.font(), l, ix + 18 - Pc.font().width(l) / 2, ly, 0xFFFFFFFF, true);
                ly += 9;
            }
            int k = i;
            hit(ix - 4, iy - 2, 44, 38, () -> {
                dragIcon = k;
                dragMoved = false;
            });
        }
        clearDepth(g); // le texte du bureau (dessiné légèrement « devant ») ne doit pas passer par-dessus les fenêtres
        // Fenêtres
        for (Win w : new ArrayList<>(wins)) {
            if (w.minimized) continue;
            owner = w;
            int x = w.maximized ? 0 : w.x, y = w.maximized ? 0 : w.y;
            int ww = w.maximized ? width : w.w, hh = w.maximized ? height - tb : w.h;
            // ombre portée douce (plusieurs couches) + liseré
            boolean focus = w == top();
            for (int s = 6; s >= 1; s--)
                Pc.round(g, x - s, y - s + 3, ww + 2 * s, hh + 2 * s, 6 + s, ((focus ? 14 : 8) << 24));
            Pc.round(g, x - 1, y - 1, ww + 2, hh + 2, 7, focus ? (dark() ? 0x50FFFFFF : 0x40000000) : 0x28000000);
            Pc.round(g, x, y, ww, hh, 6, winBg());
            // barre de titre légèrement teintée (effet « Mica »)
            g.fillGradient(x + 2, y + 1, x + ww - 2, y + Win.BAR, focus ? (dark() ? 0x22000000 | (Pc.accent() & 0xFFFFFF) : 0x18000000 | (Pc.accent() & 0xFFFFFF)) : 0, 0);
            // barre de titre
            Pc.icon(g, w.icon, x + 6, y + 4, 9);
            Pc.text(g, Pc.clip(w.title, ww - 90), x + 19, y + 5, fg());
            int bx = x + ww;
            g.fill(bx - 42, y, bx, y + Win.BAR, 0);
            boolean overClose = mx >= bx - 22 && mx < bx && my >= y && my < y + Win.BAR;
            if (overClose) Pc.round(g, bx - 22, y, 22, Win.BAR, 4, 0xFFC42B1C);
            Pc.centered(g, "✕", bx - 11, y + 4, fg());
            Pc.centered(g, w.maximized ? "❐" : "□", bx - 33, y + 4, fg());
            Pc.centered(g, "—", bx - 55, y + 4, fg());
            hit(bx - 22, y, 22, Win.BAR, () -> close(w));
            hit(bx - 44, y, 22, Win.BAR, () -> w.maximized = !w.maximized);
            hit(bx - 66, y, 22, Win.BAR, () -> w.minimized = true);
            clearDepth(g);
            pushClip(g, x, y + Win.BAR, x + ww, y + hh);
            float[] ob = g instanceof com.minephone.client.gui.FitGraphics fg ? fg.bounds(x, x + ww) : null;
            w.render(g, x, y + Win.BAR, ww, hh - Win.BAR, mx, my);
            if (ob != null) ((com.minephone.client.gui.FitGraphics) g).restore(ob);
            clearDepth(g);
            popClip(g);
        }
        // Barre des tâches
        owner = TASKBAR;
        int ty = height - tb;
        // barre des tâches acrylique : voile translucide, reflet et liseré
        g.fillGradient(0, ty, width, height, dark() ? 0xD8262A33 : 0xDCF6F7FA, dark() ? 0xE8181A20 : 0xE8E6E8EE);
        g.fill(0, ty, width, ty + 1, dark() ? 0x30FFFFFF : 0x60FFFFFF);
        g.fill(0, ty - 1, width, ty, 0x22000000);
        List<String> pinned = List.of("start", "browser", "photos", "settings", "notepad");
        List<Object> items = new ArrayList<>(pinned);
        for (Win w : wins) if (!pinned.contains(appId(w))) items.add(w);
        int iw = 22, total = items.size() * iw, sx = (width - total) / 2;
        for (int i = 0; i < items.size(); i++) {
            int ix = sx + i * iw;
            Object it = items.get(i);
            if (it.equals("start")) {
                if (start) Pc.round(g, ix + 1, ty + 2, iw - 2, tb - 4, 4, dark() ? 0xFF333333 : 0xFFDDDDDD);
                Pc.winLogo(g, ix + 5, ty + 6, 12, 0xFF4FA8FF);
                hit(ix, ty, iw, tb, () -> start = !start);
                continue;
            }
            String id = it instanceof Win w ? w.icon : (String) it;
            Win open = it instanceof Win w ? w : find(id);
            if (open != null) {
                Pc.round(g, ix + 1, ty + 2, iw - 2, tb - 4, 4, open == top() ? (dark() ? 0xFF333333 : 0xFFDDDDDD) : 0);
                g.fill(ix + 8, ty + tb - 3, ix + iw - 8, ty + tb - 2, Pc.accent());
            }
            Pc.icon(g, id, ix + 4, ty + 5, 14);
            hit(ix, ty, iw, tb, () -> {
                if (open == null) openApp(id);
                else if (open == top()) open.minimized = true;
                else {
                    open.minimized = false;
                    front(open);
                }
            });
        }
        // Zone de notification : réseau, son, batterie, heure
        var mc = minecraft;
        String time = "--:--", date = "";
        if (mc.level != null) {
            time = fr.lapapeterie.temps.Horloge.text(mc.level);
            date = fr.lapapeterie.temps.WorldCalendar.today(mc.level).numeric();
        }
        int rx = width - 6;
        Pc.text(g, time, rx - Pc.font().width(time), ty + 3, fg());
        Pc.text(g, date, rx - Pc.font().width(date), ty + 13, fg());
        rx -= Math.max(Pc.font().width(time), Pc.font().width(date)) + 8;
        if (laptop) {
            g.fill(rx - 14, ty + 8, rx - 1, ty + 15, fg() & 0x80FFFFFF);
            g.fill(rx - 13, ty + 9, rx - 4, ty + 14, fg());
            rx -= 18;
        }
        Pc.text(g, setting("vol", 70) == 0 ? "✕" : "♪", rx - 8, ty + 8, fg());
        rx -= 14;
        if (online) Ui.wifiIcon(g, rx - 10, ty + 8, fg());
        else Ui.globeOff(g, rx - 11, ty + 7, fg(), 0xFFE0534A);
        hit(rx - 12, ty, 14, tb, () -> openApp("network"));
        // Menu Démarrer
        if (start) {
            owner = START;
            int mw = Math.min(260, width - 20), mh = Math.min(220, height - tb - 20);
            int mxs = (width - mw) / 2, mys = ty - mh - 8;
            for (int sh = 8; sh >= 1; sh--) Pc.round(g, mxs - sh, mys - sh + 4, mw + 2 * sh, mh + 2 * sh, 8 + sh, 0x10000000);
            Pc.round(g, mxs, mys, mw, mh, 8, dark() ? 0xEE23262E : 0xF0F7F8FB);
            g.fillGradient(mxs + 3, mys + 1, mxs + mw - 3, mys + 40, (Pc.accent() & 0xFFFFFF) | 0x22000000, 0);
            Pc.outline(g, mxs, mys, mw, mh, dark() ? 0x30FFFFFF : 0x20000000);
            Pc.text(g, "Épinglé", mxs + 14, mys + 12, fg());
            String[][] apps = {{"browser", "Navigateur"}, {"chrome", "Chrome"}, {"settings", "Paramètres"}, {"notepad", "Bloc-notes"},
                    {"photos", "Photos"}, {"bank", "CréditCraft"}, {"gps", "Gestion GPS"}, {"lumi", "Lumi Studio"}};
            for (int i = 0; i < apps.length; i++) {
                int ax = mxs + 14 + (i % 5) * ((mw - 28) / 5), ay = mys + 28 + (i / 5) * 40;
                if (Ui.in(mx, my, ax, ay - 2, (mw - 28) / 5, 34)) Pc.round(g, ax, ay - 2, (mw - 28) / 5 - 2, 34, 5, dark() ? 0x22FFFFFF : 0x14000000);
                Pc.icon(g, apps[i][0], ax + 10, ay, 18);
                Pc.scaled(g, Pc.clip(apps[i][1], 60), ax + 2, ay + 22, 0.7f, fg());
                String id = apps[i][0];
                hit(ax, ay - 2, (mw - 28) / 5, 34, () -> openApp(id));
            }
            g.fill(mxs, mys + mh - 26, mxs + mw, mys + mh - 25, sep());
            String user = mc.getUser().getName();
            Ui.circle(g, mxs + 22, mys + mh - 13, 7, Pc.accent());
            Pc.centered(g, user.substring(0, 1).toUpperCase(), mxs + 22, mys + mh - 17, 0xFFFFFFFF);
            Pc.text(g, user, mxs + 34, mys + mh - 17, fg());
            Pc.text(g, "⏻", mxs + mw - 22, mys + mh - 17, fg());
            hit(mxs + mw - 28, mys + mh - 24, 22, 22, this::onClose);
        }
        // Luminosité et éclairage nocturne
        int bright = setting("bright", 100);
        if (bright < 100) g.fill(0, 0, width, height, ((int) ((100 - bright) * 1.8f)) << 24);
        if (set.getBoolean("night")) g.fill(0, 0, width, height, 0x30FF8A00);
        // Message (virement, erreur…)
        long age = System.currentTimeMillis() - ClientEco.lastMsgAt;
        if (age < 3500 && !ClientEco.lastMsg.isEmpty()) {
            int nw = Math.min(220, Pc.font().width(ClientEco.lastMsg) + 20);
            Pc.round(g, width - nw - 8, ty - 30, nw, 22, 6, dark() ? 0xF0303030 : 0xF0FFFFFF);
            Pc.text(g, Pc.clip(ClientEco.lastMsg, nw - 14), width - nw + 2, ty - 23, fg());
        }
    }

    private static String appId(Win w) {
        if (w instanceof BrowserWin) return "browser";
        if (w instanceof ChromeWin) return "chrome";
        if (w instanceof SettingsWin) return "settings";
        if (w instanceof NotepadWin) return "notepad";
        if (w instanceof PhotosWin) return "photos";
        return w.icon;
    }

    private Win find(String id) {
        for (int i = wins.size() - 1; i >= 0; i--) if (appId(wins.get(i)).equals(id)) return wins.get(i);
        return null;
    }

    // ---------- Entrées ----------

    private Object ownerAt(double mx, double my) {
        if (start) {
            int mw = Math.min(260, width - 20), mh = Math.min(220, height - 24 - 20);
            int mxs = (width - mw) / 2, mys = height - 24 - mh - 8;
            if (Ui.in(mx, my, mxs, mys, mw, mh)) return START;
        }
        if (my >= height - 24) return TASKBAR;
        for (int i = wins.size() - 1; i >= 0; i--) {
            Win w = wins.get(i);
            if (w.minimized) continue;
            int x = w.maximized ? 0 : w.x, y = w.maximized ? 0 : w.y;
            int ww = w.maximized ? width : w.w, hh = w.maximized ? height - 24 : w.h;
            if (Ui.in(mx, my, x, y, ww, hh)) return w;
        }
        return "desktop";
    }

    private boolean mouseClicked0(double mx, double my, int button) {
        Object target = ownerAt(mx, my);
        if (start && target != START && target != TASKBAR) start = false;
        if ("desktop".equals(target)) {
            int ic = iconAt(mx, my);
            if (ic >= 0 && button == 1) {
                // Clic droit : supprimer le raccourci (le navigateur reste)
                if (!desk().getCompound(ic).getString("url").isEmpty()) {
                    desk().remove(ic);
                    save();
                }
                return true;
            }
            if (ic >= 0) {
                dragIcon = ic;
                dragMoved = false;
                pressX = mx;
                pressY = my;
                return true;
            }
        }
        if (target instanceof Win w) {
            front(w);
            int x = w.maximized ? 0 : w.x, y = w.maximized ? 0 : w.y;
            int ww = w.maximized ? width : w.w;
            if (my < y + Win.BAR && mx < x + ww - 66 && !w.maximized) {
                dragWin = w;
                dragDX = (int) mx - w.x;
                dragDY = (int) my - w.y;
                return true;
            }
            if (w.press(mx, my, button)) return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.owner() == target && Ui.in(mx, my, h.x(), h.y(), h.w(), h.h())) {
                focused = null;
                click();
                h.r().run();
                return true;
            }
        }
        focused = null;
        return true;
    }

    private boolean mouseDragged0(double mx, double my, int b, double dx, double dy) {
        if (dragIcon >= 0) {
            if (Math.abs(mx - pressX) + Math.abs(my - pressY) > 4) dragMoved = true;
            return true;
        }
        if (dragWin != null) {
            dragWin.x = (int) Math.max(-dragWin.w + 60, Math.min(width - 60, mx - dragDX));
            dragWin.y = (int) Math.max(0, Math.min(height - 40, my - dragDY));
            return true;
        }
        Win t = top();
        if (t != null) t.move(mx, my);
        return false;
    }

    private boolean mouseReleased0(double mx, double my, int b) {
        if (dragIcon >= 0) {
            int i = dragIcon;
            dragIcon = -1;
            var desk = desk();
            if (i < desk.size()) {
                CompoundTag d = desk.getCompound(i);
                if (!dragMoved) {
                    // simple clic : ouvrir
                    click();
                    if (d.getString("url").isEmpty()) openApp("browser");
                    else open(new BrowserWin(d.getString("url")));
                } else {
                    int[] p = snap(mx - 22, my - 16);
                    if (!taken(p[0], p[1], i)) {
                        d.putInt("x", p[0]);
                        d.putInt("y", p[1]);
                        save();
                    }
                }
            }
            dragMoved = false;
            return true;
        }
        dragWin = null;
        Win t = top();
        if (t != null) t.release(mx, my, b);
        return true;
    }

    private void mouseMoved0(double mx, double my) {
        Win t = top();
        if (t != null) t.move(mx, my);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        Win t = top();
        if (focused == null && t != null && t.keyReleased(key, scan, mods)) return true;
        return super.keyReleased(key, scan, mods);
    }

    private boolean mouseScrolled0(double mx, double my, double d) {
        if (ownerAt(mx, my) instanceof Win w && !w.scrollAt(mx, my, d)) w.scroll(d);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (focused != null) focused = null;
            else if (start) start = false;
            else onClose();
            return true;
        }
        if (focused != null) return focused.key(key);
        if (key == GLFW.GLFW_KEY_LEFT_SUPER || key == GLFW.GLFW_KEY_RIGHT_SUPER) {
            start = !start;
            return true;
        }
        Win t = top();
        if (t != null && t.keyFull(key, scan, mods)) return true;
        return t != null && t.key(key);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (focused != null) return focused.chr(c);
        Win t = top();
        return t != null && t.chr(c);
    }

    @Override
    public void tick() {
        for (Win w : new ArrayList<>(wins)) w.tick();
    }

    @Override
    public void removed() {
        super.removed();
        com.minephone.client.ClientEco.send("pc_close", new net.minecraft.nbt.CompoundTag());
        // Chrome se ferme avec l'ordinateur (plus de son une fois l'écran quitté).
        for (Win w : new ArrayList<>(wins)) if (w instanceof ChromeWin) w.closed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g) {}

    /** Vide le tampon de profondeur : ce qui suit se dessine toujours au-dessus de ce qui précède. */
    private static void clearDepth(GuiGraphics g) {
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
    }
}
