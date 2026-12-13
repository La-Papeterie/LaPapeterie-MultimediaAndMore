package com.cinematv.forge;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Remplaçant Fabric du SimpleChannel de Forge : chaque message a son propre identifiant de paquet
 * (&lt;canal&gt;_&lt;n&gt;), envoyé avec la Fabric Networking API.
 */
public final class SimpleChannel {
    private static MinecraftServer server;
    static {
        ServerLifecycleEvents.SERVER_STARTING.register(s -> server = s);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
    }

    static MinecraftServer server() { return server; }

    final ResourceLocation name;
    final Map<Class<?>, Msg<?>> byClass = new HashMap<>();

    SimpleChannel(ResourceLocation name) { this.name = name; }

    record Msg<M>(ResourceLocation id, BiConsumer<M, FriendlyByteBuf> enc, Function<FriendlyByteBuf, M> dec,
                  BiConsumer<M, Supplier<NetworkEvent.Context>> handler) {}

    public <M> void registerMessage(int index, Class<M> type, BiConsumer<M, FriendlyByteBuf> enc, Function<FriendlyByteBuf, M> dec,
                                    BiConsumer<M, Supplier<NetworkEvent.Context>> handler) {
        registerMessage(index, type, enc, dec, handler, Optional.empty());
    }

    public <M> void registerMessage(int index, Class<M> type, BiConsumer<M, FriendlyByteBuf> enc, Function<FriendlyByteBuf, M> dec,
                                    BiConsumer<M, Supplier<NetworkEvent.Context>> handler, Optional<NetworkDirection> dir) {
        Msg<M> m = new Msg<>(new ResourceLocation(name.getNamespace(), name.getPath() + "_" + index), enc, dec, handler);
        byClass.put(type, m);
        if (dir.isEmpty() || dir.get() == NetworkDirection.PLAY_TO_SERVER) {
            ServerPlayNetworking.registerGlobalReceiver(m.id(), (srv, p, h, buf, rs) -> {
                M msg = m.dec().apply(buf);
                NetworkEvent.Context c = new NetworkEvent.Context(p, srv, NetworkDirection.PLAY_TO_SERVER);
                m.handler().accept(msg, () -> c);
            });
        }
        if ((dir.isEmpty() || dir.get() == NetworkDirection.PLAY_TO_CLIENT)
                && net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
            ClientChannel.register(m);
        }
    }

    public <M> Builder<M> messageBuilder(Class<M> type, int index) { return new Builder<>(this, type, index, null); }

    public <M> Builder<M> messageBuilder(Class<M> type, int index, NetworkDirection dir) { return new Builder<>(this, type, index, dir); }

    @SuppressWarnings("unchecked")
    <M> FriendlyByteBuf encode(M msg, Msg<M>[] out) {
        Msg<M> m = (Msg<M>) byClass.get(msg.getClass());
        if (m == null) throw new IllegalArgumentException("Message non enregistré : " + msg.getClass());
        out[0] = m;
        FriendlyByteBuf b = PacketByteBufs.create();
        m.enc().accept(msg, b);
        return b;
    }

    @SuppressWarnings("unchecked")
    public <M> void send(PacketDistributor.PacketTarget target, M msg) {
        Msg<M>[] m = new Msg[1];
        FriendlyByteBuf b = encode(msg, m);
        for (ServerPlayer p : target.players()) ServerPlayNetworking.send(p, m[0].id(), new FriendlyByteBuf(b.copy()));
    }

    public <M> void sendTo(M msg, net.minecraft.network.Connection conn, NetworkDirection dir) {
        throw new UnsupportedOperationException("sendTo : utiliser send(PacketDistributor.PLAYER…)");
    }

    @SuppressWarnings("unchecked")
    public <M> void sendToServer(M msg) {
        Msg<M>[] m = new Msg[1];
        FriendlyByteBuf b = encode(msg, m);
        ClientChannel.send(m[0].id(), b);
    }

    public static final class Builder<M> {
        private final SimpleChannel ch; private final Class<M> type; private final int index; private final NetworkDirection dir;
        private BiConsumer<M, FriendlyByteBuf> enc; private Function<FriendlyByteBuf, M> dec;
        private BiConsumer<M, Supplier<NetworkEvent.Context>> handler;

        Builder(SimpleChannel ch, Class<M> type, int index, NetworkDirection dir) { this.ch = ch; this.type = type; this.index = index; this.dir = dir; }

        public Builder<M> encoder(BiConsumer<M, FriendlyByteBuf> e) { enc = e; return this; }
        public Builder<M> decoder(Function<FriendlyByteBuf, M> d) { dec = d; return this; }

        public Builder<M> consumerMainThread(BiConsumer<M, Supplier<NetworkEvent.Context>> h) {
            handler = (m, c) -> c.get().enqueueWork(() -> h.accept(m, c));
            return this;
        }

        public Builder<M> consumerNetworkThread(BiConsumer<M, Supplier<NetworkEvent.Context>> h) { handler = h; return this; }

        public Builder<M> consumer(BiConsumer<M, Supplier<NetworkEvent.Context>> h) { handler = h; return this; }

        public void add() { ch.registerMessage(index, type, enc, dec, handler, Optional.ofNullable(dir)); }
    }
}
