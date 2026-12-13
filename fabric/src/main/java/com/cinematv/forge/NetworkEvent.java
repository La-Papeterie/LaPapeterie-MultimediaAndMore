package com.cinematv.forge;

import net.minecraft.server.level.ServerPlayer;
import java.util.concurrent.Executor;

public final class NetworkEvent {
    private NetworkEvent() {}

    public static final class Context {
        private final ServerPlayer sender;
        private final Executor exec;
        private final NetworkDirection dir;

        Context(ServerPlayer sender, Executor exec, NetworkDirection dir) { this.sender = sender; this.exec = exec; this.dir = dir; }

        public ServerPlayer getSender() { return sender; }
        public NetworkDirection getDirection() { return dir; }
        public java.util.concurrent.CompletableFuture<Void> enqueueWork(Runnable r) { return java.util.concurrent.CompletableFuture.runAsync(r, exec); }
        public void setPacketHandled(boolean b) {}
    }
}
