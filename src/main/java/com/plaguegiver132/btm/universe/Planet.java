package com.plaguegiver132.btm.universe;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Display and travel data for one dimension. The planet file's id is the dimension id it describes.
 * {@code hologram} is the texture of the planet's cube on the device; empty means the default one.
 */
public record Planet(Optional<String> name, Optional<String> description, float gravity, boolean breathable,
                     Optional<Landing> landing, Optional<ResourceLocation> lock, Optional<ResourceLocation> hologram) {

    /** {@code y} is the feet position; empty means search for ground at x/z. */
    public record Landing(int x, int z, Optional<Integer> y) {
        public static final Codec<Landing> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Landing::x),
                Codec.INT.fieldOf("z").forGetter(Landing::z),
                Codec.INT.optionalFieldOf("y").forGetter(Landing::y)
        ).apply(i, Landing::new));
    }

    private static final Codec<Float> GRAVITY = Codec.FLOAT.validate(g -> g > 0
            ? DataResult.success(g)
            : DataResult.error(() -> "gravity must be greater than 0, got " + g));

    public static final Codec<Planet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name").forGetter(Planet::name),
            Codec.STRING.optionalFieldOf("description").forGetter(Planet::description),
            GRAVITY.optionalFieldOf("gravity", 1.0f).forGetter(Planet::gravity),
            Codec.BOOL.optionalFieldOf("breathable", true).forGetter(Planet::breathable),
            Landing.CODEC.optionalFieldOf("landing").forGetter(Planet::landing),
            ResourceLocation.CODEC.optionalFieldOf("lock").forGetter(Planet::lock),
            ResourceLocation.CODEC.optionalFieldOf("hologram").forGetter(Planet::hologram)
    ).apply(i, Planet::new));

    /** Used for a dimension that has no planet file. */
    public static final Planet DEFAULT = new Planet(Optional.empty(), Optional.empty(), 1.0f, true, Optional.empty(), Optional.empty(), Optional.empty());

    public Component displayName(ResourceKey<Level> dim) {
        ResourceLocation id = dim.location();
        return Component.translatableWithFallback(name.orElse("dimension." + id.getNamespace() + "." + id.getPath()), id.toString());
    }

    public Optional<Component> displayDescription() {
        return description.map(Component::translatable);
    }
}
