package com.cinematv.network;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.StageLightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.cinematv.forge.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : couleur, mode et synchro d'un appareil (menu de réglage). */
public record ConfigureDevicePacket(BlockPos pos, int color, int mode, boolean sync, boolean powered) {

    public static void encode(ConfigureDevicePacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.pos);
        buf.writeVarInt(p.color);
        buf.writeVarInt(p.mode);
        buf.writeBoolean(p.sync);
        buf.writeBoolean(p.powered);
    }

    public static ConfigureDevicePacket decode(FriendlyByteBuf buf) {
        return new ConfigureDevicePacket(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
    }

    public static void handle(ConfigureDevicePacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        var level = player.level();
        if (!level.isLoaded(p.pos) || player.distanceToSqr(p.pos.getCenter()) > 32 * 32) return;
        BlockState st = level.getBlockState(p.pos);
        if (!(st.getBlock() instanceof ClubDeviceBlock) && !(st.getBlock() instanceof StageLightBlock)) return;
        StageLightBlock.Mode[] modes = StageLightBlock.Mode.values();
        st = st.setValue(StageLightBlock.COLOR, Mth.clamp(p.color, 0, StageLightBlock.RAINBOW))
                .setValue(StageLightBlock.MODE, modes[Mth.clamp(p.mode, 0, modes.length - 1)]);
        if (st.hasProperty(ClubDeviceBlock.SYNC)) st = st.setValue(ClubDeviceBlock.SYNC, p.sync);
        if (st.hasProperty(StageLightBlock.POWERED)) st = st.setValue(StageLightBlock.POWERED, p.powered);
        level.setBlock(p.pos, st, Block.UPDATE_ALL);
    }
}
