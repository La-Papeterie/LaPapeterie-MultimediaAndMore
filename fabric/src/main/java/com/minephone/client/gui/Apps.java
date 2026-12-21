package com.minephone.client.gui;

import com.minephone.client.gui.apps.*;
import net.minecraft.client.gui.GuiGraphics;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Catalogue des applications (préinstallées et disponibles sur le Store) et leurs icônes. */
public final class Apps {
    public record Info(String id, String name, String dev, String desc, String category, float sizeMo, boolean system,
                       Supplier<App> factory) {}

    public static final Map<String, Info> ALL = new LinkedHashMap<>();

    static {
        add("messages", "iMessage", "Apple", "Messages, photos et liens", "Réseaux", 0, true, MessagesApp::new);
        add("phone", "Téléphone", "Apple", "Appels et contacts", "Utilitaires", 0, true, PhoneApp::new);
        add("internet", "Safari", "Apple", "Navigateur web", "Utilitaires", 0, true, IntranetApp::new);
        add("camera", "Appareil photo", "Apple", "Photos et selfies", "Photo", 0, true, CameraApp::new);
        add("photos", "Photos", "Apple", "Ta galerie", "Photo", 0, true, PhotosApp::new);
        add("settings", "Réglages", "Apple", "Réglages du téléphone", "Utilitaires", 0, true, SettingsApp::new);
        add("store", "Store", "Apple", "Télécharger des applications", "Utilitaires", 0, true, StoreApp::new);
        add("calculator", "Calculette", "Apple", "Calculatrice", "Utilitaires", 0, false, CalculatorApp::new);
        add("lumi", "Lumi", "Apple", "Ton assistante vocale : dis « Lumi » !", "Utilitaires", 0, true, LumiApp::new);
        add("torch", "Lampe", "Apple", "Lampe torche", "Utilitaires", 0, true, TorchApp::new);
        add("notes", "Notes", "Apple", "Prends des notes", "Productivité", 0, false, NotesApp::new);
        add("minechats", "MineChats", "Mine Inc.", "Envoie des snaps éphémères et partage ta story. Les photos disparaissent après lecture !",
                "Réseaux", 84.2f, false, MineChatsApp::new);
        add("minegram", "MineGram", "Mine Inc.", "Partage tes plus belles photos, like et commente celles de tes amis, abonne-toi aux autres joueurs.",
                "Réseaux", 196.8f, false, MineGramApp::new);
        add("ytmusic", "YouTube Music", "Google", "Écoute ta musique, même téléphone rangé : la lecture continue en arrière-plan.",
                "Musique", 118.9f, false, () -> new BrowserApp("https://music.youtube.com", true, "ytmusic"));
        add("mail", "Mail", "MineMail", "Ta boîte MineMail : lire, écrire, et ton compte MineConnect.", "Productivité", 8.5f, false, MailApp::new);
        add("creditcraft", "CréditCraft", "CréditCraft", "Ta banque : solde, RIB et virements entre joueurs par IBAN.",
                "Finance", 64.2f, false, BankApp::new);
        add("minebusiness", "MineBusiness", "Mairie", "Crée ton entreprise, gère son compte bancaire, ses membres et ses ventes.",
                "Finance", 22.6f, false, MineBusinessApp::new);
        add("chrome", "Chrome", "Google", "Le vrai navigateur Internet : tous les sites du web (Wi-Fi ou données nécessaires).",
                "Utilitaires", 128.3f, false, () -> new BrowserApp("https://www.google.com", false));
        add("youtube", "YouTube", "Google", "Regarde des vidéos du monde entier.", "Vidéo", 142.5f, false,
                () -> new BrowserApp("https://m.youtube.com", true));
        add("serpent", "Serpent", "Pixel Studio", "Mange les pommes, grandis, et ne te mords pas la queue.", "Jeux", 12.1f, false, SnakeApp::new);
        add("fusion", "Fusion", "Pixel Studio", "Fais glisser les tuiles et fusionne-les jusqu'à 2048.", "Jeux", 9.8f, false, FusionApp::new);
        add("aligne4", "Aligne 4", "Pixel Studio", "Fais tomber tes jetons et aligne-en quatre. Seul contre le téléphone ou contre un ami.",
                "Jeux", 6.2f, false, com.minephone.client.gui.apps.games.Aligne4App::new);
        add("ultimo", "Ultimo", "Pixel Studio", "Le jeu de cartes de couleurs : +2, Passe, Joker… Vide ta main le premier ! Solo ou avec un ami.",
                "Jeux", 11.4f, false, com.minephone.client.gui.apps.games.UltimoApp::new);
        add("croixronds", "Croix & Ronds", "Pixel Studio", "Trois symboles alignés pour gagner. Solo ou avec un ami.",
                "Jeux", 3.9f, false, com.minephone.client.gui.apps.games.MorpionApp::new);
        add("envol", "Envol", "Pixel Studio", "Tape pour voler entre les tuyaux. Combien de points ?", "Jeux", 15.4f, false, FlyApp::new);
        add("calendrier", "Calendrier", "Apple", "La date du monde, les mois et tes événements.", "Productivité", 0, true, CalendarApp::new);
        add("meteo", "Météo", "Apple", "La météo de ton monde Minecraft.", "Utilitaires", 6.3f, false, WeatherApp::new);
        add("gps", "GPS", "MineMaps", "Itinéraire jusqu'à des coordonnées : durée, distance, heure d'arrivée et guidage vocal.",
                "Navigation", 54.7f, false, GpsApp::new);
        add("minetravail", "MineTravail", "Mairie", "Les offres d'emploi de la ville : postule, suis tes candidatures et ton poste.",
                "Productivité", 18.4f, false, MineTravailApp::new);
        add("boussole", "Boussole", "Apple", "Orientation et coordonnées.", "Utilitaires", 3.1f, false, CompassApp::new);
    }

