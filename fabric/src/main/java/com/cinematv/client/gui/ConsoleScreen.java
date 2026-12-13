package com.cinematv.client.gui;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.block.StageLightBlock;
import com.cinematv.client.AudioLink;
import com.cinematv.client.ClientHooks;
import com.cinematv.network.ConfigureDevicePacket;
import com.cinematv.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Console de la platine DJ : plan vu de dessus des appareils proches (24 blocs).
 * Clic sur un appareil = sélection ; le panneau de droite permet de l'allumer/éteindre et de le régler.
 */
public class ConsoleScreen extends Screen {
    private static final int RANGE_Y = 12;
    /** Rayon géré (blocs) autour du point central. */
    private final int RANGE;
    private final String appTitle;
    private final java.util.function.Predicate<BlockEntity> filter;
    private final Screen parent;

    private final BlockPos center;
    private final List<BlockPos> devices = new ArrayList<>();
    private final List<AbstractWidget> panel = new ArrayList<>();
    /** Sélection (un ou plusieurs appareils). */
    private final List<BlockPos> sel = new ArrayList<>();
    /** Appareil de référence de la sélection (ses réglages sont affichés). */
    private BlockPos selected;
    /** Type proposé dans la ligne "sélection par type". */
    private int typeIndex;
    private int mapX, mapY, mapS, panelX, panelW;
    private float scale;
    /** Rayon affiché (zoom) : de 4 à RANGE blocs autour de la platine. */
    private int view = -1;
    private int ticks;
    /** Champ de renommage (conservé entre les rafraîchissements du panneau). */
    private net.minecraft.client.gui.components.EditBox nameBox;
    private BlockPos nameFor;

    private void rename(BlockPos p) {
        if (nameBox == null) return;
        String n = com.cinematv.block.NamedDevice.clean(nameBox.getValue());
        ModNetwork.CHANNEL.sendToServer(new com.cinematv.network.RenameDevicePacket(p, n));
        if (minecraft.level.getBlockEntity(p) instanceof com.cinematv.block.NamedDevice d) d.setDeviceName(n); // aperçu
        nameBox.setFocused(false);
        setFocused(null);
    }
    /** Mode "dessiner la zone de son" : glisser sur le plan définit la boîte des enceintes sélectionnées. */
    private boolean zoneEdit;
    private double[] dragA, dragB;
    /** Enceintes dont les réglages ont changé (envoi groupé, 4 fois par seconde au plus). */
    private final java.util.Set<BlockPos> speakerDirty = new java.util.HashSet<>();

    private ClubDeviceBlockEntity speaker(BlockPos p) {
        return minecraft.level.getBlockEntity(p) instanceof ClubDeviceBlockEntity c && c.kind().isSpeaker() ? c : null;
    }

    private List<BlockPos> selectedSpeakers() {
        return sel.stream().filter(p -> speaker(p) != null).toList();
    }

    private void flushSpeakers() {
        for (BlockPos p : speakerDirty) {
            ClubDeviceBlockEntity c = speaker(p);
            if (c != null) ModNetwork.CHANNEL.sendToServer(
                    new com.cinematv.network.ConfigureSpeakerPacket(p, c.spkVolume, c.zone(), c.fadeDist, c.speakerFx));
        }
        speakerDirty.clear();
    }

