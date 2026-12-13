package com.cinematv.forge;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** Cibles d'envoi, comme PacketDistributor de Forge. */
public final class PacketDistributor<T> {
    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>(p -> List.of(p));
    public static final PacketDistributor<Void> ALL = new PacketDistributor<>(v -> PlayerLookup.all(SimpleChannel.server()));
    public static final PacketDistributor<ResourceKey<Level>> DIMENSION = new PacketDistributor<>(k -> {
        ServerLevel l = SimpleChannel.server().getLevel(k);
        return l == null ? List.of() : PlayerLookup.world(l);
    });
    public static final PacketDistributor<Entity> TRACKING_ENTITY = new PacketDistributor<>(e -> PlayerLookup.tracking(e));
    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = new PacketDistributor<>(e -> {
        List<ServerPlayer> l = new ArrayList<>(PlayerLookup.tracking(e));
        if (e instanceof ServerPlayer p && !l.contains(p)) l.add(p);
        return l;
    });
    public static final PacketDistributor<LevelChunk> TRACKING_CHUNK = new PacketDistributor<>(c ->
            PlayerLookup.tracking((ServerLevel) c.getLevel(), c.getPos()));
    public static final PacketDistributor<TargetPoint> NEAR = new PacketDistributor<>(t -> {
        ServerLevel l = SimpleChannel.server().getLevel(t.dim);
        if (l == null) return List.of();
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : l.players())
            if (p != t.excluded && p.distanceToSqr(t.x, t.y, t.z) < t.r2) out.add(p);
        return out;
    });

    private final Function<T, Collection<ServerPlayer>> targets;

    private PacketDistributor(Function<T, Collection<ServerPlayer>> targets) { this.targets = targets; }

    public PacketTarget with(Supplier<T> s) { T v = s.get(); return () -> targets.apply(v); }

    public PacketTarget noArg() { return () -> targets.apply(null); }

    public interface PacketTarget { Collection<ServerPlayer> players(); }

    public static final class TargetPoint {
        final ServerPlayer excluded; final double x, y, z, r2; final ResourceKey<Level> dim;

        public TargetPoint(ServerPlayer excluded, double x, double y, double z, double r, ResourceKey<Level> dim) {
            this.excluded = excluded; this.x = x; this.y = y; this.z = z; this.r2 = r * r; this.dim = dim;
        }

        public TargetPoint(double x, double y, double z, double r, ResourceKey<Level> dim) { this(null, x, y, z, r, dim); }

        public static Supplier<TargetPoint> p(double x, double y, double z, double r, ResourceKey<Level> dim) {
            TargetPoint t = new TargetPoint(x, y, z, r, dim);
            return () -> t;
        }
    }

    @SuppressWarnings("unused")
    private static BlockPos unused() { return null; }
}
