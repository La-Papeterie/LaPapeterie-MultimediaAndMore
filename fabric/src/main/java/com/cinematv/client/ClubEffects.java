package com.cinematv.client;

import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.StageLightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Particules côté client : fumée et confettis, déclenchées par la musique. */
public final class ClubEffects {

    public static void tick(Level level, BlockPos pos, BlockState state, ClubDeviceBlockEntity be) {
        if (!state.getValue(ClubDeviceBlock.POWERED)) return;
        switch (be.kind()) {
            case FLAME_MACHINE -> { flames(level, pos, state, be); return; }
            case PYRO_FOUNTAIN -> { pyro(level, pos, state, be); return; }
            case CO2_JET -> { co2(level, pos, state, be); return; }
            default -> {}
        }
        if (be.kind() == ClubDeviceBlock.Kind.SMOKE_MACHINE) {
            if (DjFx.active(pos)) djSmoke(level, pos, state); // la fumée ne sort que sur BOUFFÉE
            return;
        }
        if (be.kind() == ClubDeviceBlock.Kind.CONFETTI_CANNON && be.manualShot) {
            be.manualShot = false;
            shootConfetti(level, pos, state, be);
            return;
        }
        StageLightBlock.Mode mode = state.getValue(ClubDeviceBlock.MODE);
        BrowserManager.Entry e = AudioLink.forMode(be, mode);
        mode = AudioLink.effective(mode);
        if (e == null) return;
        boolean newBeat = be.lastBeats != e.beats;
        if (newBeat && be.lastBeats < 0) newBeat = false; // première lecture : pas de faux départ
        be.lastBeats = e.beats;
        if (be.kind() == ClubDeviceBlock.Kind.SMOKE_MACHINE) {
            smoke(level, pos, state, e, mode, newBeat);
        } else {
            confetti(level, pos, state, be, e, mode, newBeat);
        }
    }

    private static void smoke(Level level, BlockPos pos, BlockState state, BrowserManager.Entry e,
                              StageLightBlock.Mode mode, boolean newBeat) {
        RandomSource rnd = level.random;
        Direction f = state.getValue(ClubDeviceBlock.FACING);
        int count;
        if (mode != StageLightBlock.Mode.BEAT) {
            count = rnd.nextFloat() < 0.25f + 0.75f * e.bass ? 1 : 0; // nappe continue, plus dense sur les basses
        } else {
            count = newBeat && e.beats % 4 == 0 ? 10 : 0;              // grosse bouffée toutes les 4 mesures
        }
        double x = pos.getX() + 0.5 + f.getStepX() * 0.55;
        double y = pos.getY() + 0.22;
        double z = pos.getZ() + 0.5 + f.getStepZ() * 0.55;
        for (int i = 0; i < count; i++) {
            double sp = smokeSpeed(pos, rnd);
            fogPuff(level, rnd, x, y, z, f.getStepX() * sp + (rnd.nextDouble() - 0.5) * 0.04,
                    0.004 + rnd.nextDouble() * 0.008, f.getStepZ() * sp + (rnd.nextDouble() - 0.5) * 0.04);
        }
    }

    private static void confetti(Level level, BlockPos pos, BlockState state, ClubDeviceBlockEntity be,
                                 BrowserManager.Entry e, StageLightBlock.Mode mode, boolean newBeat) {
        long now = System.currentTimeMillis();
        if (mode == StageLightBlock.Mode.STATIC) return; // pas de tir automatique en mode Fixe
        boolean fire;
        if (mode == StageLightBlock.Mode.BASS) {
            fire = e.bass > 0.95f && now > be.cooldownUntil;
        } else {
            fire = newBeat && e.beats % 16 == 0 && now > be.cooldownUntil; // toutes les 16 mesures
        }
        if (!fire) return;
        be.cooldownUntil = now + 2500;
        shootConfetti(level, pos, state, be);
    }

    private static void shootConfetti(Level level, BlockPos pos, BlockState state, ClubDeviceBlockEntity be) {
        RandomSource rnd = level.random;
        boolean hanging = state.getValue(ClubDeviceBlock.HANGING);
        int colorId = state.getValue(ClubDeviceBlock.COLOR);
        double x = pos.getX() + 0.5, z = pos.getZ() + 0.5;
        double y = hanging ? pos.getY() + 0.3 : pos.getY() + 0.7;
        double up = hanging ? -0.3 : 0.9;
        for (int i = 0; i < 160; i++) {
            DyeColor c = colorId == StageLightBlock.RAINBOW ? DyeColor.byId(rnd.nextInt(16)) : DyeColor.byId(colorId);
            ClubParticles.confetti(level, x, y, z, (rnd.nextDouble() - 0.5) * 0.45, up * (0.7 + rnd.nextDouble() * 0.6),
                    (rnd.nextDouble() - 0.5) * 0.45, c.getFireworkColor());
        }
        for (int i = 0; i < 6; i++) {
            ClubParticles.fog(level, x, y, z, (rnd.nextDouble() - 0.5) * 0.1, up * 0.3, (rnd.nextDouble() - 0.5) * 0.1,
                    0.3f, 14, 0.95f, 0.5f, 12, 0.85f, 1.05f);
        }
        level.playLocalSound(pos, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 0.8f, 1.3f, false);
    }

