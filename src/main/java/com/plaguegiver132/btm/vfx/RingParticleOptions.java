package com.plaguegiver132.btm.vfx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** A flat ground ring that grows from nothing to {@code radius} blocks over {@code lifetime} ticks; {@code color} is 0xRRGGBB. */
public record RingParticleOptions(int color, float radius, int lifetime) implements ParticleOptions {
    public static final MapCodec<RingParticleOptions> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("color").forGetter(RingParticleOptions::color),
            Codec.floatRange(0.1f, 64f).fieldOf("radius").forGetter(RingParticleOptions::radius),
            Codec.intRange(1, 200).fieldOf("lifetime").forGetter(RingParticleOptions::lifetime)
    ).apply(i, RingParticleOptions::new));
    public static final StreamCodec<ByteBuf, RingParticleOptions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, RingParticleOptions::color,
            ByteBufCodecs.FLOAT, RingParticleOptions::radius,
            ByteBufCodecs.VAR_INT, RingParticleOptions::lifetime,
            RingParticleOptions::new);

    @Override
    public ParticleType<?> getType() {
        return BtmParticles.SHOCKWAVE.get();
    }
}