    /** Curseur entier du panneau, appliqué à toutes les enceintes sélectionnées. */
    private AbstractWidget speakerSlider(int x, int y, int w, String label, int min, int max,
                                         java.util.function.ToIntFunction<ClubDeviceBlockEntity> get,
                                         java.util.function.ObjIntConsumer<ClubDeviceBlockEntity> set, List<BlockPos> group) {
        ClubDeviceBlockEntity ref = speaker(group.get(0));
        int range = max - min;
        return new net.minecraft.client.gui.components.AbstractSliderButton(x, y, w, 20, Component.empty(),
                (get.applyAsInt(ref) - min) / (double) range) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.literal(label + " : " + (min + (int) Math.round(value * range)) + " blocs"));
            }

            @Override
            protected void applyValue() {
                int v = min + (int) Math.round(value * range);
                for (BlockPos p : group) {
                    ClubDeviceBlockEntity c = speaker(p);
                    if (c == null) continue;
                    set.accept(c, v);
                    speakerDirty.add(p);
                }
            }
        };
    }

    /** Pixel du plan -> coordonnées monde continues (inverse de {@link #proj}). */
    private double[] unproj(double mx, double my) {
        double sx = (mx - mapX) / scale - view - 0.5, sy = (my - mapY) / scale - view - 0.5, dx, dz;
        switch (up()) {
            case SOUTH -> { dx = -sx; dz = -sy; }
            case EAST -> { dx = -sy; dz = sx; }
            case WEST -> { dx = sy; dz = -sx; }
            default -> { dx = sx; dz = sy; }
        }
        return new double[]{center.getX() + dx + 0.5, center.getZ() + dz + 0.5};
    }

    /** Rectangle monde continu [x0,x1]x[z0,z1] dessiné sur le plan. */
    private void worldRect(GuiGraphics g, double x0, double z0, double x1, double z1, int fill, int edge) {
        int[] a = proj(x0 - 0.5, z0 - 0.5), b = proj(x1 - 0.5, z1 - 0.5);
        int l = Math.min(a[0], b[0]), r = Math.max(a[0], b[0]), t = Math.min(a[1], b[1]), bo = Math.max(a[1], b[1]);
        g.fill(l, t, r, bo, fill);
        g.fill(l, t, r, t + 1, edge);
        g.fill(l, bo - 1, r, bo, edge);
        g.fill(l, t, l + 1, bo, edge);
        g.fill(r - 1, t, r, bo, edge);
    }

    /** Applique le rectangle glissé (cases monde) à toutes les enceintes sélectionnées. */
    private void applyDrag() {
        if (dragA == null || dragB == null) return;
        int minX = (int) Math.floor(Math.min(dragA[0], dragB[0])), maxX = (int) Math.floor(Math.max(dragA[0], dragB[0]));
        int minZ = (int) Math.floor(Math.min(dragA[1], dragB[1])), maxZ = (int) Math.floor(Math.max(dragA[1], dragB[1]));
        int max = ClubDeviceBlockEntity.MAX_RANGE;
        for (BlockPos p : selectedSpeakers()) {
            ClubDeviceBlockEntity c = speaker(p);
            c.zWest = Mth.clamp(p.getX() - minX, 0, max);
            c.zEast = Mth.clamp(maxX - p.getX(), 0, max);
            c.zNorth = Mth.clamp(p.getZ() - minZ, 0, max);
            c.zSouth = Mth.clamp(maxZ - p.getZ(), 0, max);
            speakerDirty.add(p);
        }
        flushSpeakers();
    }

    /** Titres de section du panneau (texte, y). */
    private final List<Object[]> sections = new ArrayList<>();

    private void section(String label, int y) {
        sections.add(new Object[]{label, y});
    }

    /** Appli de l'ordinateur de gestion : n'affiche que les appareils acceptés par {@code filter}. */
    public ConsoleScreen(Screen parent, BlockPos center, int range, String title,
                         java.util.function.Predicate<BlockEntity> filter) {
        super(Component.literal(title));
        this.parent = parent;
        this.center = center;
        this.RANGE = range;
        this.appTitle = title;
        this.filter = filter;
    }

    // ------------------------------------------------------------------ données

    private void scan() {
        devices.clear();
        int cx = center.getX() >> 4, cz = center.getZ() >> 4, r = (RANGE >> 4) + 1;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!minecraft.level.hasChunk(cx + dx, cz + dz)) continue;
                for (BlockEntity be : minecraft.level.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    BlockPos p = be.getBlockPos();
                    if (Math.abs(p.getX() - center.getX()) > RANGE || Math.abs(p.getZ() - center.getZ()) > RANGE
                            || Math.abs(p.getY() - center.getY()) > RANGE_Y || p.equals(center)) continue;
                    if ((be instanceof ScreenBlockEntity || be.getBlockState().hasProperty(StageLightBlock.POWERED)) && filter.test(be)) {
                        devices.add(p.immutable());
                    }
                }
            }
        }
        devices.sort(Comparator.comparingInt(BlockPos::getY));
        sel.removeIf(p -> !devices.contains(p));
        refreshRef();
    }

    /** La référence est le premier appareil réglable de la sélection (sinon le premier tout court). */
    private void refreshRef() {
        selected = sel.stream().filter(p -> !isScreen(p)).findFirst().orElse(sel.isEmpty() ? null : sel.get(0));
    }

    private void select(List<BlockPos> list) {
        sel.clear();
        sel.addAll(list);
        refreshRef();
        buildPanel();
    }

    /** Types d'appareils présents (un par bloc), dans l'ordre d'apparition. */
    private List<net.minecraft.world.level.block.Block> types() {
        List<net.minecraft.world.level.block.Block> out = new ArrayList<>();
        for (BlockPos p : devices) {
            var b = state(p).getBlock();
            if (!out.contains(b)) out.add(b);
        }
        return out;
    }

    private void setPower(BlockPos p, boolean on) {
        if (minecraft.level.getBlockEntity(p) instanceof ScreenBlockEntity s) {
            ClientHooks.send(s, s.getUrl().isEmpty() && on ? "https://www.youtube.com" : s.getUrl(),
                    s.getWidth(), s.getHeight(), s.getVolume(), on);
        } else {
            send(p, null, null, null, on);
        }
    }

    private BlockState state(BlockPos p) {
        return minecraft.level.getBlockState(p);
    }

    private boolean isScreen(BlockPos p) {
        return minecraft.level.getBlockEntity(p) instanceof ScreenBlockEntity;
    }

    private boolean isOn(BlockPos p) {
        if (minecraft.level.getBlockEntity(p) instanceof ScreenBlockEntity s) return s.isPowered();
        BlockState st = state(p);
        return !st.hasProperty(StageLightBlock.POWERED) || st.getValue(StageLightBlock.POWERED);
    }

    /** Envoie les réglages d'un appareil, en ne changeant que ce qui est demandé. */
    private void send(BlockPos p, Integer color, Integer mode, Boolean sync, Boolean powered) {
        BlockState st = state(p);
        if (!st.hasProperty(StageLightBlock.COLOR)) return;
        int c = color != null ? color : st.getValue(StageLightBlock.COLOR);
        int m = mode != null ? mode : st.getValue(StageLightBlock.MODE).ordinal();
        boolean s = sync != null ? sync : !st.hasProperty(ClubDeviceBlock.SYNC) || st.getValue(ClubDeviceBlock.SYNC);
        boolean pw = powered != null ? powered : isOn(p);
        ModNetwork.CHANNEL.sendToServer(new ConfigureDevicePacket(p, c, m, s, pw));
    }

    private void setAll(boolean on) {
        for (BlockPos p : devices) {
            if (minecraft.level.getBlockEntity(p) instanceof ScreenBlockEntity s) {
                ClientHooks.send(s, s.getUrl().isEmpty() && on ? "https://www.youtube.com" : s.getUrl(),
                        s.getWidth(), s.getHeight(), s.getVolume(), on);
            } else {
                send(p, null, null, null, on);
            }
        }
    }

    // ------------------------------------------------------------------ mise en page

    @Override
    protected void init() {
        scan();
        mapS = Math.min(height - 62, width / 2 - 10);
        mapX = 14;
        mapY = 50;
        if (view < 0) view = autoFit();
        updateScale();
        panelX = mapX + mapS + 14;
        panelW = width - panelX - 12;
        addRenderableWidget(Button.builder(Component.literal("−"), b -> zoom(2))
                .bounds(mapX + mapS - 38, mapY - 17, 18, 14).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> zoom(-2))
                .bounds(mapX + mapS - 18, mapY - 17, 18, 14).build());
        addRenderableWidget(Button.builder(Component.literal("← Bureau"), b -> onClose())
                .bounds(6, 6, 56, 16).build());
        addRenderableWidget(Button.builder(Component.literal("Tout allumer"), b -> setAll(true))
                .bounds(width - 186, 6, 86, 16).build());
        addRenderableWidget(Button.builder(Component.literal("Tout éteindre"), b -> setAll(false))
                .bounds(width - 96, 6, 86, 16).build());
        buildPanel();
    }

    /** Zoom initial : juste assez pour voir tous les appareils. */
    private int autoFit() {
        int far = 4;
        for (BlockPos p : devices) {
            far = Math.max(far, Math.max(Math.abs(p.getX() - center.getX()), Math.abs(p.getZ() - center.getZ())) + 2);
        }
        return Math.min(far, RANGE);
    }

    private void updateScale() {
        scale = mapS / (2f * view + 1);
    }

    private void zoom(int delta) {
        view = Mth.clamp(view + delta, 4, RANGE);
        updateScale();
    }

    private <T extends AbstractWidget> T panelWidget(T w) {
        panel.add(w);
        return addRenderableWidget(w);
    }

    private void buildPanel() {
        panel.forEach(this::removeWidget);
        panel.clear();
        int x = panelX, y = mapY + 26, w = Math.min(panelW, 220);
        sections.clear();
        section("SÉLECTION", y);
        y += 11;

        // Sélection par type : < Enceintes (4) >  [Tout]
        List<net.minecraft.world.level.block.Block> types = types();
        if (!types.isEmpty()) {
            typeIndex = Math.floorMod(typeIndex, types.size());
            var type = types.get(typeIndex);
            List<BlockPos> ofType = devices.stream().filter(d -> state(d).getBlock() == type).toList();
            int allW = 40, arrow = 16, mid = w - 2 * arrow - allW - 6;
            panelWidget(Button.builder(Component.literal("<"), b -> { typeIndex--; buildPanel(); })
                    .bounds(x, y, arrow, 20).build());
            Button pick = panelWidget(Button.builder(type.getName().copy().append(" (" + ofType.size() + ")"),
                    b -> select(ofType)).bounds(x + arrow + 2, y, mid, 20).build());
            pick.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                    Component.literal("Sélectionner tous les appareils de ce type")));
            panelWidget(Button.builder(Component.literal(">"), b -> { typeIndex++; buildPanel(); })
                    .bounds(x + arrow + 4 + mid, y, arrow, 20).build());
            panelWidget(Button.builder(Component.literal("Tout"), b -> select(devices))
                    .bounds(x + w - allW, y, allW, 20).build());
            y += 28;
        }
        if (selected == null) return;
        BlockPos ref = selected;
        List<BlockPos> group = List.copyOf(sel);

        if (group.size() == 1) {
            section("NOM", y);
            y += 11;
            if (nameBox == null || !ref.equals(nameFor)) {
                nameBox = new net.minecraft.client.gui.components.EditBox(font, x, y, w - 26, 18, Component.literal("Nom"));
                nameBox.setMaxLength(com.cinematv.block.NamedDevice.MAX_NAME);
                nameBox.setHint(Component.literal("Ex. : Lyre scène gauche"));
                nameBox.setValue(minecraft.level.getBlockEntity(ref) instanceof com.cinematv.block.NamedDevice d ? d.getDeviceName() : "");
                nameFor = ref;
            } else {
                nameBox.setX(x);
                nameBox.setY(y);
            }
            panelWidget(nameBox);
            panelWidget(Button.builder(Component.literal("✓"), b -> rename(ref)).bounds(x + w - 22, y - 1, 22, 20).build());
            y += 24;
        } else {
            nameBox = null;
            nameFor = null;
        }
        section("ÉTAT", y);
        y += 11;
        boolean refOn = isOn(ref);
        panelWidget(Button.builder(Component.literal(refOn ? "● Allumé — éteindre" : "○ Éteint — allumer"), b -> {
            group.forEach(p -> setPower(p, !refOn));
            ticks = 0;
        }).bounds(x, y, w, 20).build());
        y += 26;

        if (group.size() == 1 && isScreen(ref)) {
            section("ÉCRAN", y);
            y += 11;
            panelWidget(Button.builder(Component.literal("Ouvrir l'OS de l'écran"), b -> ClientHooks.openOs(ref))
                    .bounds(x, y, w, 20).build());
            return;
        }
        if (isScreen(ref)) return; // que des écrans : seulement allumer / éteindre
        if (group.size() == 1 && state(ref).getBlock() instanceof ClubDeviceBlock djb && djb.kind == ClubDeviceBlock.Kind.DJ_BOOTH) {
            section("MICRO", y);
            y += 11;
            panelWidget(Button.builder(Component.literal("Réglages du micro…"),
                    b -> minecraft.setScreen(new MicSettingsScreen(this, ref))).bounds(x, y, w, 20).build());
            y += 26;
        }
        BlockState st = state(ref);
        boolean onlySpeakers = group.stream().allMatch(p -> speaker(p) != null);
        if (!onlySpeakers) {
        section("COULEUR", y);
        y += 11;
        int chip = Math.max(10, Math.min(16, (w - 7 * 3) / 8));
        for (int i = 0; i < 16; i++) {
            int id = i;
            panelWidget(new Chip(x + (i % 8) * (chip + 3), y + (i / 8) * (chip + 3), chip, id,
                    () -> group.forEach(p -> send(p, id, null, null, null))));
        }
        y += 2 * (chip + 3);
        panelWidget(new Chip(x, y, 8 * chip + 7 * 3, StageLightBlock.RAINBOW,
                () -> group.forEach(p -> send(p, StageLightBlock.RAINBOW, null, null, null))));
        y += chip + 10;
        section("LUMIÈRE", y);
        y += 11;
        String[] names = {"Basses", "Rythme", "Fixe", "Voix"};
        int bw = (w - 12) / 4;
        for (int i = 0; i < 4; i++) {
            int m = i;
            Button b = panelWidget(Button.builder(Component.literal(names[i]),
                    bt -> group.forEach(p -> send(p, null, m, null, null))).bounds(x + i * (bw + 4), y, bw, 20).build());
            b.active = group.size() > 1 || st.getValue(StageLightBlock.MODE).ordinal() != i;
        }
        y += 26;
        if (st.hasProperty(ClubDeviceBlock.SYNC)) {
            boolean sync = st.getValue(ClubDeviceBlock.SYNC);
            panelWidget(Button.builder(Component.literal(sync ? "Synchro : OUI" : "Synchro : NON"),
                    b -> group.forEach(p -> send(p, null, null, !sync, null))).bounds(x, y, w, 20).build());
            y += 24;
        }
        }
        List<BlockPos> speakers = group.stream().filter(p -> state(p).getBlock() instanceof ClubDeviceBlock cb
                && cb.kind.isSpeaker()).toList();
        if (group.size() == 1 && st.getBlock() instanceof ClubDeviceBlock ccb && ccb.kind == ClubDeviceBlock.Kind.CAMERA) {
            section("VUE", y);
            y += 11;
            List<BlockPos> cams = devices.stream().filter(d -> state(d).getBlock() instanceof ClubDeviceBlock k
                    && k.kind == ClubDeviceBlock.Kind.CAMERA).toList();
            panelWidget(Button.builder(Component.literal("Voir en direct (plein écran)"),
                    b -> minecraft.setScreen(new CameraViewScreen(cams, Math.max(0, cams.indexOf(ref)))))
                    .bounds(x, y, w, 20).build());
            y += 24;
        }
        List<BlockPos> lasers = group.stream().filter(p -> state(p).getBlock() instanceof ClubDeviceBlock lb
                && (lb.kind == ClubDeviceBlock.Kind.LASER || lb.kind == ClubDeviceBlock.Kind.CEILING_LASER)).toList();
        if (!lasers.isEmpty()) {
            section("LASER", y);
            y += 11;
            panelWidget(Button.builder(Component.literal(lasers.size() > 1 ? "Programmer " + lasers.size() + " lasers…" : "Programmer le laser…"),
                    b -> minecraft.setScreen(new LaserEditorScreen(this, lasers))).bounds(x, y, w, 20).build());
            y += 24;
        }
        if (group.size() == 1 && st.getBlock() instanceof ClubDeviceBlock nb && (nb.kind == ClubDeviceBlock.Kind.NEON_SIGN || nb.kind == ClubDeviceBlock.Kind.NEON_LOGO)) {
            section("ENSEIGNE", y);
            y += 11;
            panelWidget(Button.builder(Component.literal("Texte et pictogramme…"),
                    b -> minecraft.setScreen(new NeonSignScreen(this, ref))).bounds(x, y, w, 20).build());
            y += 24;
        }
        if (!speakers.isEmpty()) {
            section("ZONE DE SON", y);
            y += 11;
            panelWidget(Button.builder(Component.literal(zoneEdit ? "✎ Dessin de zone : ACTIF (glisser sur le plan)" : "✎ Dessiner la zone sur le plan"),
                    b -> { zoneEdit = !zoneEdit; buildPanel(); }).bounds(x, y, w, 20).build());
            y += 22;
            panelWidget(speakerSlider(x, y, w, "Hauteur au-dessus", 0, 16, c -> c.zUp, (c, v) -> c.zUp = v, speakers));
            y += 22;
            panelWidget(speakerSlider(x, y, w, "Profondeur dessous", 0, 16, c -> c.zDown, (c, v) -> c.zDown = v, speakers));
            y += 22;
            panelWidget(speakerSlider(x, y, w, "Fondu après la zone", 0, 16, c -> c.fadeDist, (c, v) -> c.fadeDist = v, speakers));
            y += 24;
            String label = speakers.size() > 1 ? "Volume et effets (" + speakers.size() + " enceintes)…" : "Volume et effets…";
            panelWidget(Button.builder(Component.literal(label),
                    b -> minecraft.setScreen(new SpeakerSoundScreen(this, speakers))).bounds(x, y, w, 20).build());
        }
    }

    @Override
    public void tick() {
        // Rafraîchit le panneau (l'état vient du serveur) et la liste des appareils
        if (ticks % 5 == 0 && !speakerDirty.isEmpty()) flushSpeakers();
        boolean mouseDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), 0) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (++ticks % 10 == 0 && !mouseDown && (nameBox == null || !nameBox.isFocused())) buildPanel(); // pas pendant la saisie
        if (ticks % 100 == 0) scan();
    }

    // ------------------------------------------------------------------ plan

    /** Direction affichée en haut du plan : celle vers laquelle regarde le joueur. */
    private Direction up() {
        return minecraft.player != null ? minecraft.player.getDirection() : Direction.NORTH;
    }

    /** Position monde -> pixel du plan, tourné pour que le joueur regarde vers le haut. */
    private int[] proj(double wx, double wz) {
        double dx = wx - center.getX(), dz = wz - center.getZ(), sx, sy;
        switch (up()) {
            case SOUTH -> { sx = -dx; sy = -dz; }
            case EAST -> { sx = dz; sy = -dx; }
            case WEST -> { sx = -dz; sy = dx; }
            default -> { sx = dx; sy = dz; }
        }
        return new int[]{mapX + (int) ((sx + view + 0.5f) * scale), mapY + (int) ((sy + view + 0.5f) * scale)};
    }

    private int colorOf(BlockPos p, long now) {
        if (isScreen(p)) return 0xFF9AD0FF;
        BlockState st = state(p);
        int c = st.getValue(StageLightBlock.COLOR);
        return 0xFF000000 | AudioLink.color(c, now, (p.getX() + p.getZ()) * 0.05f);
    }

    private static String letter(BlockState st) {
        if (st.getBlock() instanceof ClubDeviceBlock cb) {
            return switch (cb.kind) {
                case MOVING_HEAD -> "L";
                case LASER -> "Z";
                case STROBE -> "S";
                case DISCO_BALL -> "B";
                case LED_FLOOR -> "D";
                case SPEAKER, LINE_ARRAY, STAGE_MONITOR -> "E";
                case SMOKE_MACHINE -> "F";
                case CONFETTI_CANNON -> "C";
                case DJ_BOOTH -> "P";
                case BAR_COUNTER -> "=";
                case BAR_SHELF, GLASS_SHELF -> "É";
                case NEON_SIGN, NEON_LOGO, NEON_TUBE -> "N";
                case CAMERA -> "K";
                case MONITOR -> "M";
                case COMPUTER -> "O";
                case FLAME_MACHINE -> "W";
                case PYRO_FOUNTAIN -> "*";
                case CO2_JET -> "J";
                case UV_CANNON -> "U";
                case DERBY_LIGHT -> "R";
                case CEILING_LASER -> "Z";
            };
        }
        if (st.getBlock() instanceof StageLightBlock) return "P";
        return "?";
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        long now = System.currentTimeMillis();
        // Fond + en-tête
        g.fill(0, 0, width, height, 0xF00A0E16);
        g.fill(0, 0, width, 28, 0xFF121826);
        g.fill(0, 28, width, 29, 0xFF2A3346);
        g.drawString(font, appTitle, 70, 10, 0xFF4FA3FF);
        g.drawString(font, devices.size() + " appareils", 70 + font.width(appTitle) + 10, 10, 0xFF6B7891);

        // Carte du plan
        card(g, mapX - 6, mapY - 20, mapX + mapS + 6, mapY + mapS + 6);
        Direction upDir = up();
        g.drawString(font, "PLAN  ·  " + view + " blocs", mapX, mapY - 15, 0xFF6B7891);
        g.fill(mapX, mapY, mapX + mapS, mapY + mapS, 0xFF070A10);
        int step = scale >= 9 ? 1 : 4;
        for (int d = -view; d <= view; d += step) {
            int gx = mapX + (int) ((d + view) * scale), gz = mapY + (int) ((d + view) * scale);
            g.fill(gx, mapY, gx + 1, mapY + mapS, 0x14FFFFFF);
            g.fill(mapX, gz, mapX + mapS, gz + 1, 0x14FFFFFF);
        }
        // Boussole : lettre cardinale au milieu de chaque bord
        String[] card = {letterOf(upDir), letterOf(upDir.getClockWise()), letterOf(upDir.getOpposite()), letterOf(upDir.getCounterClockWise())};
        g.drawCenteredString(font, card[0], mapX + mapS / 2, mapY + 3, 0xFFFFD54F);
        g.drawString(font, card[1], mapX + mapS - 9, mapY + mapS / 2 - 4, 0x88FFFFFF);
        g.drawCenteredString(font, card[2], mapX + mapS / 2, mapY + mapS - 11, 0x88FFFFFF);
        g.drawString(font, card[3], mapX + 3, mapY + mapS / 2 - 4, 0x88FFFFFF);
        g.enableScissor(mapX, mapY, mapX + mapS, mapY + mapS); // rien ne dépasse du plan

        // Platine (centre) et joueur
        int[] bp = proj(center.getX(), center.getZ());
        g.fill(bp[0] - 3, bp[1] - 3, bp[0] + 4, bp[1] + 4, 0xFFFFFFFF);
        if (minecraft.player != null) {
            int[] pp = proj(Mth.floor(minecraft.player.getX()), Mth.floor(minecraft.player.getZ()));
            // triangle "vous êtes ici", pointe vers le haut (= direction du regard)
            for (int k = 0; k < 5; k++) g.fill(pp[0] - k, pp[1] - 2 + k, pp[0] + k + 1, pp[1] - 1 + k, 0xFFFFD54F);
        }

        // Carte du panneau
        card(g, panelX - 8, mapY - 20, width - 8, height - 8);
        for (Object[] sec : sections) {
            int sy = (Integer) sec[1];
            g.drawString(font, (String) sec[0], panelX, sy, 0xFF6B7891);
            g.fill(panelX + font.width((String) sec[0]) + 4, sy + 4, Math.min(width - 16, panelX + Math.min(panelW, 220)), sy + 5, 0xFF222B3B);
        }

        // Zones des enceintes : sélectionnées en clair, les autres en pâle (appli SON ou mode dessin)
        boolean showZones = zoneEdit || appTitle.equals("SON");
        if (showZones) {
            for (BlockPos p : devices) {
                ClubDeviceBlockEntity c = speaker(p);
                if (c == null) continue;
                boolean selz = sel.contains(p);
                if (!selz && !appTitle.equals("SON")) continue;
                double x0 = p.getX() - c.zWest, x1 = p.getX() + 1 + c.zEast, z0 = p.getZ() - c.zNorth, z1 = p.getZ() + 1 + c.zSouth;
                if (selz && c.fadeDist > 0) {
                    worldRect(g, x0 - c.fadeDist, z0 - c.fadeDist, x1 + c.fadeDist, z1 + c.fadeDist, 0x0C29B6F6, 0x3329B6F6);
                }
                worldRect(g, x0, z0, x1, z1, selz ? 0x3329B6F6 : 0x1429B6F6, selz ? 0xFF29B6F6 : 0x5529B6F6);
            }
        }
        if (zoneEdit && dragA != null && dragB != null) {
            double x0 = Math.floor(Math.min(dragA[0], dragB[0])), x1 = Math.floor(Math.max(dragA[0], dragB[0])) + 1;
            double z0 = Math.floor(Math.min(dragA[1], dragB[1])), z1 = Math.floor(Math.max(dragA[1], dragB[1])) + 1;
            worldRect(g, x0, z0, x1, z1, 0x33FFD54F, 0xFFFFD54F);
        }

        // Appareils
        int size = Mth.clamp((int) scale - 2, 4, 14);
        BlockPos hovered = pick(mouseX, mouseY);
        for (BlockPos p : devices) {
            if (!visible(p)) continue;
            int[] q = proj(p.getX(), p.getZ());
            int x = q[0], z = q[1];
            boolean on = isOn(p);
            int col = on ? colorOf(p, now) : 0xFF555555;
            if (sel.contains(p)) g.fill(x - size / 2 - 2, z - size / 2 - 2, x + size / 2 + 3, z + size / 2 + 3, 0xFFFFFFFF);
            g.fill(x - size / 2 - 1, z - size / 2 - 1, x + size / 2 + 2, z + size / 2 + 2, 0xFF000000);
            g.fill(x - size / 2, z - size / 2, x + size / 2 + 1, z + size / 2 + 1, col);
            if (size >= 8) {
                String l = isScreen(p) ? "T" : letter(state(p));
                g.drawString(font, l, x - font.width(l) / 2 + 1, z - 3, on ? 0xFF000000 : 0xFFBBBBBB, false);
            }
        }

        g.disableScissor();

        // Panneau de droite
        int ty = mapY - 12;
        if (sel.size() > 1) {
            g.drawString(font, sel.size() + " appareils sélectionnés", panelX, ty, 0xFFFFFFFF);
            g.drawString(font, "Les réglages s'appliquent à tous", panelX, ty + 11, 0xFF6B7891);
        } else if (selected != null) {
            g.drawString(font, com.cinematv.block.NamedDevice.displayName(minecraft.level, selected), panelX, ty, 0xFFFFFFFF);
            g.drawString(font, selected.getX() + " · " + selected.getY() + " · " + selected.getZ(), panelX, ty + 11, 0xFF6B7891);
        } else {
            g.drawString(font, "Clic sur le plan : choisir", panelX, ty, 0xFFBBBBBB);
            g.drawString(font, "Maj + clic : ajouter à la sélection", panelX, ty + 11, 0xFF6B7891);
        }
        super.render(g, mouseX, mouseY, pt);

        if (hovered != null) {
            g.renderTooltip(font, List.of(Component.literal(com.cinematv.block.NamedDevice.displayName(minecraft.level, hovered)),
                            Component.literal((isOn(hovered) ? "Allumé" : "Éteint") + " — hauteur " + hovered.getY())),
                    java.util.Optional.empty(), mouseX, mouseY);
        }
    }

    private static String letterOf(Direction d) {
        return switch (d) {
            case NORTH -> "N";
            case SOUTH -> "S";
            case EAST -> "E";
            default -> "O";
        };
    }

    /** Fond de carte : panneau sombre avec liseré. */
    private static void card(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, 0xFF2A3346);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF111724);
    }

    private boolean visible(BlockPos p) {
        return Math.abs(p.getX() - center.getX()) <= view && Math.abs(p.getZ() - center.getZ()) <= view;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (mx >= mapX && my >= mapY && mx <= mapX + mapS && my <= mapY + mapS) {
            zoom(delta > 0 ? -2 : 2);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    /** Appareil sous la souris (le plus proche à moins de 6 px), ou null. */
    private BlockPos pick(double mx, double my) {
        if (mx < mapX || my < mapY || mx > mapX + mapS || my > mapY + mapS) return null;
        BlockPos best = null;
        double r = Math.max(4, scale / 2 + 1), bestD = r * r;
        for (BlockPos p : devices) {
            if (!visible(p)) continue;
            int[] q = proj(p.getX(), p.getZ());
            double dx = q[0] - mx, dz = q[1] - my;
            double d = dx * dx + dz * dz;
            if (d <= bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        boolean onMap = mx >= mapX && my >= mapY && mx <= mapX + mapS && my <= mapY + mapS;
        if (zoneEdit && onMap && button == 0 && !selectedSpeakers().isEmpty()) {
            dragA = unproj(mx, my);
            dragB = dragA;
            return true;
        }
        BlockPos p = pick(mx, my);
        if (p != null) {
            // Plusieurs appareils empilés au même endroit : chaque clic passe au suivant
            if (hasShiftDown()) {
                if (!sel.remove(p)) sel.add(p);
                refreshRef();
                buildPanel();
            } else if (sel.size() == 1 && sel.get(0).getX() == p.getX() && sel.get(0).getZ() == p.getZ()) {
                List<BlockPos> stack = devices.stream().filter(d -> d.getX() == p.getX() && d.getZ() == p.getZ()).toList();
                select(List.of(stack.get((stack.indexOf(sel.get(0)) + 1) % stack.size())));
            } else {
                select(List.of(p));
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragA != null) {
            double cx = Mth.clamp(mx, mapX, mapX + mapS), cy = Mth.clamp(my, mapY, mapY + mapS);
            dragB = unproj(cx, cy);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragA != null) {
            applyDrag();
            dragA = dragB = null;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void removed() {
        flushSpeakers();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (nameBox != null && nameBox.isFocused() && nameFor != null
                && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            rename(nameFor);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Pastille de couleur du panneau. */
    private class Chip extends AbstractButton {
        private final int id;
        private final Runnable action;

        Chip(int x, int y, int w, int id, Runnable action) {
            super(x, y, w, Math.min(w, 16), Component.literal(id == StageLightBlock.RAINBOW ? "Arc-en-ciel" : DyeColor.byId(id).getName()));
            this.id = id;
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
            ticks = 0;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean sel = selected != null && state(selected).hasProperty(StageLightBlock.COLOR)
                    && state(selected).getValue(StageLightBlock.COLOR) == id;
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, sel ? 0xFFFFFFFF : isHoveredOrFocused() ? 0xFF888888 : 0xFF222222);
            if (id == StageLightBlock.RAINBOW) {
                for (int i = 0; i < w; i++) g.fill(x + i, y, x + i + 1, y + h, 0xFF000000 | Mth.hsvToRgb(i / (float) w, 1f, 1f));
                g.drawCenteredString(font, getMessage(), x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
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
