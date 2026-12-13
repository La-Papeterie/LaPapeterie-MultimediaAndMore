package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.StageLightBlock;
import com.cinematv.network.ConfigureDevicePacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;

/** Menu d'un appareil : 16 couleurs + arc-en-ciel, mode (basses / rythme), synchro. */
public class DeviceConfigScreen extends Screen {
    private static final String[] COLOR_NAMES = {"Blanc", "Orange", "Magenta", "Bleu clair", "Jaune", "Vert clair",
            "Rose", "Gris", "Gris clair", "Cyan", "Violet", "Bleu", "Marron", "Vert", "Rouge", "Noir"};

    private final BlockPos pos;
    private final net.minecraft.world.InteractionHand toolHand; // non null = on règle l'outil
    private int color, mode;
    private boolean sync, hasSync, powered = true;
    private Button modeBass, modeBeat, modeStatic, modeVoice, syncButton, powerButton;

    public DeviceConfigScreen(BlockPos pos) {
        super(Component.literal("Réglages"));
        this.pos = pos;
        this.toolHand = null;
    }

    /** Réglage de l'outil (sans bloc). */
    public DeviceConfigScreen(net.minecraft.world.InteractionHand hand) {
        super(Component.literal("Outil de réglage"));
        this.pos = null;
        this.toolHand = hand;
    }

    private BlockState state() {
        return minecraft.level.getBlockState(pos);
    }

