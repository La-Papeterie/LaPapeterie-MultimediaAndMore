package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Appareil payant (distributeur de tickets, caisse du bar) : gérant (qui l'a posé et touche les recettes),
 * nom de l'entreprise et réglages modifiables depuis l'ordinateur de gestion.
 */
public abstract class ShopBlockEntity extends BlockEntity {
    public UUID owner;
    public String ownerName = "", company = "";

    protected ShopBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void setOwner(Player p) {
        owner = p.getUUID();
        ownerName = p.getName().getString();
        setChanged();
    }

    /** Gérant, opérateur, ou joueur muni de l'outil de réglage. */
    public boolean canManage(Player p) {
        return p.hasPermissions(2) || owner == null || owner.equals(p.getUUID()) || p.getAbilities().instabuild
                || p.getMainHandItem().getItem() instanceof com.cinematv.item.ConfigToolItem
                || p.getOffhandItem().getItem() instanceof com.cinematv.item.ConfigToolItem;
    }

    public String company() {
        return company.isEmpty() ? (ownerName.isEmpty() ? "Établissement" : ownerName) : company;
    }

    /** Réglages modifiables (envoyés par l'écran de réglage). */
    protected abstract void writeSettings(CompoundTag t);

    protected abstract void readSettings(CompoundTag t);

    public CompoundTag settings() {
        CompoundTag t = new CompoundTag();
        t.putString("Company", company);
        writeSettings(t);
        return t;
    }

    public void applySettings(CompoundTag t) {
        company = clip(t.getString("Company"), 32);
        readSettings(t);
        sync();
    }

    public static String clip(String s, int max) {
        return s == null ? "" : s.length() > max ? s.substring(0, max) : s;
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.merge(settings());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        company = tag.getString("Company");
        readSettings(tag);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
