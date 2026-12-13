package com.cinematv.compat;

import com.cinematv.CinemaTV;
import com.cinematv.client.audio.Adpcm;
import com.cinematv.network.BroadcastChunkPacket;
import com.cinematv.network.ModNetwork;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import com.cinematv.forge.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Extension Simple Voice Chat : la voix d'un joueur qui parle dans un micro est décodée sur le serveur,
 * puis envoyée comme une voie de la table DJ (emplacement {@link MicRouter#MIC_SLOT}) : elle sort par
 * les enceintes liées, avec leurs zones et leurs effets. Le chat de proximité normal est coupé pendant ce temps.
 */
public class VoiceMicPlugin implements VoicechatPlugin {
    private VoicechatApi api;
    private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> seq = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return CinemaTV.MODID + "_tv";
    }

    @Override
    public void initialize(VoicechatApi api) {
        this.api = api;
        CinemaTV.LOGGER.info("Micro CinemaTV branché sur Simple Voice Chat");
    }

    @Override
    public void registerEvents(EventRegistration reg) {
        reg.registerEvent(MicrophonePacketEvent.class, this::onMic);
    }

    private void onMic(MicrophonePacketEvent event) {
        if (event.getSenderConnection() == null || api == null) return;
        UUID id = event.getSenderConnection().getPlayer().getUuid();
        BlockPos target = MicRouter.TARGET.get(id);
        boolean crowd = false;
        if (target == null) {
            target = MicRouter.CROWD_TARGET.get(id); // dans la foule, devant un micro tendu
            crowd = target != null;
        }
        if (target == null) {
            OpusDecoder d = decoders.remove(id);
            if (d != null) d.close();
            return; // pas de micro en main (ou pas de source proche) : voix normale
        }
        byte[] opus = event.getPacket().getOpusEncodedData();
        OpusDecoder dec = decoders.computeIfAbsent(id, k -> api.createDecoder());
        if (opus == null || opus.length == 0) {
            dec.resetState(); // fin de prise de parole
            if (!crowd) event.cancel();
            return;
        }
        short[] pcm = dec.decode(opus);
        if (!crowd) event.cancel(); // le chanteur : sa voix ne passe plus que par les enceintes (la foule garde sa voix normale)
        if (pcm == null || pcm.length == 0) return;
        int frames = pcm.length;
        float[] stereo = new float[frames * 2];
        for (int i = 0; i < frames; i++) {
            float v = pcm[i] / 32768f * (crowd ? 1.1f : 1.4f); // un peu de gain, comme une table de mixage
            stereo[i * 2] = v;
            stereo[i * 2 + 1] = v;
        }
        byte[] block = Adpcm.encode(stereo, frames);
        int n = seq.merge(id, 1, Integer::sum);
        ServerPlayer speaker = MicRouter.PLAYERS.get(id);
        if (speaker == null) return;
        BroadcastChunkPacket pkt = new BroadcastChunkPacket(target, MicRouter.MIC_SLOT, (byte) 1, n, 0, 1, block);
        PacketDistributor.TargetPoint point = new PacketDistributor.TargetPoint(speaker,
                target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, 128, speaker.level().dimension());
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point), pkt);
    }
}