    @Override
    protected void init() {
        if (toolHand != null) {
            var stack = minecraft.player.getItemInHand(toolHand);
            color = com.cinematv.item.ConfigToolItem.color(stack);
            mode = com.cinematv.item.ConfigToolItem.mode(stack);
            sync = com.cinematv.item.ConfigToolItem.sync(stack);
            hasSync = true;
        } else {
            BlockState st = state();
            if (!st.hasProperty(StageLightBlock.COLOR)) {
                onClose();
                return;
            }
            color = st.getValue(StageLightBlock.COLOR);
            mode = st.getValue(StageLightBlock.MODE).ordinal();
            hasSync = st.hasProperty(ClubDeviceBlock.SYNC);
            sync = !hasSync || st.getValue(ClubDeviceBlock.SYNC);
            powered = !st.hasProperty(StageLightBlock.POWERED) || st.getValue(StageLightBlock.POWERED);
        }

        int cx = width / 2, size = 22, gap = 4;
        int gridW = 8 * size + 7 * gap;
        int x0 = cx - gridW / 2, y0 = 50;
        for (int i = 0; i < 16; i++) {
            int id = i;
            int x = x0 + (i % 8) * (size + gap), y = y0 + (i / 8) * (size + gap);
            addRenderableWidget(new Swatch(x, y, size, id, COLOR_NAMES[i]));
        }
        addRenderableWidget(new Swatch(x0, y0 + 2 * (size + gap), gridW, StageLightBlock.RAINBOW, "Arc-en-ciel"));

        int y = y0 + 3 * (size + gap) + 18;
        modeBass = addRenderableWidget(Button.builder(Component.literal("Basses"), b -> { mode = 0; apply(); })
                .bounds(cx - 102, y, 49, 20).build());
        modeBeat = addRenderableWidget(Button.builder(Component.literal("Rythme"), b -> { mode = 1; apply(); })
                .bounds(cx - 50, y, 49, 20).build());
        modeVoice = addRenderableWidget(Button.builder(Component.literal("Voix"), b -> { mode = 3; apply(); })
                .bounds(cx + 2, y, 49, 20).build());
        modeVoice.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Suit les voix et le chant")));
        modeStatic = addRenderableWidget(Button.builder(Component.literal("Fixe"), b -> { mode = 2; apply(); })
                .bounds(cx + 54, y, 49, 20).build());
        modeStatic.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.literal("Toujours allumé, sans suivre la musique")));
        y += 34;
        if (hasSync) {
            syncButton = addRenderableWidget(Button.builder(Component.empty(), b -> { sync = !sync; apply(); })
                    .bounds(cx - 102, y, 204, 20).build());
            y += 24;
        }
        if (toolHand == null) {
            powerButton = addRenderableWidget(Button.builder(Component.empty(), b -> { powered = !powered; apply(); })
                    .bounds(cx - 102, y, 204, 20).build());
            y += 24;
        }
        if (toolHand == null && state().getBlock() instanceof ClubDeviceBlock cb && cb.kind.isSpeaker()) {
            addRenderableWidget(Button.builder(Component.literal("Réglages du son…"),
                            b -> minecraft.setScreen(new SpeakerSoundScreen(this, pos)))
                    .bounds(cx - 102, y, 204, 20).build());
            y += 24;
        }
        if (toolHand == null && state().getBlock() instanceof ClubDeviceBlock lb
                && (lb.kind == ClubDeviceBlock.Kind.LASER || lb.kind == ClubDeviceBlock.Kind.CEILING_LASER)) {
            addRenderableWidget(Button.builder(Component.literal("Programmer le laser (dessins)…"),
                            b -> minecraft.setScreen(new LaserEditorScreen(this, java.util.List.of(pos))))
                    .bounds(cx - 102, y, 204, 20).build());
            y += 24;
        }
        if (toolHand == null && state().getBlock() instanceof ClubDeviceBlock nb
                && (nb.kind == ClubDeviceBlock.Kind.NEON_SIGN || nb.kind == ClubDeviceBlock.Kind.NEON_LOGO)) {
            addRenderableWidget(Button.builder(Component.literal(nb.kind == ClubDeviceBlock.Kind.NEON_LOGO ? "Logo…" : "Texte et logo…"),
                            b -> minecraft.setScreen(new NeonSignScreen(this, pos)))
                    .bounds(cx - 102, y, 204, 20).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.literal("Terminé"), b -> onClose())
                .bounds(cx - 50, Math.max(y + 10, height - 30), 100, 20).build());
        refresh();
    }

    private void apply() {
        if (toolHand != null) {
            ModNetwork.CHANNEL.sendToServer(new com.cinematv.network.ConfigureToolPacket(toolHand, color, mode, sync));
            com.cinematv.item.ConfigToolItem.set(minecraft.player.getItemInHand(toolHand), color, mode, sync); // aperçu immédiat
        } else {
            ModNetwork.CHANNEL.sendToServer(new ConfigureDevicePacket(pos, color, mode, sync, powered));
        }
        refresh();
    }

    private void refresh() {
        modeBass.active = mode != 0;
        modeBeat.active = mode != 1;
        modeStatic.active = mode != 2;
        modeVoice.active = mode != 3;
        if (powerButton != null) powerButton.setMessage(Component.literal(powered ? "● Allumé (cliquer pour éteindre)" : "○ Éteint (cliquer pour allumer)"));
        if (syncButton != null) {
            syncButton.setMessage(Component.literal(sync ? "Synchro : OUI (tous ensemble)" : "Synchro : NON (mouvements décalés)"));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        Look.backdrop(g, width, height, true);
        Look.card(g, children(), 0);
        if (toolHand != null) Look.header(g, font, width, "OUTIL DE RÉGLAGE", "Clic droit sur un appareil pour appliquer ces réglages", Look.BLUE);
        else Look.header(g, font, width, state().getBlock().getName().getString(), null, Look.BLUE);
        g.drawCenteredString(font, "Couleur", width / 2, 38, Look.LABEL);
        super.render(g, mouseX, mouseY, pt);
        int y = modeBass.getY() - 12;
        g.drawCenteredString(font, "Lumière", width / 2, y, Look.LABEL);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Pastille de couleur cliquable (ou bande arc-en-ciel). */
    private class Swatch extends AbstractButton {
        private final int id;

        Swatch(int x, int y, int w, int id, String name) {
            super(x, y, w, 22, Component.literal(name));
            this.id = id;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(name)));
        }

        @Override
        public void onPress() {
            color = id;
            apply();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean selected = color == id;
            g.fill(x - 2, y - 2, x + w + 2, y + h + 2, selected ? 0xFFFFFFFF : isHoveredOrFocused() ? 0xFF888888 : 0xFF222222);
            if (id == StageLightBlock.RAINBOW) {
                for (int i = 0; i < w; i++) {
                    g.fill(x + i, y, x + i + 1, y + h, 0xFF000000 | Mth.hsvToRgb(i / (float) w, 1f, 1f));
                }
                g.drawCenteredString(font, getMessage(), x + w / 2, y + 7, 0xFFFFFFFF);
            } else {
                g.fill(x, y, x + w, y + h, 0xFF000000 | DyeColor.byId(id).getFireworkColor());
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
