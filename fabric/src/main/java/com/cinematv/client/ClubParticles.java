package com.cinematv.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Particules des machines : brouillard (fumée, CO2), confettis et étincelles. Contrairement aux particules
 * de base, elles gardent une luminosité minimale : dans une boîte de nuit sombre on les voit quand même.
 */
public final class ClubParticles {

    private static TextureAtlasSprite sprite(String ns, String path) {
        var tex = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
        return tex instanceof TextureAtlas atlas ? atlas.getSprite(new ResourceLocation(ns, path)) : null;
    }

    private static int lift(int packed, int minBlock) {
        int block = (packed >> 4) & 0xF, sky = (packed >> 20) & 0xF;
        return sky << 20 | Math.max(block, minBlock) << 4;
    }

    // ---------------------------------------------------------------- brouillard

    static final class Fog extends TextureSheetParticle {
        private final float baseAlpha, grow;
        private final int minLight;

        Fog(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
            float size, int life, float gray, float alpha, int minLight, float friction, float grow) {
            super(level, x, y, z);
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = size;
            this.lifetime = life;
            this.rCol = this.gCol = this.bCol = gray;
            this.baseAlpha = alpha;
            this.alpha = 0;
            this.minLight = minLight;
            this.friction = friction;
            this.gravity = 0;
            this.grow = grow;
            this.hasPhysics = true;
            this.roll = this.oRoll = random.nextFloat() * 6.28f;
            pickSprite();
        }

        private void pickSprite() {
            int frame = Math.min(11, age * 12 / Math.max(1, lifetime));
            TextureAtlasSprite s = sprite("minecraft", "big_smoke_" + frame);
            if (s != null) setSprite(s);
        }

        @Override
        public void tick() {
            super.tick();
            quadSize *= grow;
            oRoll = roll;
            roll += 0.004f;
            float t = age / (float) lifetime;
            alpha = baseAlpha * Math.min(1f, t * 8f) * (1f - t * t);
            if (age % 10 == 0) pickSprite();
        }

        @Override
        protected int getLightColor(float pt) {
            return lift(super.getLightColor(pt), minLight);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    // ---------------------------------------------------------------- confettis

    static final class Confetti extends TextureSheetParticle {
        private final float phase, spin;

        Confetti(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, int rgb) {
            super(level, x, y, z);
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.045f + random.nextFloat() * 0.035f;
            this.lifetime = 140 + random.nextInt(80);
            this.rCol = (rgb >> 16 & 0xFF) / 255f;
            this.gCol = (rgb >> 8 & 0xFF) / 255f;
            this.bCol = (rgb & 0xFF) / 255f;
            this.gravity = 0.035f;
            this.friction = 0.93f;
            this.hasPhysics = true;
            this.phase = random.nextFloat() * 6.28f;
            this.spin = (random.nextFloat() - 0.5f) * 0.5f;
            TextureAtlasSprite s = sprite("multimedia", "confetti");
            if (s != null) setSprite(s);
        }

        @Override
        public void tick() {
            super.tick();
            oRoll = roll;
            if (!onGround) {
                roll += spin;
                xd += Math.sin(age * 0.25 + phase) * 0.004; // ça virevolte en tombant
                zd += Math.cos(age * 0.21 + phase) * 0.004;
                if (yd < -0.06) yd = -0.06;                    // freiné par l'air
            }
            if (age > lifetime - 20) alpha = (lifetime - age) / 20f;
        }

        @Override
        protected int getLightColor(float pt) {
            return lift(super.getLightColor(pt), 12);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    // ---------------------------------------------------------------- étincelles (pyro froide)

    static final class Spark extends TextureSheetParticle {
        Spark(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            super(level, x, y, z);
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.06f + random.nextFloat() * 0.05f;
            this.lifetime = 18 + random.nextInt(16);
            this.rCol = 1f;
            this.gCol = 0.82f + random.nextFloat() * 0.18f;
            this.bCol = 0.45f + random.nextFloat() * 0.35f;
            this.gravity = 0.075f;
            this.friction = 0.97f;
            this.hasPhysics = true;
            TextureAtlasSprite s = sprite("minecraft", "spark_" + random.nextInt(8));
            if (s != null) setSprite(s);
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            alpha = 1f - t * t;
            quadSize *= 0.985f;
        }

        @Override
        protected int getLightColor(float pt) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    // ---------------------------------------------------------------- création

    public static void fog(Level level, double x, double y, double z, double vx, double vy, double vz,
                           float size, int life, float gray, float alpha, int minLight, float friction, float grow) {
        if (level instanceof ClientLevel cl) {
            Minecraft.getInstance().particleEngine.add(new Fog(cl, x, y, z, vx, vy, vz, size, life, gray, alpha, minLight, friction, grow));
        }
    }

    public static void confetti(Level level, double x, double y, double z, double vx, double vy, double vz, int rgb) {
        if (level instanceof ClientLevel cl) Minecraft.getInstance().particleEngine.add(new Confetti(cl, x, y, z, vx, vy, vz, rgb));
    }

    public static void spark(Level level, double x, double y, double z, double vx, double vy, double vz) {
        if (level instanceof ClientLevel cl) Minecraft.getInstance().particleEngine.add(new Spark(cl, x, y, z, vx, vy, vz));
    }

    private ClubParticles() {}
}
