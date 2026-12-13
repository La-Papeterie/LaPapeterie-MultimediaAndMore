package com.cinematv.forge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.function.Consumer;

/** NetworkHooks.openScreen de Forge, avec l'ExtendedScreenHandlerFactory de Fabric. */
public final class NetworkHooks {
    private NetworkHooks() {}

    public static void openScreen(ServerPlayer p, MenuProvider provider) { p.openMenu(provider); }

    public static void openScreen(ServerPlayer p, MenuProvider provider, net.minecraft.core.BlockPos pos) {
        openScreen(p, provider, b -> b.writeBlockPos(pos));
    }

    public static void openScreen(ServerPlayer p, MenuProvider provider, Consumer<FriendlyByteBuf> extra) {
        p.openMenu(new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory() {
            @Override public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buf) { extra.accept(buf); }
            @Override public Component getDisplayName() { return provider.getDisplayName(); }
            @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { return provider.createMenu(id, inv, player); }
        });
    }
}