    private static void add(String id, String name, String dev, String desc, String cat, float size, boolean sys, Supplier<App> f) {
        ALL.put(id, new Info(id, name, dev, desc, cat, size, sys, f));
    }

    public static App create(String id) {
        Info i = ALL.get(id);
        return i == null ? null : i.factory().get();
    }

    public static String name(String id) {
        Info i = ALL.get(id);
        return i == null ? id : i.name();
    }

    // ---------- Icônes dessinées ----------

    public static void drawIcon(GuiGraphics g, String id, int x, int y, int s) {
        int r = Math.max(3, s * 22 / 100);
        float k = s / 32f; // unité : icône de 32 px
        switch (id) {
            case "messages" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF65F27A, 0xFF0BBF2E);
                Ui.roundRect(g, x + (int) (6 * k), y + (int) (7 * k), (int) (20 * k), (int) (15 * k), (int) (7 * k), 0xFFFFFFFF);
                g.fill(x + (int) (9 * k), y + (int) (20 * k), x + (int) (12 * k), y + (int) (25 * k), 0xFFFFFFFF);
            }
            case "phone" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF65F27A, 0xFF0BBF2E);
                glyph(g, "☎", x, y, s, 0xFFFFFFFF, 1.6f);
            }
            case "internet" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (12 * k), 0xFF1E90FF);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (10 * k), 0xFF5AC8FA);
                for (int i = -6; i <= 6; i++) {
                    int px = x + s / 2 + (int) (i * k), py = y + s / 2 - (int) (i * k);
                    g.fill(px, py, px + Math.max(1, (int) (2 * k)), py + Math.max(1, (int) (2 * k)), i > 0 ? 0xFFFF3B30 : 0xFFFFFFFF);
                }
            }
            case "camera" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFFD9D9DE, 0xFF9A9AA0);
                Ui.roundRect(g, x + (int) (5 * k), y + (int) (10 * k), (int) (22 * k), (int) (15 * k), (int) (3 * k), 0xFF2C2C2E);
                g.fill(x + (int) (11 * k), y + (int) (8 * k), x + (int) (20 * k), y + (int) (11 * k), 0xFF2C2C2E);
                Ui.circle(g, x + s / 2, y + (int) (17.5f * k), (int) (5 * k), 0xFFB0B0B5);
                Ui.circle(g, x + s / 2, y + (int) (17.5f * k), (int) (3 * k), 0xFF1C1C1E);
            }
            case "photos" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                int[] cols = {0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF5AC8FA, 0xFF5856D6, 0xFFFF2D55};
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    Ui.circle(g, x + s / 2 + (int) (Math.cos(a) * 6 * k), y + s / 2 + (int) (Math.sin(a) * 6 * k), (int) (5 * k), cols[i] & 0xD0FFFFFF);
                }
            }
            case "settings" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFFB8B8BE, 0xFF7C7C82);
                glyph(g, "⚙", x, y, s, 0xFF3A3A3C, 2.0f);
            }
            case "store" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF1AC8FB, 0xFF1B6FF0);
                glyph(g, "A", x, y, s, 0xFFFFFFFF, 1.8f);
            }
            case "calculator" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFF1C1C1E);
                Ui.circle(g, x + (int) (22 * k), y + (int) (22 * k), (int) (5 * k), Ui.ORANGE);
                glyph(g, "±", x - (int) (4 * k), y - (int) (4 * k), s, 0xFFFFFFFF, 1.3f);
            }
            case "lumi" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF2B1055, 0xFF0B0B1E);
                int c = s / 2;
                Ui.circle(g, x + c, y + c, (int) (s * 0.32f), 0xFF7A5CFF);
                Ui.circle(g, x + c - (int) (2 * k), y + c - (int) (2 * k), (int) (s * 0.24f), 0xFF34C8FF);
                Ui.circle(g, x + c + (int) (2 * k), y + c + (int) (1 * k), (int) (s * 0.16f), 0xFFFF5CC8);
                Ui.circle(g, x + c, y + c, (int) (s * 0.09f), 0xFFFFFFFF);
            }
            case "torch" -> {
                Ui.roundRect(g, x, y, s, s, r, com.minephone.client.ClientPhone.torch ? 0xFFFFD60A : 0xFF2C2C2E);
                int bw = Math.max(4, s / 4), bx = x + (s - bw) / 2;
                g.fill(bx - (int) (2 * k), y + (int) (6 * k), bx + bw + (int) (2 * k), y + (int) (11 * k), 0xFFE8E8EC);
                g.fill(bx, y + (int) (11 * k), bx + bw, y + s - (int) (6 * k), 0xFFE8E8EC);
                g.fill(bx + bw / 2 - 1, y + (int) (14 * k), bx + bw / 2 + 1, y + (int) (18 * k), 0xFF3A3A3C);
            }
            case "notes" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                g.fill(x + 1, y + (int) (3 * k), x + s - 1, y + (int) (9 * k), 0xFFFFD60A);
                for (int i = 0; i < 4; i++)
                    g.fill(x + (int) (5 * k), y + (int) ((13 + i * 4) * k), x + s - (int) (5 * k), y + (int) ((13 + i * 4) * k) + 1, 0xFFD0D0D0);
            }
            case "minechats" -> {
                Ui.roundRect(g, x, y, s, s, r, Ui.SNAP);
                int gx = x + (int) (9 * k), gy = y + (int) (7 * k), gw = (int) (14 * k), gh = (int) (17 * k);
                Ui.roundRect(g, gx, gy, gw, gh, gw / 2, 0xFFFFFFFF);
                for (int i = 0; i < 3; i++) g.fill(gx + i * gw / 3, gy + gh - 1, gx + i * gw / 3 + gw / 6, gy + gh + (int) (2 * k), 0xFFFFFFFF);
                g.fill(gx + gw / 4, gy + gh / 3, gx + gw / 4 + Math.max(1, (int) (2 * k)), gy + gh / 3 + Math.max(1, (int) (3 * k)), 0xFF000000);
                g.fill(gx + gw * 3 / 4 - Math.max(1, (int) (2 * k)), gy + gh / 3, gx + gw * 3 / 4, gy + gh / 3 + Math.max(1, (int) (3 * k)), 0xFF000000);
            }
            case "minegram" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF833AB4, 0xFFFCAF45);
                g.fill(x, y + s / 2, x + s / 2, y + s - r, 0x60FD1D1D);
                int m = (int) (7 * k), t = Math.max(1, (int) (2 * k));
                int bx = x + m, by = y + m, bw = s - 2 * m;
                g.fill(bx + t, by, bx + bw - t, by + t, 0xFFFFFFFF);
                g.fill(bx + t, by + bw - t, bx + bw - t, by + bw, 0xFFFFFFFF);
                g.fill(bx, by + t, bx + t, by + bw - t, 0xFFFFFFFF);
                g.fill(bx + bw - t, by + t, bx + bw, by + bw - t, 0xFFFFFFFF);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (5 * k), 0xFFFFFFFF);
                Ui.circle(g, x + s / 2, y + s / 2, Math.max(1, (int) (5 * k) - t), 0xFFC13584);
                Ui.circle(g, bx + bw - (int) (4 * k), by + (int) (4 * k), Math.max(1, (int) (1.3f * k)), 0xFFFFFFFF);
            }
            case "ytmusic" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFF0F0F0F);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (11 * k), 0xFFFF0033);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (7 * k), 0xFFFFFFFF);
                Ui.circle(g, x + s / 2, y + s / 2, Math.max(1, (int) (6 * k)), 0xFFFF0033);
                glyph(g, "▶", x + (int) (0.5f * k), y, s, 0xFFFFFFFF, 0.6f);
            }
            case "mail" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF2D9CFF, 0xFF0F6CBD);
                int m = (int) (6 * k);
                g.fill(x + m, y + (int) (9 * k), x + s - m, y + s - (int) (9 * k), 0xFFFFFFFF);
                for (int i = 0; i < (s - 2 * m) / 2; i++)
                    g.fill(x + m + i, y + (int) (9 * k) + i / 2, x + s - m - i, y + (int) (9 * k) + i / 2 + 1, 0xFFD0E4FF);
            }
            case "ants" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                g.fill(x + 2, y + s / 3, x + s / 3, y + s * 2 / 3, 0xFF000091);
                g.fill(x + s * 2 / 3, y + s / 3, x + s - 2, y + s * 2 / 3, 0xFFE1000F);
            }
            case "creditcraft", "bank" -> Logos.creditCraftIcon(g, x, y, s);
            case "minetravail" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF1D3557, 0xFF14213D);
                Ui.roundRect(g, x + (int) (7 * k), y + (int) (12 * k), (int) (18 * k), (int) (13 * k), (int) (3 * k), 0xFFFF7A1A);
                g.fill(x + (int) (12 * k), y + (int) (8 * k), x + (int) (20 * k), y + (int) (12 * k), 0xFFFF7A1A);
                g.fill(x + (int) (14 * k), y + (int) (10 * k), x + (int) (18 * k), y + (int) (12 * k), 0xFF14213D);
                g.fill(x + (int) (7 * k), y + (int) (17 * k), x + (int) (25 * k), y + (int) (18 * k) + 1, 0xFF0FA3A3);
            }
            case "minebusiness" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF3D5AC4, 0xFF1F3A93);
                Ui.roundRect(g, x + (int) (6 * k), y + (int) (11 * k), (int) (20 * k), (int) (14 * k), (int) (3 * k), 0xFFFFFFFF);
                g.fill(x + (int) (12 * k), y + (int) (7 * k), x + (int) (20 * k), y + (int) (11 * k), 0xFFFFFFFF);
                g.fill(x + (int) (14 * k), y + (int) (9 * k), x + (int) (18 * k), y + (int) (11 * k), 0xFF1F3A93);
                g.fill(x + (int) (6 * k), y + (int) (17 * k), x + (int) (26 * k), y + (int) (18 * k) + 1, 0xFF1F3A93);
            }
            case "tiktok" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFF010101);
                int o = Math.max(1, (int) (1.2f * k));
                glyph(g, "♪", x - o, y - o, s, 0xFF25F4EE, 1.9f);
                glyph(g, "♪", x + o, y + o, s, 0xFFFE2C55, 1.9f);
                glyph(g, "♪", x, y, s, 0xFFFFFFFF, 1.9f);
            }
            case "youtube" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                Ui.roundRect(g, x + (int) (4 * k), y + (int) (9 * k), (int) (24 * k), (int) (15 * k), (int) (5 * k), 0xFFFF0000);
                glyph(g, "▶", x, y + (int) (0.5f * k), s, 0xFFFFFFFF, 1.0f);
            }
            case "serpent" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF2D6A2E, 0xFF14361A);
                int c = Math.max(2, (int) (4 * k));
                int[][] body = {{2, 5}, {3, 5}, {4, 5}, {4, 4}, {4, 3}, {5, 3}};
                for (int[] b : body) g.fill(x + b[0] * c, y + b[1] * c, x + b[0] * c + c - 1, y + b[1] * c + c - 1, 0xFF7CFC00);
                g.fill(x + 2 * c, y + 2 * c, x + 3 * c - 1, y + 3 * c - 1, 0xFFFF3B30);
            }
            case "aligne4" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF2D6BF0, 0xFF1A44B8);
                int c = Math.max(2, (int) (6 * k));
                for (int i = 0; i < 3; i++)
                    for (int j = 0; j < 3; j++)
                        Ui.circle(g, x + (int) ((9 + i * 7) * k), y + (int) ((10 + j * 7) * k), Math.max(1, c / 2),
                                (i + j) % 2 == 0 ? 0xFFFF3B30 : j == 2 ? 0xFFFFCC00 : 0xFF0E2B7A);
            }
            case "ultimo" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF1C1C1E, 0xFF000000);
                Ui.roundRect(g, x + (int) (7 * k), y + (int) (7 * k), (int) (13 * k), (int) (19 * k), (int) (2 * k), 0xFF1F74D6);
                Ui.roundRect(g, x + (int) (12 * k), y + (int) (6 * k), (int) (13 * k), (int) (19 * k), (int) (2 * k), 0xFFE8343C);
                glyph(g, "U", x + (int) (2.5f * k), y, s, 0xFFFFFFFF, 0.9f);
            }
            case "croixronds" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF7B79FF, 0xFF4B49C8);
                glyph(g, "✕○", x, y, s, 0xFFFFFFFF, 0.8f);
            }
            case "fusion" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFFF6CF5C, 0xFFEDB02E);
                glyph(g, "2048", x, y, s, 0xFFFFFFFF, 0.8f);
            }
            case "envol" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF70C5F0, 0xFFB8E6FA);
                g.fill(x + (int) (22 * k), y + (int) (14 * k), x + (int) (28 * k), y + s - 2, 0xFF5EBA3B);
                g.fill(x + (int) (21 * k), y + (int) (14 * k), x + (int) (29 * k), y + (int) (17 * k), 0xFF4A9E2C);
                Ui.roundRect(g, x + (int) (7 * k), y + (int) (11 * k), (int) (9 * k), (int) (8 * k), (int) (3 * k), 0xFFFFD60A);
                g.fill(x + (int) (13 * k), y + (int) (13 * k), x + (int) (14 * k) + 1, y + (int) (14 * k) + 1, 0xFF000000);
            }
            case "calendrier" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                var cd = fr.lapapeterie.temps.WorldCalendar.today(net.minecraft.client.Minecraft.getInstance().level);
                String wn = cd.weekdayName();
                Ui.scaled(g, wn.length() > 3 ? wn.substring(0, 3) : wn, x + s / 2f, y + 3 * k, 0.55f * k, 0xFFFF3B30, true);
                Ui.scaled(g, String.valueOf(cd.day()), x + s / 2f, y + 11 * k, 1.5f * k, 0xFF000000, true);
            }
            case "chrome" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                int cx = x + s / 2, cy = y + s / 2, rr = (int) (12 * k);
                Ui.circle(g, cx, cy, rr, 0xFFDB4437);
                g.fill(cx, cy, cx + rr, cy + rr, 0xFF0F9D58);
                g.fill(cx - rr, cy, cx, cy + rr, 0xFFF4B400);
                Ui.circle(g, cx, cy, (int) (6 * k), 0xFFFFFFFF);
                Ui.circle(g, cx, cy, (int) (4 * k), 0xFF4285F4);
            }
            case "meteo" -> {
                Ui.roundRectV(g, x, y, s, s, r, 0xFF4FA3F7, 0xFF1D6FD6);
                Ui.circle(g, x + (int) (13 * k), y + (int) (13 * k), (int) (6 * k), 0xFFFFD60A);
                Ui.roundRect(g, x + (int) (10 * k), y + (int) (16 * k), (int) (16 * k), (int) (8 * k), (int) (4 * k), 0xFFFFFFFF);
            }
            case "gps" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFFFFFFFF);
                g.fill(x + (int) (4 * k), y + (int) (20 * k), x + s - (int) (4 * k), y + (int) (23 * k), 0xFFFBBC04);
                g.fill(x + (int) (14 * k), y + (int) (3 * k), x + (int) (17 * k), y + s - (int) (3 * k), 0xFFB0B0B5);
                g.fill(x + (int) (3 * k), y + (int) (9 * k), x + s - (int) (3 * k), y + (int) (11 * k), 0xFFCFD8DC);
                Ui.circle(g, x + s / 2, y + (int) (12 * k), (int) (7 * k), 0xFF1A73E8);
                Ui.circle(g, x + s / 2, y + (int) (12 * k), Math.max(1, (int) (3 * k)), 0xFFFFFFFF);
                g.fill(x + s / 2 - Math.max(1, (int) (2 * k)), y + (int) (17 * k), x + s / 2 + Math.max(1, (int) (2 * k)), y + (int) (24 * k), 0xFF1A73E8);
            }
            case "boussole" -> {
                Ui.roundRect(g, x, y, s, s, r, 0xFF1C1C1E);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (11 * k), 0xFFFFFFFF);
                Ui.circle(g, x + s / 2, y + s / 2, (int) (10 * k), 0xFF1C1C1E);
                g.fill(x + s / 2 - 1, y + (int) (8 * k), x + s / 2 + 1, y + s / 2, 0xFFFF3B30);
                g.fill(x + s / 2 - 1, y + s / 2, x + s / 2 + 1, y + s - (int) (8 * k), 0xFFFFFFFF);
            }
            default -> Ui.roundRect(g, x, y, s, s, r, 0xFF8E8E93);
        }
        // Reflet doux et liseré : rend les icônes plus réalistes
        if (s >= 14) {
            Ui.roundRectV(g, x, y, s, s / 2, r, 0x24FFFFFF, 0x00FFFFFF);
            g.fill(x + r, y + s - 1, x + s - r, y + s, 0x28000000);
        }
    }

    private static void glyph(GuiGraphics g, String s, int x, int y, int size, int color, float scale) {
        float sc = size / 32f * scale * 1.2f;
        var font = Ui.font();
        g.pose().pushPose();
        g.pose().translate(x + size / 2f, y + size / 2f - 4 * sc, 0);
        g.pose().scale(sc, sc, 1);
        g.drawString(font, s, -font.width(s) / 2, 0, color, false);
        g.pose().popPose();
    }

    private Apps() {}
}
