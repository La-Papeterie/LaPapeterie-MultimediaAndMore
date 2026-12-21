package com.minephone.skills;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Éclairage de salle de sport fixé au plafond : panneau LED hexagonal ou spot encastré (lumière 15). */
public class LightPanelBlock extends Block {
    private final boolean hex;

    public LightPanelBlock(Properties p, boolean hex) {
        super(p);
        this.hex = hex;
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return hex ? Block.box(0, 15, 0, 16, 16, 16) : Block.box(5, 15, 5, 11, 16, 11);
    }
}
