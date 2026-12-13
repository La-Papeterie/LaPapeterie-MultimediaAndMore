package com.cinematv.forge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** IForgeMenuType.create de Forge : menu dont l'ouverture transporte des données (ExtendedScreenHandlerType). */
public final class IForgeMenuType {
    private IForgeMenuType() {}

    public interface IContainerFactory<T extends AbstractContainerMenu> { T create(int id, Inventory inv, FriendlyByteBuf buf); }

    public static <T extends AbstractContainerMenu> MenuType<T> create(IContainerFactory<T> f) {
        return new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType<>(f::create);
    }
}
