package com.cinematv.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Tourne une forme définie face au nord vers la direction voulue (comme la rotation "y" des blockstates). */
public final class ShapeUtil {
    public static VoxelShape rotate(VoxelShape north, Direction facing) {
        if (facing == Direction.NORTH) return north;
        VoxelShape out = Shapes.empty();
        for (AABB b : north.toAabbs()) {
            AABB r = switch (facing) {
                case EAST -> new AABB(1 - b.maxZ, b.minY, b.minX, 1 - b.minZ, b.maxY, b.maxX);
                case SOUTH -> new AABB(1 - b.maxX, b.minY, 1 - b.maxZ, 1 - b.minX, b.maxY, 1 - b.minZ);
                case WEST -> new AABB(b.minZ, b.minY, 1 - b.maxX, b.maxZ, b.maxY, 1 - b.minX);
                default -> b;
            };
            out = Shapes.or(out, Shapes.create(r));
        }
        return out;
    }

    private ShapeUtil() {}
}
