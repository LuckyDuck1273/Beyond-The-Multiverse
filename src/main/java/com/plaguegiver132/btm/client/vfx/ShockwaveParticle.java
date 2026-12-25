package com.plaguegiver132.btm.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plaguegiver132.btm.vfx.RingParticleOptions;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A flat ring lying on the ground that grows (fast, then easing out) to its radius and fades, drawn additive. */
public class ShockwaveParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float radius;

    protected ShockwaveParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, RingParticleOptions options) {
        super(level, x, y, z);
        this.sprites = sprites;
        radius = options.radius();
        lifetime = options.lifetime();
        gravity = 0;
        hasPhysics = false;
        setColor(((options.color() >> 16) & 255) / 255f, ((options.color() >> 8) & 255) / 255f, (options.color() & 255) / 255f);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) setSpriteFromAge(sprites);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float t = Mth.clamp((age + partialTick) / lifetime, 0, 1);
        float r = radius * (1 - (1 - t) * (1 - t) * (1 - t)) + 0.2f; // ease-out cubic
        float a = alpha * (t < 0.7f ? 1 : 1 - (t - 0.7f) / 0.3f);
        Vec3 cam = camera.getPosition();
        float x = (float) (Mth.lerp(partialTick, xo, this.x) - cam.x);
        float y = (float) (Mth.lerp(partialTick, yo, this.y) - cam.y);
        float z = (float) (Mth.lerp(partialTick, zo, this.z) - cam.z);
        float u0 = getU0(), u1 = getU1(), v0 = getV0(), v1 = getV1();
        int light = LightTexture.FULL_BRIGHT;
        // Both windings, so it shows from below as well (particles are drawn with culling on).
        vertex(buffer, x - r, y, z - r, u0, v0, a, light);
        vertex(buffer, x - r, y, z + r, u0, v1, a, light);
        vertex(buffer, x + r, y, z + r, u1, v1, a, light);
        vertex(buffer, x + r, y, z - r, u1, v0, a, light);
        vertex(buffer, x + r, y, z - r, u1, v0, a, light);
        vertex(buffer, x + r, y, z + r, u1, v1, a, light);
        vertex(buffer, x - r, y, z + r, u0, v1, a, light);
        vertex(buffer, x - r, y, z - r, u0, v0, a, light);
    }

    private void vertex(VertexConsumer buffer, float x, float y, float z, float u, float v, float a, int light) {
        buffer.addVertex(x, y, z).setUv(u, v).setColor(rCol, gCol, bCol, a).setLight(light);
    }

    @Override
    public AABB getRenderBoundingBox(float partialTick) {
        return new AABB(x - radius, y - 0.5, z - radius, x + radius, y + 0.5, z + radius);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return GlowParticle.ADDITIVE;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<RingParticleOptions> {
        @Override
        public Particle createParticle(RingParticleOptions options, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new ShockwaveParticle(level, x, y, z, sprites, options);
        }
    }
}
