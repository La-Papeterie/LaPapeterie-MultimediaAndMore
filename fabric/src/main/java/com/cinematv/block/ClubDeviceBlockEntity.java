package com.cinematv.block;

import com.cinematv.CinemaTV;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Appareil de club. Pour les enceintes : réglages de diffusion du son (sauvegardés et synchronisés).
 * Le reste (lien vers l'écran, animation) vit côté client.
 */
public class ClubDeviceBlockEntity extends BlockEntity implements NamedDevice {
    /** Positions des enceintes chargées côté client. */
    public static final Set<BlockPos> CLIENT_SPEAKERS = ConcurrentHashMap.newKeySet();
    /** Tables DJ chargées côté client (leurs platines jouent même sans interface ouverte). */
    public static final Set<BlockPos> CLIENT_DJ = ConcurrentHashMap.newKeySet();
    /** Machines à effets chargées côté client (réagissent aux déclenchements de la table DJ). */
    public static final Set<BlockPos> CLIENT_FX = ConcurrentHashMap.newKeySet();

    // ---- Table DJ : niveau de fumée et d'UV pilotés depuis la table (0 = les machines suivent leur propre mode)
    public int smokeLevel, uvLevel;
    /** Réglages du micro de la table (volume, EQ, écho, réverbe). */
    public final SoundFx micFx = defaultMicFx();

    public static SoundFx defaultMicFx() {
        SoundFx f = new SoundFx();
        f.echo = 22;
        f.echoMs = 210;
        f.reverb = 18;
        f.eq[0] = -6;
        f.eq[3] = 3;
        return f;
    }

    public void setMicFx(SoundFx fx) {
        micFx.copyFrom(fx);
        micFx.clamp();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    /** Strobos allumés en continu depuis la table (jusqu'au prochain clic sur STROBO). */
    public boolean strobeHold;

    public void setStrobeHold(boolean on) {
        strobeHold = on;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    /** Portée de la fumée (blocs) réglée depuis la table. */
    public int smokeRange = 10;

    public void setSmokeRange(int v) {
        smokeRange = Mth.clamp(v, 2, 32);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    /** Platine affichée par les blocs Screen (0 = A, 1 = B, 2 = C vidéo). */
    public int screenDeck = 2;

    public void setScreenDeck(int d) {
        screenDeck = Mth.clamp(d, 0, 2);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public void setSmokeLevel(int v) {
        smokeLevel = Mth.clamp(v, 0, 100);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public void setUvLevel(int v) {
        uvLevel = Mth.clamp(v, 0, 100);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- Table DJ : platines A et B, crossfader 0 (tout A) .. 100 (tout B)
    public static final int DECKS = 3; // A, B (musique) et VIDÉO (muette, pour l'écran)
    public final String[] deckUrl = {"", "", ""};
    public final int[] deckVolume = {100, 100, 0};
    public final boolean[] deckClean = {false, false, false};
    /** Effets sonores propres à chaque platine. */
    public final SoundFx[] deckFx = {new SoundFx(), new SoundFx(), new SoundFx()};
    /** Pitch (vitesse) de chaque platine, en % : 84..116. */
    public final int[] deckSpeed = {100, 100, 100};
    public int crossfader = 50;
    public java.util.UUID djController;

    // ---- Boucles (loop) : longueur en temps, choisie dans LOOP_BEATS, au tempo d'origine du morceau (BPM x10)
    /** Longueurs de boucle proposées, en temps (beats) : 1/4, 1/2, 1, 2, 4, 8, 16, 32. */
    public static final float[] LOOP_BEATS = {0.25f, 0.5f, 1, 2, 4, 8, 16, 32};
    public static final String[] LOOP_NAMES = {"1/4", "1/2", "1", "2", "4", "8", "16", "32"};
    public final boolean[] deckLoop = {false, false, false};
    public final int[] deckLoopBeats = {4, 4, 4};
    public final int[] deckBpm = {1200, 1200, 1200};

    /** Durée de la boucle en secondes de média (le pitch accélère le média lui-même, donc pas de correction). */
    public double loopSeconds(int d) {
        return LOOP_BEATS[Mth.clamp(deckLoopBeats[d], 0, LOOP_BEATS.length - 1)] * 600.0 / Mth.clamp(deckBpm[d], 400, 2500);
    }

    /** Côté serveur : boucle d'une platine (marche/arrêt + longueur). */
    public void setLoop(int deck, boolean on, int beatsIdx) {
        if (deck < 0 || deck >= DECKS) return;
        deckLoop[deck] = on;
        deckLoopBeats[deck] = Mth.clamp(beatsIdx, 0, LOOP_BEATS.length - 1);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Côté serveur : tempo d'origine du morceau de la platine (BPM x10). */
    public void setBpm(int deck, int bpm10) {
        if (deck < 0 || deck >= DECKS) return;
        deckBpm[deck] = Mth.clamp(bpm10, 400, 2500);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    public final DeckHost[] decks = {new DeckHost(0), new DeckHost(1), new DeckHost(2)};

    /** Une platine vue comme une source de navigateur. */
    public final class DeckHost implements BrowserHost {
        public final int index;

        DeckHost(int index) {
            this.index = index;
        }

        public ClubDeviceBlockEntity booth() {
            return ClubDeviceBlockEntity.this;
        }

        /** Gain du crossfader (courbe à puissance constante) x volume de la platine. */
        public float crossGain() {
            if (index == 2) return 0f; // la fenêtre vidéo est muette
            double x = crossfader / 100.0;
            double g = index == 0 ? Math.cos(x * Math.PI / 2) : Math.sin(x * Math.PI / 2);
            return (float) (g * deckVolume[index] / 100.0);
        }

        @Override public BlockPos hostPos() { return worldPosition; }
        @Override public int slot() { return index + 1; }
        @Override public boolean browserActive() {
            return !deckUrl[index].isEmpty(); // les fenêtres de la table marchent même si la table est "éteinte"
        }
        @Override public String browserUrl() { return deckUrl[index]; }
        @Override public int aspectW() { return 16; }
        @Override public int aspectH() { return 9; }
        @Override public BlockPos audioCenter() { return worldPosition; }
        @Override public int masterVolume() { return 100; }
        @Override public float mixGain() { return crossGain(); }
        @Override public SoundFx soundFx() { return deckFx[index]; }
        @Override public int fxSpeed() { return deckSpeed[index]; }
        @Override public boolean cleanVideo() { return deckClean[index]; }
        @Override public java.util.UUID playController() { return djController; }
    }

    /** Côté serveur : réglages d'une platine (deck 0/1) ou du crossfader (deck -1). */
    public void setDeck(int deck, String url, int volume, boolean clean, int cross, java.util.UUID by) {
        setDeck(deck, url, volume, clean, cross, by, deck >= 0 && deck < DECKS ? deckSpeed[deck] : 100, null);
    }

    public void setDeck(int deck, String url, int volume, boolean clean, int cross, java.util.UUID by, int speed, SoundFx fx) {
        if (deck >= 0 && deck < DECKS) {
            String clean2 = ScreenBlockEntity.sanitizeUrl(url);
            deckUrl[deck] = clean2;
            deckVolume[deck] = Mth.clamp(volume, 0, 100);
            deckClean[deck] = clean;
            deckSpeed[deck] = Mth.clamp(speed, 84, 116);
            if (fx != null) {
                deckFx[deck].copyFrom(fx);
                deckFx[deck].clamp();
            }
        } else {
            crossfader = Mth.clamp(cross, 0, 100);
        }
        if (by != null) djController = by;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public static final int MAX_RANGE = 32;

    private String deviceName = "";

    @Override
    public String getDeviceName() {
        return deviceName;
    }

    @Override
    public void setDeviceName(String name) {
        deviceName = NamedDevice.clean(name);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- Enceinte : zone de diffusion (en blocs, vue de face) et volume
    public int spkVolume = 100;
    /**
     * Zone de diffusion : boîte autour de l'enceinte, en blocs, dans les directions du monde
     * (ouest, est, nord, sud, bas, haut ; 0..32 / 0..16), plus une distance de fondu au-delà de la boîte.
     * Dans la boîte : plein volume ; dans la bande de fondu : le son baisse jusqu'à zéro ; au-delà : rien.
     */
    public int zWest = 8, zEast = 8, zNorth = 8, zSouth = 8, zDown = 2, zUp = 6, fadeDist = 6;
    /** Source jouée par cette enceinte (table DJ ou SmartScreen) ; null = la plus proche. */
    public BlockPos linkedSource;
    /** Effets propres à cette enceinte (ex. son "étouffé" pour l'extérieur). */
    public final SoundFx speakerFx = new SoundFx();

    // ---- Laser : programme manuel (forme dessinée + mouvements)
    public final LaserProgram laserProgram = new LaserProgram();

    public void setLaserProgram(CompoundTag t) {
        laserProgram.load(t);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- Enseigne néon : texte libre, pictogramme, taille (%)
    public String neonText = "BAR";
    public int neonIcon = 0, neonSize = 100;

    /** Vrai si l'enseigne n'est pas l'enseigne "BAR" d'origine. */
    public boolean neonCustom() {
        return kind() == ClubDeviceBlock.Kind.NEON_LOGO || !"BAR".equals(neonText) || neonIcon != 0 || neonSize != 100;
    }

    public void setNeon(String text, int icon, int size) {
        neonText = text == null ? "" : text.length() > 24 ? text.substring(0, 24) : text;
        neonIcon = Mth.clamp(icon, 0, 10);
        neonSize = Mth.clamp(size, 30, 400);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- Caméra : orientation relative à son support (degrés)
    public float camYaw = 0, camPitch = 15;

    // ---- Moniteur : caméra affichée en permanence
    public BlockPos linkedCamera;

    // Côté client uniquement
    public BlockPos linkedScreen;
    public long nextLinkCheck;
    public float smoothed;
    public long lastFrameMs;
    public float pan, spin;
    public float dirX, dirY, dirZ;
    public int lastBeats = -1;
    public long cooldownUntil;
    /** Tir manuel demandé par la table DJ (côté client). */
    public boolean manualShot;
    /** Néon : surfaces éclairées par le halo coloré (recalculées toutes les 2 s), côté client. */
    public long glowScanAt;
    public float[] glowSurfaces;

    public ClubDeviceBlockEntity(BlockPos pos, BlockState state) {
        super(CinemaTV.CLUB_BE.get(), pos, state);
        if (state.getBlock() instanceof ClubDeviceBlock nb && nb.kind == ClubDeviceBlock.Kind.NEON_LOGO) {
            neonText = "";
            neonIcon = 1;
        }
        // Portées par défaut selon le modèle d'enceinte
        if (state.getBlock() instanceof ClubDeviceBlock b) {
            switch (b.kind) {
                case LINE_ARRAY -> { zWest = zEast = zNorth = zSouth = 16; zUp = 8; fadeDist = 10; }
                case STAGE_MONITOR -> { zWest = zEast = zNorth = zSouth = 4; zUp = 3; fadeDist = 3; }
                default -> {}
            }
        }
    }

    public ClubDeviceBlock.Kind kind() {
        return getBlockState().getBlock() instanceof ClubDeviceBlock b ? b.kind : ClubDeviceBlock.Kind.STROBE;
    }

    /** Côté serveur : caméra affichée par un moniteur. */
    public void setLinkedCamera(BlockPos cam) {
        linkedCamera = cam == null ? null : cam.immutable();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Côté serveur : orientation d'une caméra. */
    public void setAim(float yaw, float pitch) {
        camYaw = Mth.clamp(yaw, -80, 80);
        camPitch = Mth.clamp(pitch, -60, 70);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Côté serveur : nouveaux réglages de son. */
    /** Côté serveur : volume, zone, fondu et effets d'une enceinte. */
    public void setSound(int volume, int[] zone, int fade, SoundFx fx) {
        spkVolume = Mth.clamp(volume, 0, 100);
        zWest = Mth.clamp(zone[0], 0, MAX_RANGE);
        zEast = Mth.clamp(zone[1], 0, MAX_RANGE);
        zNorth = Mth.clamp(zone[2], 0, MAX_RANGE);
        zSouth = Mth.clamp(zone[3], 0, MAX_RANGE);
        zDown = Mth.clamp(zone[4], 0, 16);
        zUp = Mth.clamp(zone[5], 0, 16);
        fadeDist = Mth.clamp(fade, 0, 16);
        speakerFx.copyFrom(fx);
        speakerFx.clamp();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Côté serveur : source jouée par l'enceinte (ou par un Screen). */
    public void setLinkedSource(BlockPos src) {
        linkedSource = src == null ? null : src.immutable();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public int[] zone() {
        return new int[]{zWest, zEast, zNorth, zSouth, zDown, zUp};
    }

    /** Distance (blocs) d'un point à la boîte de diffusion, 0 s'il est dedans. */
    public double distanceToZone(Vec3 p) {
        double x0 = worldPosition.getX() - zWest, x1 = worldPosition.getX() + 1 + zEast;
        double z0 = worldPosition.getZ() - zNorth, z1 = worldPosition.getZ() + 1 + zSouth;
        double y0 = worldPosition.getY() - zDown, y1 = worldPosition.getY() + 1 + zUp;
        double dx = Math.max(0, Math.max(x0 - p.x, p.x - x1));
        double dy = Math.max(0, Math.max(y0 - p.y, p.y - y1));
        double dz = Math.max(0, Math.max(z0 - p.z, p.z - z1));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Gain 0..1 pour un auditeur : plein dans la zone, fondu linéaire sur {@code fadeDist} blocs ensuite. */
    public float gainAt(Vec3 ear) {
        double d = distanceToZone(ear);
        float g;
        if (d <= 0) g = 1f;
        else if (fadeDist <= 0) g = 0f;
        else g = (float) Math.max(0, 1 - d / fadeDist);
        return g * spkVolume / 100f;
    }

    /** Étagères du bar : 10 emplacements (5 en haut, 5 en bas). */
    public final net.minecraft.world.item.ItemStack[] shelf = new net.minecraft.world.item.ItemStack[10];
    {
        java.util.Arrays.fill(shelf, net.minecraft.world.item.ItemStack.EMPTY);
    }

    public void shelfChanged() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        {
            net.minecraft.nbt.ListTag sl = new net.minecraft.nbt.ListTag();
            for (int i = 0; i < shelf.length; i++)
                if (!shelf[i].isEmpty()) {
                    CompoundTag it = shelf[i].save(new CompoundTag());
                    it.putByte("Slot", (byte) i);
                    sl.add(it);
                }
            if (!sl.isEmpty()) tag.put("Shelf", sl);
        }
        if (!deviceName.isEmpty()) tag.putString("DevName", deviceName);
        if (linkedSource != null) tag.putLong("LinkSrc", linkedSource.asLong());
        if (kind().isSpeaker()) {
            tag.putInt("SpkVol", spkVolume);
            tag.putIntArray("Zone", zone());
            tag.putInt("FadeD", fadeDist);
            tag.put("SpkFx", speakerFx.save());
        }
        if (kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            for (int i = 0; i < DECKS; i++) {
                tag.putString("DeckUrl" + i, deckUrl[i]);
                tag.putInt("DeckVol" + i, deckVolume[i]);
                tag.putBoolean("DeckClean" + i, deckClean[i]);
                tag.putInt("DeckSpd" + i, deckSpeed[i]);
                tag.put("DeckFx" + i, deckFx[i].save());
                tag.putBoolean("DeckLoop" + i, deckLoop[i]);
                tag.putInt("DeckLoopB" + i, deckLoopBeats[i]);
                tag.putInt("DeckBpm" + i, deckBpm[i]);
            }
            tag.putInt("Cross", crossfader);
            tag.putInt("Smoke", smokeLevel);
            tag.putInt("Uv", uvLevel);
            tag.put("MicFx", micFx.save());
            tag.putBoolean("Strobe", strobeHold);
            tag.putInt("SmokeR", smokeRange);
            tag.putInt("ScrDeck", screenDeck);
            if (djController != null) tag.putUUID("DjCtrl", djController);
        }
        if (kind() == ClubDeviceBlock.Kind.MONITOR && linkedCamera != null) {
            tag.putLong("Cam", linkedCamera.asLong());
        }
        if (kind() == ClubDeviceBlock.Kind.LASER || kind() == ClubDeviceBlock.Kind.CEILING_LASER) {
            tag.put("LaserProg", laserProgram.save());
        }
        if (kind() == ClubDeviceBlock.Kind.NEON_SIGN || kind() == ClubDeviceBlock.Kind.NEON_LOGO) {
            tag.putString("NeonTxt", neonText);
            tag.putInt("NeonIco", neonIcon);
            tag.putInt("NeonSz", neonSize);
        }
        if (kind() == ClubDeviceBlock.Kind.CAMERA) {
            tag.putFloat("CamYaw", camYaw);
            tag.putFloat("CamPitch", camPitch);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        java.util.Arrays.fill(shelf, net.minecraft.world.item.ItemStack.EMPTY);
        for (net.minecraft.nbt.Tag x : tag.getList("Shelf", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag it = (CompoundTag) x;
            int i = it.getByte("Slot");
            if (i >= 0 && i < shelf.length) shelf[i] = net.minecraft.world.item.ItemStack.of(it);
        }
        deviceName = NamedDevice.clean(tag.getString("DevName"));
        linkedSource = tag.contains("LinkSrc") ? BlockPos.of(tag.getLong("LinkSrc")) : null;
        if (tag.contains("SpkVol")) {
            spkVolume = Mth.clamp(tag.getInt("SpkVol"), 0, 100);
            int[] z = tag.getIntArray("Zone");
            if (z.length == 6) {
                zWest = z[0]; zEast = z[1]; zNorth = z[2]; zSouth = z[3]; zDown = z[4]; zUp = z[5];
            } else if (tag.contains("RF")) { // ancienne zone (devant/derrière/côtés) : approximation en boîte
                int r = Math.max(Math.max(tag.getInt("RF"), tag.getInt("RB")), Math.max(tag.getInt("RL"), tag.getInt("RR")));
                zWest = zEast = zNorth = zSouth = Math.min(MAX_RANGE, Math.max(1, r * 2 / 3));
            }
            if (tag.contains("FadeD")) fadeDist = Mth.clamp(tag.getInt("FadeD"), 0, 16);
            if (tag.contains("SpkFx")) speakerFx.load(tag.getCompound("SpkFx"));
        }
        linkedCamera = tag.contains("Cam") ? BlockPos.of(tag.getLong("Cam")) : null;
        if (tag.contains("LaserProg")) laserProgram.load(tag.getCompound("LaserProg"));
        if (tag.contains("NeonTxt")) {
            neonText = tag.getString("NeonTxt");
            if (neonText.length() > 24) neonText = neonText.substring(0, 24);
            neonIcon = Mth.clamp(tag.getInt("NeonIco"), 0, 10);
            neonSize = Mth.clamp(tag.getInt("NeonSz"), 30, 400);
        }
        if (tag.contains("Cross")) {
            for (int i = 0; i < DECKS; i++) {
                deckUrl[i] = ScreenBlockEntity.sanitizeUrl(tag.getString("DeckUrl" + i));
                deckVolume[i] = Mth.clamp(tag.getInt("DeckVol" + i), 0, 100);
                deckClean[i] = tag.getBoolean("DeckClean" + i);
                deckSpeed[i] = tag.contains("DeckSpd" + i) ? Mth.clamp(tag.getInt("DeckSpd" + i), 84, 116) : 100;
                if (tag.contains("DeckFx" + i)) deckFx[i].load(tag.getCompound("DeckFx" + i));
                deckLoop[i] = tag.getBoolean("DeckLoop" + i);
                deckLoopBeats[i] = tag.contains("DeckLoopB" + i) ? Mth.clamp(tag.getInt("DeckLoopB" + i), 0, LOOP_BEATS.length - 1) : 4;
                deckBpm[i] = tag.contains("DeckBpm" + i) ? Mth.clamp(tag.getInt("DeckBpm" + i), 400, 2500) : 1200;
            }
            crossfader = Mth.clamp(tag.getInt("Cross"), 0, 100);
            smokeLevel = Mth.clamp(tag.getInt("Smoke"), 0, 100);
            uvLevel = Mth.clamp(tag.getInt("Uv"), 0, 100);
            if (tag.contains("MicFx")) micFx.load(tag.getCompound("MicFx"));
            strobeHold = tag.getBoolean("Strobe");
            smokeRange = tag.contains("SmokeR") ? Mth.clamp(tag.getInt("SmokeR"), 2, 32) : 10;
            screenDeck = tag.contains("ScrDeck") ? Mth.clamp(tag.getInt("ScrDeck"), 0, 2) : 2;
            djController = tag.hasUUID("DjCtrl") ? tag.getUUID("DjCtrl") : null;
        }
        if (tag.contains("CamYaw")) {
            camYaw = Mth.clamp(tag.getFloat("CamYaw"), -80, 80);
            camPitch = Mth.clamp(tag.getFloat("CamPitch"), -60, 70);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level lv) {
        super.setLevel(lv);
        if (level != null && level.isClientSide && kind().isSpeaker()) {
            CLIENT_SPEAKERS.add(worldPosition.immutable());
        }
        if (level != null && level.isClientSide && kind() == ClubDeviceBlock.Kind.DJ_BOOTH) {
            CLIENT_DJ.add(worldPosition.immutable());
        }
        if (level != null && level.isClientSide && kind().isFxMachine()) {
            CLIENT_FX.add(worldPosition.immutable());
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            CLIENT_SPEAKERS.remove(worldPosition);
            CLIENT_DJ.remove(worldPosition);
            CLIENT_FX.remove(worldPosition);
        }
    }

    public void onChunkUnloaded() {
        if (level != null && level.isClientSide) {
            CLIENT_SPEAKERS.remove(worldPosition);
            CLIENT_DJ.remove(worldPosition);
            CLIENT_FX.remove(worldPosition);
        }
    }

    public AABB getRenderBoundingBox() {
        return switch (kind()) {
            case MOVING_HEAD, LASER, DISCO_BALL, CEILING_LASER, DERBY_LIGHT, UV_CANNON -> new AABB(worldPosition).inflate(24);
            case FLAME_MACHINE, PYRO_FOUNTAIN, CO2_JET -> new AABB(worldPosition).inflate(2).expandTowards(0, 6, 0).expandTowards(0, -6, 0);
            case SPEAKER, LINE_ARRAY, STAGE_MONITOR -> new AABB(worldPosition).inflate(MAX_RANGE + 16); // pour l'aperçu de la zone et du fondu
            case STROBE -> new AABB(worldPosition).inflate(3);
            case NEON_TUBE -> new AABB(worldPosition).inflate(8); // halo coloré sur les surfaces proches
            case NEON_SIGN, NEON_LOGO -> new AABB(worldPosition).inflate(neonSize / 100.0 * 2 + 1);
            default -> new AABB(worldPosition).inflate(1);
        };
    }
}
