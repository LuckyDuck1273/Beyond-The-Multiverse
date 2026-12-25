package com.plaguegiver132.btm.universe;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** A universe from data/&lt;ns&gt;/btm/universe/&lt;name&gt;.json. {@code number} is only a label; duplicates are allowed. */
public record Universe(String number, String name, List<ResourceKey<Level>> dimensions, List<ResourceLocation> powers) {
    public static final Codec<Universe> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("number").forGetter(Universe::number),
            Codec.STRING.fieldOf("name").forGetter(Universe::name),
            ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(Universe::dimensions),
            ResourceLocation.CODEC.listOf().optionalFieldOf("powers", List.of()).forGetter(Universe::powers)
    ).apply(i, Universe::new));
}
