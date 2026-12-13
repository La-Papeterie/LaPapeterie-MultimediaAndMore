package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Géométrie d'une caméra selon son support : sol, plafond ou mur. */
public final class CameraUtil {
    /** Hauteur (dans le bloc) du pivot de la tête de caméra. */
    public static float pivotY(BlockState st) {
        if (st.getValue(ClubDeviceBlock.WALL)) return 0.44f;
        return st.getValue(ClubDeviceBlock.HANGING) ? 0.45f : 0.55f;
    }

    /** Point de vue de la caméra : {x, y, z, yaw, pitch} en coordonnées monde. */
    public static double[] eye(ClubDeviceBlockEntity c) {
        BlockState st = c.getBlockState();
        Direction f = st.getValue(ClubDeviceBlock.FACING);
        BlockPos p = c.getBlockPos();
        float yaw = f.toYRot() + c.camYaw, pitch = c.camPitch;
        double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
        // Regard (convention Minecraft) : on se place juste devant l'objectif
        double lx = -Math.sin(ry) * Math.cos(rp), ly = -Math.sin(rp), lz = Math.cos(ry) * Math.cos(rp);
        double x = p.getX() + 0.5 + lx * 0.25, y = p.getY() + pivotY(st) + ly * 0.25, z = p.getZ() + 0.5 + lz * 0.25;
        return new double[]{x, y, z, yaw, pitch};
    }

    private CameraUtil() {}
}
