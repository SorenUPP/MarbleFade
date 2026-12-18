package com.example.marblefadegolem.rodovia.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;

/** Anastasia's blood in the air and on the ground. Drawn from tools/rodovia/make_blood_particles.py. */
public class BloodParticles {
    /** Turns a quad to lie on the ground, face up. */
    private static final Quaternionf FLAT = new Quaternionf().rotationX(-Mth.HALF_PI);

    public static ParticleProvider<SimpleParticleType> splash(SpriteSet sprites) {
        return (type, level, x, y, z, size, unused, alsoUnused) -> new Burst(level, x, y, z, size, sprites, false);
    }

    public static ParticleProvider<SimpleParticleType> ring(SpriteSet sprites) {
        return (type, level, x, y, z, radius, unused, alsoUnused) -> new Burst(level, x, y, z, radius, sprites, true);
    }

    public static ParticleProvider<SimpleParticleType> drop(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new Drop(level, x, y, z, dx, dy, dz, sprites);
    }

    /** A splash facing whoever looks, or a shock lying on the ground: a few frames, then gone. */
    private static final class Burst extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final boolean flat;

        private Burst(ClientLevel level, double x, double y, double z, double size, SpriteSet sprites, boolean flat) {
            super(level, x, y, z);
            this.sprites = sprites;
            this.flat = flat;
            this.hasPhysics = false;
            // Half the width of the quad. The ring's art stops a little short of its edge
            this.quadSize = (float) size * (flat ? 1.1F : 0.5F);
            this.lifetime = flat ? 14 : 9 + this.random.nextInt(4);
            if (!flat) {
                this.roll = this.oRoll = this.random.nextFloat() * Mth.TWO_PI;
            }
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;
            if (this.age++ >= this.lifetime) {
                this.remove();
                return;
            }
            this.setSpriteFromAge(this.sprites);
            this.alpha = Math.min(1.0F, 2.5F * (1.0F - (float) this.age / this.lifetime));
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partialTick) {
            if (this.flat) {
                this.renderRotatedQuad(buffer, camera, FLAT, partialTick);
            } else {
                super.render(buffer, camera, partialTick);
            }
        }

        @Override
        public AABB getRenderBoundingBox(float partialTick) {
            return this.getBoundingBox().inflate(this.quadSize);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** A drop that falls, and lies as a splat where it lands until it soaks away. */
    private static final class Drop extends TextureSheetParticle {
        private static final int LIES = 50;
        private final SpriteSet sprites;
        private boolean landed;

        private Drop(ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
                     SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            this.xd = dx;
            this.yd = dy;
            this.zd = dz;
            this.gravity = 1.6F;
            this.friction = 0.96F;
            this.quadSize = 0.07F + this.random.nextFloat() * 0.11F;
            this.lifetime = 120;
            this.setSprite(sprites.get(0, 1));
        }

        @Override
        public void tick() {
            if (this.landed) {
                if (this.age++ >= this.lifetime) {
                    this.remove();
                }
                this.alpha = Math.min(1.0F, (this.lifetime - this.age) / 15.0F);
                return;
            }
            super.tick();
            if (this.onGround && this.isAlive()) {
                this.landed = true;
                this.setSprite(this.sprites.get(1, 1));
                this.quadSize *= 2.4F;
                this.age = 0;
                this.lifetime = LIES + this.random.nextInt(30);
                // Each a hair higher or lower, so that overlapping ones do not flicker
                this.y += 0.01 + this.random.nextFloat() * 0.02;
                this.xo = this.x;
                this.yo = this.y;
                this.zo = this.z;
            }
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partialTick) {
            if (this.landed) {
                this.renderRotatedQuad(buffer, camera, FLAT, partialTick);
            } else {
                super.render(buffer, camera, partialTick);
            }
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
