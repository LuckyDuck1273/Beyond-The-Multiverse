package com.plaguegiver132.btm.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.util.Mth;

/**
 * The tinted power particles: fullbright, additive (they glow and brighten what is behind them), animated through their
 * sprite frames over their life. The sprites are white; the colour goes from white-hot through the tint to a dark tint.
 */
public class GlowParticle extends TextureSheetParticle {
    /** Additive blending, no depth write: overlapping glows add up into a bright core. */
    public static final ParticleRenderType ADDITIVE = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            return tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public String toString() {
            return "btm:additive";
        }
    };

    public enum Style { EMBER, FLAME, SPARK, VOID_MOTE }

    private final SpriteSet sprites;
    private final Style style;
    private final float tr, tg, tb, baseSize;
    private final float spin;

    protected GlowParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, Style style, ColorParticleOption tint) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.style = style;
        tr = tint.getRed();
        tg = tint.getGreen();
        tb = tint.getBlue();
        xd = dx;
        yd = dy;
        zd = dz;
        hasPhysics = false;
        switch (style) {
            case EMBER -> { lifetime = 18 + random.nextInt(22); gravity = -0.012f; friction = 0.95f; quadSize = 0.07f + random.nextFloat() * 0.06f; }
            case FLAME -> { lifetime = 9 + random.nextInt(8); gravity = -0.03f; friction = 0.9f; quadSize = 0.22f + random.nextFloat() * 0.18f; }
            case SPARK -> { lifetime = 5 + random.nextInt(6); gravity = 0.35f; friction = 0.86f; quadSize = 0.06f + random.nextFloat() * 0.06f; hasPhysics = true; }
            case VOID_MOTE -> { lifetime = 20 + random.nextInt(14); gravity = 0; friction = 0.9f; quadSize = 0.1f + random.nextFloat() * 0.08f; }
        }
        baseSize = quadSize;
        spin = (random.nextFloat() - 0.5f) * (style == Style.VOID_MOTE ? 0.4f : 0.15f);
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        setSpriteFromAge(sprites);
        colour(0);
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) return;
        setSpriteFromAge(sprites);
        float t = age / (float) lifetime;
        oRoll = roll;
        roll += spin;
        colour(t);
        switch (style) {
            case EMBER -> { quadSize = baseSize * (1 - 0.5f * t); xd += (random.nextFloat() - 0.5f) * 0.006f; zd += (random.nextFloat() - 0.5f) * 0.006f; }
            case FLAME -> quadSize = baseSize * (t < 0.3f ? 0.7f + t : 1 + 0.3f * (t - 0.3f));
            case SPARK -> quadSize = baseSize * (1 - 0.6f * t);
            case VOID_MOTE -> quadSize = baseSize * (t < 0.2f ? t * 5 : 1);
        }
    }

    /** White-hot at birth, the tint by mid-life, darker at the end; alpha fades in the last part (embers flicker). */
    private void colour(float t) {
        float hot = switch (style) {
            case EMBER, FLAME -> Math.max(0, 1 - t * 3f);
            case SPARK -> Math.max(0, 1 - t * 2f);
            case VOID_MOTE -> 0;
        };
        float dark = Math.max(0, t - 0.6f) * (style == Style.FLAME ? 1.2f : 0.6f);
        setColor(Mth.lerp(hot, tr, 1) * (1 - dark), Mth.lerp(hot * 0.85f, tg, 1) * (1 - dark), Mth.lerp(hot * 0.6f, tb, 1) * (1 - dark));
        float a = t > 0.6f ? 1 - (t - 0.6f) / 0.4f : 1;
        if (style == Style.EMBER) a *= 0.75f + 0.25f * Mth.sin(age * 1.7f + baseSize * 90);
        setAlpha(Mth.clamp(a, 0, 1));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ADDITIVE;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    public record Provider(SpriteSet sprites, Style style) implements ParticleProvider<ColorParticleOption> {
        @Override
        public Particle createParticle(ColorParticleOption tint, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new GlowParticle(level, x, y, z, dx, dy, dz, sprites, style, tint);
        }
    }
}
