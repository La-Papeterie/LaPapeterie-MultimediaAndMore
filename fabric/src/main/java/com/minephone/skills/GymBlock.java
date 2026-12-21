package com.minephone.skills;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Appareil de salle de sport : tapis de course, sac de frappe ou barre de traction. Clic droit = séance. */
public class GymBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public final String type;

    public GymBlock(Properties p, String type) {
        super(p);
        this.type = type;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (type) {
            case "treadmill" -> Block.box(0, 0, 0, 16, 6, 16);
            case "bag" -> Block.box(4, 0, 4, 12, 24, 12);
            case "bench" -> Block.box(0, 0, 0, 16, 11, 16);
            default -> Block.box(0, 0, 0, 16, 16, 16);
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return type.equals("pullup") ? net.minecraft.world.phys.shapes.Shapes.empty() : getShape(s, l, p, c); // montants hors du bloc
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            Direction f = s.getValue(FACING);
            Vec3 c = Vec3.atBottomCenterOf(pos);
            Vec3 anchor;
            float yaw;
            switch (type) {
                case "treadmill" -> { // sur le tapis, face à la console
                    anchor = c.add(-f.getStepX() * 5 / 16.0, 4.3 / 16.0, -f.getStepZ() * 5 / 16.0); // sur la bande, derrière les poignées
                    yaw = f.toYRot();
                }
                case "bag" -> { // devant le sac, tourné vers lui
                    anchor = c.add(f.getStepX() * 0.8, 0, f.getStepZ() * 0.8); // à portée de poing
                    yaw = f.getOpposite().toYRot();
                }
                case "bench" -> { // allongé : pieds au bout du banc, épaules sous la barre (le rendu couche le joueur)
                    anchor = c.add(f.getStepX() * 20.6 / 16.0, 10.4 / 16.0, f.getStepZ() * 20.6 / 16.0); // pieds : les épaules tombent sous la barre
                    yaw = f.toYRot();
                }
                default -> { // suspendu à la barre, mains sur les poignées
                    anchor = c.add(0, 1 / 16.0, 0); // bras tendus, les mains touchent la barre
                    yaw = f.getOpposite().toYRot();
                }
            }
            ServerSkills.startGym(sp, pos, type, anchor, yaw);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Ne sert qu'à l'animation (rendu). */
    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(Skills.GYM_BE.get(), pos, state);
        }
    }
}
