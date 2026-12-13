package com.cinematv.network;

import com.cinematv.CinemaTV;
import net.minecraft.resources.ResourceLocation;
import com.cinematv.forge.NetworkDirection;
import com.cinematv.forge.NetworkRegistry;
import com.cinematv.forge.SimpleChannel;

public final class ModNetwork {
    private static final String VERSION = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CinemaTV.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private static int id;

    public static void register() {
        CHANNEL.messageBuilder(UpdateScreenPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UpdateScreenPacket::encode)
                .decoder(UpdateScreenPacket::decode)
                .consumerMainThread(UpdateScreenPacket::handle)
                .add();
        CHANNEL.messageBuilder(ConfigureDevicePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ConfigureDevicePacket::encode)
                .decoder(ConfigureDevicePacket::decode)
                .consumerMainThread(ConfigureDevicePacket::handle)
                .add();
        CHANNEL.messageBuilder(ConfigureToolPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ConfigureToolPacket::encode)
                .decoder(ConfigureToolPacket::decode)
                .consumerMainThread(ConfigureToolPacket::handle)
                .add();
        CHANNEL.messageBuilder(ConfigureSpeakerPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ConfigureSpeakerPacket::encode)
                .decoder(ConfigureSpeakerPacket::decode)
                .consumerMainThread(ConfigureSpeakerPacket::handle)
                .add();
        CHANNEL.messageBuilder(UpdateAudioFxPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UpdateAudioFxPacket::encode)
                .decoder(UpdateAudioFxPacket::decode)
                .consumerMainThread(UpdateAudioFxPacket::handle)
                .add();
        CHANNEL.messageBuilder(CameraAimPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CameraAimPacket::encode)
                .decoder(CameraAimPacket::decode)
                .consumerMainThread(CameraAimPacket::handle)
                .add();
        CHANNEL.messageBuilder(MonitorLinkPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(MonitorLinkPacket::encode)
                .decoder(MonitorLinkPacket::decode)
                .consumerMainThread(MonitorLinkPacket::handle)
                .add();
        CHANNEL.messageBuilder(RenameDevicePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RenameDevicePacket::encode)
                .decoder(RenameDevicePacket::decode)
                .consumerMainThread(RenameDevicePacket::handle)
                .add();
        CHANNEL.messageBuilder(DjUpdatePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DjUpdatePacket::encode)
                .decoder(DjUpdatePacket::decode)
                .consumerMainThread(DjUpdatePacket::handle)
                .add();
        CHANNEL.messageBuilder(DjSendPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DjSendPacket::encode)
                .decoder(DjSendPacket::decode)
                .consumerMainThread(DjSendPacket::handle)
                .add();
        CHANNEL.messageBuilder(ConfigureVideoScreenPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ConfigureVideoScreenPacket::encode)
                .decoder(ConfigureVideoScreenPacket::decode)
                .consumerMainThread(ConfigureVideoScreenPacket::handle)
                .add();
        CHANNEL.messageBuilder(DjActionPacket.class, id++)
                .encoder(DjActionPacket::encode)
                .decoder(DjActionPacket::decode)
                .consumerMainThread(DjActionPacket::handle)
                .add();
        CHANNEL.messageBuilder(MediaPacket.class, id++)
                .encoder(MediaPacket::encode)
                .decoder(MediaPacket::decode)
                .consumerMainThread(MediaPacket::handle)
                .add();
        CHANNEL.messageBuilder(LaserProgramPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LaserProgramPacket::encode)
                .decoder(LaserProgramPacket::decode)
                .consumerMainThread(LaserProgramPacket::handle)
                .add();
        CHANNEL.messageBuilder(NeonSignPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(NeonSignPacket::encode)
                .decoder(NeonSignPacket::decode)
                .consumerMainThread(NeonSignPacket::handle)
                .add();
        CHANNEL.messageBuilder(TicketMachinePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TicketMachinePacket::encode)
                .decoder(TicketMachinePacket::decode)
                .consumerMainThread(TicketMachinePacket::handle)
                .add();
        CHANNEL.messageBuilder(ShopPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShopPacket::encode)
                .decoder(ShopPacket::decode)
                .consumerMainThread(ShopPacket::handle)
                .add();
        CHANNEL.messageBuilder(NpcPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(NpcPacket::encode)
                .decoder(NpcPacket::decode)
                .consumerMainThread(NpcPacket::handle)
                .add();
        CHANNEL.messageBuilder(BladderPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BladderPacket::encode)
                .decoder(BladderPacket::decode)
                .consumerMainThread(BladderPacket::handle)
                .add();
        CHANNEL.messageBuilder(MicCrowdPacket.class, id++)
                .encoder(MicCrowdPacket::encode)
                .decoder(MicCrowdPacket::decode)
                .consumerMainThread(MicCrowdPacket::handle)
                .add();
        CHANNEL.messageBuilder(MicSettingsPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(MicSettingsPacket::encode)
                .decoder(MicSettingsPacket::decode)
                .consumerMainThread(MicSettingsPacket::handle)
                .add();
        // Flux de diffusion : client -> serveur (émetteur) puis serveur -> clients (relais), donc bidirectionnel.
        CHANNEL.messageBuilder(BroadcastChunkPacket.class, id++)
                .encoder(BroadcastChunkPacket::encode)
                .decoder(BroadcastChunkPacket::decode)
                .consumerMainThread(BroadcastChunkPacket::handle)
                .add();
    }

    private ModNetwork() {}
}
