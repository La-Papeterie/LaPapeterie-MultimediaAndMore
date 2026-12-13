package com.cinematv.client.gui;

import com.cinematv.shop.BarPrices;
import com.cinematv.block.ShopBlockEntity;
import com.cinematv.block.TicketMachineBlockEntity;
import com.cinematv.compat.Cal;
import com.cinematv.compat.Eco;
import com.cinematv.drink.Drink;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.ShopPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Achat au distributeur de tickets ou à la caisse du bar : choix de l'article puis paiement espèces ou carte. */
public class ShopScreen extends Screen {
    private record Entry(int index, String name, String detail, long price) {}

    private final BlockPos pos;
    private final List<Entry> entries = new ArrayList<>();
    private int selected = -1, scroll;
    private EditBox pin;
    private Button cash, card, mixBtn;
    /** -1 = pur, sinon index du diluant dans {@link BarPrices#MIXERS}. */
    private int mixer = -1;
    private int listX, listY, listW, listH, rowH = 22, cols = 1;

    public ShopScreen(BlockPos pos) {
        super(Component.literal("Paiement"));
        this.pos = pos;
    }

    private Object be() {
        var be = minecraft.level.getBlockEntity(pos);
        if (com.cinematv.compat.EcoBar.isClub(be)) return com.cinematv.compat.EcoBar.read(be);
        return be instanceof ShopBlockEntity s ? s : null;
    }

    private void build(Object s) {
        entries.clear();
        if (s instanceof TicketMachineBlockEntity m) {
            for (int i = 0; i < 3; i++)
                if (m.enabled[i]) entries.add(new Entry(i, TicketMachineBlockEntity.NAMES[i],
                        i == TicketMachineBlockEntity.SUB ? "Prélevé tous les " + Cal.span(m.days[i]) + " · résiliable" : "Valable " + Cal.span(m.days[i]),
                        m.price[i]));
        } else if (s instanceof BarPrices r) {
            int n = BarPrices.MENU.length;
            for (int i = 0; i < n; i++) {
                Drink d = BarPrices.MENU[i];
                String deg = d.alcohol ? " · " + d.degree + "°" : "";
                if (r.glass[i] > 0) entries.add(new Entry(i, (d == Drink.CHAMPAGNE ? "Coupe de " : "Verre de ") + d.name, BarPrices.doses(d) + " doses" + deg, r.glass[i]));
                if (r.bottle[i] > 0) entries.add(new Entry(n + i, "Bouteille de " + d.name, d.servings + " service" + (d.servings > 1 ? "s" : "") + deg, r.bottle[i]));
            }
            cols = 2;
        }
    }