    /** Fumée pilotée par la table DJ : nappe continue selon le niveau, ou bouffée déclenchée à la main. */
    private static void djSmoke(Level level, BlockPos pos, BlockState state) {
        RandomSource rnd = level.random;
        Direction f = state.getValue(ClubDeviceBlock.FACING);
        int count;
        int lvl = DjFx.smokeLevel(pos);           // densité réglée par le potard (-1 = non réglé)
        float d = (lvl < 0 ? 50 : lvl) / 100f;
        count = 1 + (int) (d * 5);
        double x = pos.getX() + 0.5 + f.getStepX() * 0.55, y = pos.getY() + 0.22, z = pos.getZ() + 0.5 + f.getStepZ() * 0.55;
        for (int i = 0; i < count; i++) {
            double sp = smokeSpeed(pos, rnd);
            double side = (rnd.nextDouble() - 0.5) * sp * 0.6; // le jet s'évase
            fogPuff(level, rnd, x, y, z, f.getStepX() * sp + f.getStepZ() * side,
                    0.004 + rnd.nextDouble() * 0.01, f.getStepZ() * sp + f.getStepX() * side);
        }
    }

    /** Machine à flammes : colonne de feu de ~3 blocs pendant le tir. */
    private static void flames(Level level, BlockPos pos, BlockState state, ClubDeviceBlockEntity be) {
        if (!DjFx.active(pos)) return;
        RandomSource rnd = level.random;
        double x = pos.getX() + 0.5, y = pos.getY() + 9 / 16.0, z = pos.getZ() + 0.5;
        if (be.manualShot) {
            be.manualShot = false;
            level.playLocalSound(pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 1.6f, 0.6f, false);
            level.playLocalSound(pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.2f, 0.5f, false);
        }
        if (level.getGameTime() % 6 == 0) level.playLocalSound(pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.5f, 0.6f, false);
        for (int i = 0; i < 14; i++) {
            level.addParticle(ParticleTypes.FLAME, x + (rnd.nextDouble() - 0.5) * 0.25, y, z + (rnd.nextDouble() - 0.5) * 0.25,
                    (rnd.nextDouble() - 0.5) * 0.05, 0.35 + rnd.nextDouble() * 0.25, (rnd.nextDouble() - 0.5) * 0.05);
        }
        if (rnd.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, x, y + 3, z, (rnd.nextDouble() - 0.5) * 0.05, 0.08, (rnd.nextDouble() - 0.5) * 0.05);
        }
    }

    /** Fontaine pyrotechnique (étincelles froides) : gerbe d'étincelles pendant 4 s. */
    private static void pyro(Level level, BlockPos pos, BlockState state, ClubDeviceBlockEntity be) {
        if (!DjFx.active(pos)) return;
        RandomSource rnd = level.random;
        boolean hanging = state.getValue(ClubDeviceBlock.HANGING);
        double x = pos.getX() + 0.5, y = hanging ? pos.getY() + 0.7 : pos.getY() + 5 / 16.0, z = pos.getZ() + 0.5;
        double dir = hanging ? -1 : 1;
        if (be.manualShot) {
            be.manualShot = false;
            level.playLocalSound(pos, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.2f, 0.7f, false);
        }
        if (level.getGameTime() % 4 == 0) level.playLocalSound(pos, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 0.6f, 1.4f, false);
        for (int i = 0; i < 18; i++) {
            double sp = 0.6 + rnd.nextDouble() * 0.35;
            ClubParticles.spark(level, x, y, z, (rnd.nextDouble() - 0.5) * 0.09, dir * sp, (rnd.nextDouble() - 0.5) * 0.09);
        }
    }

    /** Jet de CO2 : colonne blanche puissante et sifflement. */
    private static void co2(Level level, BlockPos pos, BlockState state, ClubDeviceBlockEntity be) {
        if (!DjFx.active(pos)) return;
        RandomSource rnd = level.random;
        boolean hanging = state.getValue(ClubDeviceBlock.HANGING);
        double x = pos.getX() + 0.5, y = hanging ? pos.getY() + 0.4 : pos.getY() + 10 / 16.0, z = pos.getZ() + 0.5;
        double dir = hanging ? -1 : 1;
        if (be.manualShot) {
            be.manualShot = false;
            level.playLocalSound(pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2.0f, 0.5f, false);
            level.playLocalSound(pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.5f, 0.6f, false);
        }
        for (int i = 0; i < 10; i++) {
            double sp = 0.75 + rnd.nextDouble() * 0.45;
            ClubParticles.fog(level, x + (rnd.nextDouble() - 0.5) * 0.1, y, z + (rnd.nextDouble() - 0.5) * 0.1,
                    (rnd.nextDouble() - 0.5) * 0.06, dir * sp, (rnd.nextDouble() - 0.5) * 0.06,
                    0.25f + rnd.nextFloat() * 0.15f, 22 + rnd.nextInt(14), 0.97f, 0.75f, 13, 0.86f, 1.07f);
        }
    }

    /** Bouffée de fumée de scène : nappe épaisse qui s'étale et reste longtemps. */
    private static void fogPuff(Level level, RandomSource rnd, double x, double y, double z, double vx, double vy, double vz) {
        ClubParticles.fog(level, x, y, z, vx, vy, vz, 0.5f + rnd.nextFloat() * 0.4f, 200 + rnd.nextInt(140),
                0.82f + rnd.nextFloat() * 0.1f, 0.42f, 8, 0.965f, 1.01f);
    }

    /** Vitesse de sortie pour que la fumée aille à {@code range} blocs (frottement 0,965 : distance ≈ v x 28). */
    private static double smokeSpeed(BlockPos pos, RandomSource rnd) {
        return DjFx.smokeRange(pos) / 28.0 * (0.6 + rnd.nextDouble() * 0.6);
    }

    private ClubEffects() {}
}
