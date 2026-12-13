package com.cinematv.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Vraie télé 16:9 (modèle 3D, 2 blocs de large) : sur pied ou murale. Même OS que le SmartScreen. */
public class TvBlock extends ScreenBlock {
    public final boolean wall;
    /** Taille (1 = 30x16 px d'image) et télé plate (bords et épaisseur fins). */
    public final float scale;
    public final boolean flat;

    public TvBlock(Properties props, boolean wall) {
        this(props, wall, 1f, false);
    }

    public TvBlock(Properties props, boolean wall, float scale, boolean flat) {
        super(props);
        this.wall = wall;
        this.scale = scale;
        this.flat = flat;
    }

    private static final VoxelShape STAND_NS = Shapes.or(Block.box(2, 0, 4, 14, 5, 12), Block.box(0, 5, 7, 16, 16, 9));
    private static final VoxelShape STAND_EW = Shapes.or(Block.box(4, 0, 2, 12, 5, 14), Block.box(7, 5, 0, 9, 16, 16));

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (wall) return super.getShape(state, level, pos, ctx);
        return state.getValue(FACING).getAxis() == net.minecraft.core.Direction.Axis.Z ? STAND_NS : STAND_EW;
    }

    /** Zone de l'image dans le repère du rendu (x centré, y depuis le bas du bloc, z = face avant). */
    // Doit suivre tools/gen_tv.py (modèles 3D)
    private float bezel() { return flat ? 0.4f : 1f; }
    public float screenY0() { return ((wall ? 0 : 5) + bezel()) / 16f; }
    public float frontZ() { return 0.5f - (wall ? (flat ? 15 : 14) : (flat ? 7.5f : 7)) / 16f + 0.003f; }
    public float screenW() { return 30 / 16f * scale; }
    public float screenH() { return scale; }
}
