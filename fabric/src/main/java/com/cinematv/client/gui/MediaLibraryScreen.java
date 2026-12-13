package com.cinematv.client.gui;

import com.cinematv.client.MediaCache;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Médiathèque du serveur : fichiers importés (musiques, vidéos, images). Clic = lire sur la source ;
 * "Importer…" ouvre le sélecteur de fichiers de l'ordinateur, puis envoie le fichier au serveur.
 */
public class MediaLibraryScreen extends Screen {
    private static final int ROW = 18;
    private final Screen parent;
    private final Consumer<String> onPick;
    private int scroll;
    private int ticks;
    private int lastCount = -1;
    private boolean deleteMode;

    public MediaLibraryScreen(Screen parent, Consumer<String> onPick) {
        super(Component.literal("Médiathèque"));
        this.parent = parent;
        this.onPick = onPick;
    }

    private static String icon(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.matches(".*\\.(png|jpe?g|gif|webp|bmp)$")) return "🖼";
        if (n.matches(".*\\.(webm|mp4|mkv|mov)$")) return "🎬";
        return "♪";
    }

    private static String size(long b) {
        return b > 1024 * 1024 ? String.format(Locale.ROOT, "%.1f Mo", b / 1048576.0) : (b / 1024) + " Ko";
    }

    @Override
    protected void init() {
        if (lastCount < 0) MediaCache.get().refresh();
        List<MediaCache.Item> items = MediaCache.get().list();
        lastCount = items.size();
        int w = Math.min(360, width - 40), x = width / 2 - w / 2, y = 44;
        int rows = Math.max(1, (height - y - 40) / ROW);
        scroll = Math.max(0, Math.min(scroll, items.size() - rows));
        for (int i = 0; i < rows && scroll + i < items.size(); i++) {
            MediaCache.Item it = items.get(scroll + i);
            String label = icon(it.name()) + "  " + it.name() + "   (" + size(it.size()) + ")";
            addRenderableWidget(Button.builder(Component.literal(deleteMode ? "✖ " + it.name() : label), b -> {
                if (deleteMode) {
                    MediaCache.get().delete(it.name());
                    deleteMode = false;
                    rebuildWidgets();
                } else {
                    onPick.accept("media:" + it.name());
                    minecraft.setScreen(parent);
                }
            }).bounds(x, y + i * ROW, w, ROW - 2).build());
        }
        int by = height - 28;
        addRenderableWidget(Button.builder(Component.literal("Importer…"), b -> MediaCache.get().pickAndUpload())
                .bounds(width / 2 - 160, by, 76, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Actualiser"), b -> MediaCache.get().refresh())
                .bounds(width / 2 - 80, by, 76, 20).build());
        addRenderableWidget(Button.builder(Component.literal(deleteMode ? "Annuler" : "Supprimer…"), b -> {
            deleteMode = !deleteMode;
            rebuildWidgets();
        }).bounds(width / 2, by, 76, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Retour"), b -> minecraft.setScreen(parent))
                .bounds(width / 2 + 80, by, 76, 20).build());
    }

    @Override
    public void tick() {
        if (++ticks % 10 == 0 && MediaCache.get().list().size() != lastCount) rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll = Math.max(0, scroll - (int) Math.signum(delta));
        rebuildWidgets();
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        Look.card(g, children(), 37);
        String st = MediaCache.get().uploadStatus();
        Look.header(g, font, width, "MÉDIATHÈQUE DU SERVEUR", st.isEmpty() ? "Musiques (mp3, ogg, wav…), vidéos (webm conseillé), images" : " ", Look.BLUE);
        if (!st.isEmpty()) g.drawCenteredString(font, st, width / 2, 21, Look.GOLD);
        if (MediaCache.get().list().isEmpty()) {
            g.drawCenteredString(font, "Aucun média : clique sur « Importer… »", width / 2, height / 2, Look.MUTED);
        }
        if (deleteMode) Look.footer(g, font, width, height - 40, "Clique sur un média pour le SUPPRIMER du serveur", Look.ERROR);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
