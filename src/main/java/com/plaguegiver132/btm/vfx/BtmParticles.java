package com.plaguegiver132.btm.vfx;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The power VFX particles. EMBER, FLAME, SPARK and VOID_MOTE take a tint ({@link Vfx#tint}); their sprites are white, so
 * one type serves every power's colours. SHOCKWAVE is a flat expanding ground ring ({@link RingParticleOptions}).
 */
public final class BtmParticles {
    private BtmParticles() {}

    public static final DeferredRegister<ParticleType<?>> TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, BeyondTheMultiverse.MODID);

    /** A small glowing mote that drifts up, flickers and fades from white-hot to the tint. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> EMBER = TYPES.register("ember", BtmParticles::colored);
    /** A flame tongue that swells, rises and burns from white-yellow through the tint to dark. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> FLAME = TYPES.register("flame", BtmParticles::colored);
    /** A short, fast star-shaped spark that falls a little and bounces off blocks. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> SPARK = TYPES.register("spark", BtmParticles::colored);
    /** A spinning ring that closes into a dot; slow, no gravity. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> VOID_MOTE = TYPES.register("void_mote", BtmParticles::colored);
    public static final DeferredHolder<ParticleType<?>, ParticleType<RingParticleOptions>> SHOCKWAVE = TYPES.register("shockwave",
            () -> new ParticleType<RingParticleOptions>(true) {
                @Override
                public MapCodec<RingParticleOptions> codec() {
                    return RingParticleOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, RingParticleOptions> streamCodec() {
                    return RingParticleOptions.STREAM_CODEC;
                }
            });

    // overrideLimiter true: big effects still show with the "decreased" particle setting.
    private static ParticleType<ColorParticleOption> colored() {
        return new ParticleType<ColorParticleOption>(true) {
            @Override
            public MapCodec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                return ColorParticleOption.streamCodec(this);
            }
        };
    }
}
