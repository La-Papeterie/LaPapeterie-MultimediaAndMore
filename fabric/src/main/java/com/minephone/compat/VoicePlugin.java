package com.minephone.compat;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;

/** Greffon Simple Voice Chat : chargé par Voice Chat seulement s'il est installé. */
public class VoicePlugin implements VoicechatPlugin {
    static volatile VoicechatServerApi api;

    /**
     * Appel sur haut-parleur : la voix du correspondant sort aussi du téléphone de celui qui a mis le haut-parleur,
     * pour les joueurs autour (16 blocs), comme un vrai téléphone posé sur la table.
     */
    private static void speakerRelay(de.maxhenkel.voicechat.api.events.MicrophonePacketEvent e) {
        try {
            var sc = e.getSenderConnection();
            if (sc == null || api == null || PhoneVoice.SPEAKER.isEmpty()) return;
            java.util.UUID su = sc.getPlayer().getUuid();
            String call = PhoneVoice.callOf(su);
            if (call == null) return;
            var sender = (net.minecraft.server.level.ServerPlayer) sc.getPlayer().getPlayer();
            var members = PhoneVoice.members(call);
            for (java.util.UUID u : members) {
                if (u.equals(su) || !PhoneVoice.SPEAKER.contains(u)) continue;
                var host = sender.server.getPlayerList().getPlayer(u);
                if (host == null) continue;
                var pos = api.createPosition(host.getX(), host.getY() + 1.2, host.getZ());
                for (var o : host.serverLevel().players()) {
                    if (members.contains(o.getUUID()) || o.distanceToSqr(host) > 16 * 16) continue;
                    var oc = api.getConnectionOf(o.getUUID());
                    if (oc == null) continue;
                    api.sendLocationalSoundPacketTo(oc, e.getPacket().locationalSoundPacketBuilder().position(pos).distance(16f).build());
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public String getPluginId() {
        return "multimedia";
    }

    @Override
    public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        r.registerEvent(de.maxhenkel.voicechat.api.events.MicrophonePacketEvent.class, VoicePlugin::speakerRelay);
        // Enregistrement vidéo : on garde ce que le joueur dit et entend dans Voice Chat.
        r.registerEvent(de.maxhenkel.voicechat.api.events.ClientSoundEvent.class, e -> VoiceRec.own(e.getRawAudio()));
        r.registerEvent(de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent.EntitySound.class,
                e -> VoiceRec.entity(e.getId(), e.getRawAudio(), e.getDistance()));
        r.registerEvent(de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent.LocationalSound.class,
                e -> VoiceRec.located(e.getId(), e.getRawAudio(), e.getPosition().getX(), e.getPosition().getY(), e.getPosition().getZ(), e.getDistance()));
        r.registerEvent(de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent.StaticSound.class,
                e -> VoiceRec.located(e.getId(), e.getRawAudio(), Double.NaN, 0, 0, 0));
    }
}