    @Override
    protected void init() {
        Object s = be();
        if (s == null) {
            onClose();
            return;
        }
        build(s);
        listW = Math.min(width - 20, cols == 2 ? 420 : 260);
        listX = width / 2 - listW / 2;
        listY = 44;
        listH = height - listY - 88;
        int by = height - 52;
        cash = addRenderableWidget(Button.builder(Component.literal("Payer en espèces"), b -> pay(false)).bounds(width / 2 - 155, by, 150, 20).build());
        pin = new EditBox(font, width / 2 + 5, by, 60, 20, Component.literal("Code"));
        pin.setMaxLength(4);
        pin.setHint(Component.literal("Code"));
        pin.setFilter(v -> v.matches("\\d{0,4}"));
        pin.setFormatter((v, i) -> net.minecraft.util.FormattedCharSequence.forward("•".repeat(v.length()), net.minecraft.network.chat.Style.EMPTY));
        addRenderableWidget(pin);
        card = addRenderableWidget(Button.builder(Component.literal("Payer par carte"), b -> pay(true)).bounds(width / 2 + 70, by, 85, 20).build());
        mixBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            mixer = mixer + 1 >= BarPrices.MIXERS.length ? -1 : mixer + 1;
            update();
        }).bounds(width / 2 - 155, by - 24, 310, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Fermer"), b -> onClose()).bounds(width / 2 - 40, height - 26, 80, 20).build());
        update();
    }

    private void update() {
        boolean ok = selected >= 0 && selected < entries.size();
        cash.active = ok;
        boolean spirit = ok && be() instanceof BarPrices && entries.get(selected).index < BarPrices.MENU.length
                && BarPrices.mixable(BarPrices.MENU[entries.get(selected).index]);
        mixBtn.visible = spirit;
        mixBtn.setMessage(Component.literal("Service : " + (mixer < 0 ? "pur (2 doses)" : "avec " + BarPrices.MIXERS[mixer].name
                + " (1 dose + 3 de diluant)") + " · même prix"));
        card.active = ok && pin.getValue().length() == 4;
    }

    @Override
    public void tick() {
        pin.tick();
        update();
    }

    private void pay(boolean byCard) {
        if (selected < 0 || selected >= entries.size()) return;
        int idx = entries.get(selected).index;
        if (mixBtn.visible && mixer >= 0) idx += (mixer + 1) * 1000;
        ModNetwork.CHANNEL.sendToServer(ShopPacket.buy(pos, idx, byCard, byCard ? pin.getValue() : ""));
        pin.setValue("");
        if (be() instanceof TicketMachineBlockEntity) onClose();
    }

    private int perCol() {
        return Math.max(1, (entries.size() + cols - 1) / cols);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int cw = listW / cols;
        if (mx >= listX && mx < listX + listW && my >= listY && my < listY + listH) {
            int c = (int) ((mx - listX) / cw), r = (int) ((my - listY + scroll) / rowH);
            int i = c * perCol() + r;
            if (r < perCol() && i < entries.size()) {
                selected = i;
                update();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        int max = Math.max(0, perCol() * rowH - listH);
        scroll = Math.max(0, Math.min(max, scroll - (int) (d * 12)));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Look.backdrop(g, width, height, false);
        Object s = be();
        String title = s instanceof ShopBlockEntity sb ? sb.company() : s instanceof BarPrices bp ? bp.company : "";
        String sub = s instanceof TicketMachineBlockEntity m ? (m.event.isEmpty() ? "Billetterie" : "Billetterie · " + m.event) : "Carte du bar";
        Look.inset(g, listX - 4, listY - 4, listX + listW + 2, listY + listH + 4, 5, 0xFF141824);
        Look.header(g, font, width, title.isEmpty() ? sub : title, sub + " · " + Cal.full(minecraft.level.getDayTime()), Look.GOLD);
        if (entries.isEmpty()) g.drawCenteredString(font, "Rien à vendre pour le moment", width / 2, listY + 20, Look.MUTED);
        int cw = listW / cols;
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int c = i / perCol(), r = i % perCol();
            int x = listX + c * cw, y = listY + r * rowH - scroll;
            boolean hov = mx >= x && mx < x + cw - 4 && my >= y && my < y + rowH - 2 && my >= listY && my < listY + listH;
            g.fill(x, y, x + cw - 4, y + rowH - 2, i == selected ? 0xFF2E7D32 : hov ? 0xFF2A2F44 : 0xFF1A1E2C);
            String price = Eco.format(e.price);
            int pw = font.width(price);
            g.drawString(font, Clip.fit(font, e.name, cw - 16 - pw), x + 5, y + 3, 0xFFFFFFFF, false);
            g.pose().pushPose();
            g.pose().translate(x + 5, y + 13, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.drawString(font, Clip.fit(font, e.detail, (int) ((cw - 12) / 0.75f)), 0, 0, 0xFF9AA0B4, false);
            g.pose().popPose();
            g.drawString(font, price, x + cw - 8 - pw, y + 3, 0xFFFFD54F, false);
        }
        g.disableScissor();
        if (!Eco.present()) g.drawCenteredString(font, "§cMod La Papeterie - Économie absent", width / 2, height - 64, 0xFFFFFFFF);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Raccourcit un texte trop long avec « … ». */
    static final class Clip {
        static String fit(net.minecraft.client.gui.Font f, String s, int w) {
            if (f.width(s) <= w) return s;
            while (!s.isEmpty() && f.width(s + "…") > w) s = s.substring(0, s.length() - 1);
            return s + "…";
        }
    }
}
