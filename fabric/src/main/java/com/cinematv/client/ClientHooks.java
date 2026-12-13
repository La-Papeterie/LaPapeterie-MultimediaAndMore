package com.cinematv.client;

import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.client.gui.TvOsScreen;
import com.cinematv.network.ModNetwork;
import com.cinematv.network.UpdateScreenPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ClientHooks {
    public static void openOs(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof ScreenBlockEntity be) {
            mc.setScreen(new TvOsScreen(be));
        }
    }

    /** Platine DJ : ouvre l'OS de l'écran le plus proche (≤ 32 blocs). */
    public static void openNearestScreen(BlockPos from) {
        ScreenBlockEntity best = nearestScreen(from);
        if (best != null) Minecraft.getInstance().setScreen(new TvOsScreen(best));
    }

    /** Écran OS : réglage de la taille seulement (sneak + clic droit). */
    public static void openSize(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof ScreenBlockEntity be)
            mc.setScreen(new com.cinematv.client.gui.TvSettingsScreen(null, be, true));
    }

    /** Télécommande liée à la télé en {@code pos}. */
    public static void openRemote(long pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.level.getBlockEntity(BlockPos.of(pos)) instanceof ScreenBlockEntity tv && tv.getBlockPos().distSqr(mc.player.blockPosition()) < 48 * 48)
            mc.setScreen(new com.cinematv.client.gui.RemoteScreen(tv));
        else
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("Télé liée introuvable ou trop loin"), true);
    }

    private static ScreenBlockEntity nearestScreen(BlockPos from) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        ScreenBlockEntity best = null;
        double bestD = 32 * 32;
        int cx = from.getX() >> 4, cz = from.getZ() >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!mc.level.hasChunk(cx + dx, cz + dz)) continue;
                for (var be : mc.level.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    if (be instanceof ScreenBlockEntity s) {
                        double d = s.getBlockPos().distSqr(from);
                        if (d < bestD) {
                            bestD = d;
                            best = s;
                        }
                    }
                }
            }
        }
        if (best == null)
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("Aucun écran CinemaTV à moins de 32 blocs."), true);
        return best;
    }

    public static void openMonitor(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.MonitorScreen(pos));
    }

    public static void openDj(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.DjScreen(pos));
    }

    public static void openComputer(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.ComputerScreen(pos));
    }

    public static void openToolConfig(net.minecraft.world.InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.setScreen(new com.cinematv.client.gui.DeviceConfigScreen(hand));
    }

    public static void openTicketMachine(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.TicketMachineScreen(pos));
    }

    public static void openNpc(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(id) instanceof com.cinematv.entity.ClubNpc n)
            mc.setScreen(new com.cinematv.client.gui.NpcScreen(n));
    }

    public static void openShop(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.ShopScreen(pos));
    }

    /** Réglages d'un appareil payant (distributeur ou caisse), depuis l'outil ou l'ordinateur de gestion. */
    public static void openShopSettings(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var be = mc.level.getBlockEntity(pos);
        if (com.cinematv.compat.EcoBar.isClub(be)) mc.setScreen(new com.cinematv.client.gui.BarRegisterScreen(mc.screen, pos));
        else if (be instanceof com.cinematv.block.TicketMachineBlockEntity) mc.setScreen(new com.cinematv.client.gui.TicketMachineScreen(mc.screen, pos));
    }

    /** Depuis les réglages de la caisse Économie (option « boîte de nuit ») : prix du bar. */
    public static void openClubPrices(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.BarRegisterScreen(mc.screen, pos));
    }

    public static void openNeonSign(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.NeonSignScreen(null, pos));
    }

    public static void openVideoScreen(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.VideoScreenConfigScreen(pos));
    }

    public static void openSpeakerSound(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.SpeakerSoundScreen(null, pos));
    }

    public static void openDeviceConfig(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.setScreen(new com.cinematv.client.gui.DeviceConfigScreen(pos));
    }

    public static void send(ScreenBlockEntity be, String url, int width, int height, int volume, boolean powered) {
        ModNetwork.CHANNEL.sendToServer(new UpdateScreenPacket(be.getBlockPos(), url, width, height, volume, powered));
        be.clientApply(url, width, height, volume, powered);
    }

    private ClientHooks() {}
}
