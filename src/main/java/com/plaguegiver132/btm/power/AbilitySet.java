package com.plaguegiver132.btm.power;

import java.util.List;
import java.util.Optional;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** One list of 1 to {@link #MAX_ABILITIES} abilities in a power, filling the ability slots in order; {@code icons} holds each one's optional "icon". */
public record AbilitySet(Optional<String> name, List<Ability> abilities, List<Optional<ResourceLocation>> icons) {
    public static final int MAX_ABILITIES = 5;

    /** {@code {"type": ..., "icon": optional texture, ...settings}}: the icon is read from the same object as the ability. */
    private static final Codec<Pair<Ability, Optional<ResourceLocation>>> ENTRY =
            Codec.pair(Ability.CODEC, ResourceLocation.CODEC.optionalFieldOf("icon").codec());

    /** The JSON {@code abilities} list, as one unnamed set. */
    static final Codec<AbilitySet> ABILITIES = ENTRY.listOf().validate(list -> list.isEmpty()
            ? DataResult.error(() -> "power has no abilities")
            : list.size() > MAX_ABILITIES ? DataResult.error(() -> "an ability set has at most " + MAX_ABILITIES + " abilities, got " + list.size())
            : DataResult.success(list)).xmap(list -> of(Optional.empty(), list), AbilitySet::entries);

    public static final Codec<AbilitySet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name").forGetter(AbilitySet::name),
            ABILITIES.fieldOf("abilities").forGetter(s -> s)
    ).apply(i, (name, set) -> new AbilitySet(name, set.abilities(), set.icons())));

    public AbilitySet {
        abilities = List.copyOf(abilities);
        icons = List.copyOf(icons);
    }

    private static AbilitySet of(Optional<String> name, List<Pair<Ability, Optional<ResourceLocation>>> entries) {
        return new AbilitySet(name, entries.stream().map(Pair::getFirst).toList(), entries.stream().map(Pair::getSecond).toList());
    }

    private List<Pair<Ability, Optional<ResourceLocation>>> entries() {
        return java.util.stream.IntStream.range(0, abilities.size()).mapToObj(i -> Pair.of(abilities.get(i), icons.get(i))).toList();
    }

    public Optional<Component> displayName() {
        return name.map(Component::translatable);
    }

    /** The "icon" given in JSON, else {@code <type ns>:textures/ability/<type path>.png} (the client falls back to the power's icon if that is missing). */
    public ResourceLocation icon(int index) {
        return icons.get(index).orElseGet(() -> {
            ResourceLocation type = BtmAbilities.REGISTRY.getKey(abilities.get(index).type());
            return type.withPath(p -> "textures/ability/" + p + ".png");
        });
    }
}
