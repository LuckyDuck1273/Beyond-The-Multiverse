package com.plaguegiver132.btm.power;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

/**
 * A player's unlocked power ids, equipped power slots (an empty slot is {@code Optional.empty()}), the selected slot,
 * and each slot's selected ability set. Immutable; {@link PowerService#get} normalises it.
 */
public record PlayerPowers(Set<ResourceLocation> unlocked, List<Optional<ResourceLocation>> slots, int selected, List<Integer> sets) {
    public static final PlayerPowers EMPTY = new PlayerPowers(Set.of(), List.of());

    public static final Codec<PlayerPowers> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().<Set<ResourceLocation>>xmap(Set::copyOf, List::copyOf).fieldOf("unlocked").forGetter(PlayerPowers::unlocked),
            ExtraCodecs.optionalEmptyMap(ResourceLocation.CODEC).listOf().lenientOptionalFieldOf("slots", List.of()).forGetter(PlayerPowers::slots),
            Codec.INT.lenientOptionalFieldOf("selected", 0).forGetter(PlayerPowers::selected),
            Codec.INT.listOf().lenientOptionalFieldOf("sets", List.of()).forGetter(PlayerPowers::sets)
    ).apply(i, PlayerPowers::new));

    public PlayerPowers(Set<ResourceLocation> unlocked, List<Optional<ResourceLocation>> slots) {
        this(unlocked, slots, 0, List.of());
    }

    public PlayerPowers {
        unlocked = Set.copyOf(unlocked);
        slots = List.copyOf(slots);
        sets = List.copyOf(sets);
    }

    /** The selected slot's power, if any. */
    public Optional<ResourceLocation> selectedPower() {
        return selected >= 0 && selected < slots.size() ? slots.get(selected) : Optional.empty();
    }

    /** The selected set of the selected slot (0 if unknown). */
    public int selectedSet() {
        return selected >= 0 && selected < sets.size() ? sets.get(selected) : 0;
    }
}
