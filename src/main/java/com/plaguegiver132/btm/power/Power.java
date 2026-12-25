package com.plaguegiver132.btm.power;

import java.util.List;
import java.util.Optional;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A power from data/&lt;ns&gt;/btm/power/&lt;name&gt;.json: unlocked by the {@code unlock} advancement if it has one, a Power Core, its
 * {@link Quest} or a command. {@code hint} is the translation key of the codex's "How to unlock" line. Its abilities come in one or more sets ({@code "ability_sets"}, or the short form {@code "abilities"} for a single unnamed set).
 */
public record Power(String name, Optional<String> description, ResourceLocation icon, Optional<ResourceLocation> unlock,
                    Optional<String> hint, List<AbilitySet> sets) {
    public static final ResourceLocation DEFAULT_ICON = ResourceLocation.fromNamespaceAndPath("btm", "textures/power/default.png");

    private static final MapCodec<List<AbilitySet>> SETS = Codec.mapPair(
            AbilitySet.ABILITIES.optionalFieldOf("abilities"),
            AbilitySet.CODEC.listOf().validate(list -> list.isEmpty() ? DataResult.error(() -> "power has no ability sets") : DataResult.success(list))
                    .optionalFieldOf("ability_sets")
    ).flatXmap(p -> p.getFirst().isPresent() == p.getSecond().isPresent()
                    ? DataResult.error(() -> "power needs exactly one of \"abilities\" or \"ability_sets\"")
                    : DataResult.success(p.getSecond().orElseGet(() -> List.of(p.getFirst().get()))),
            sets -> DataResult.success(Pair.of(Optional.empty(), Optional.of(sets))));

    public static final Codec<Power> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Power::name),
            Codec.STRING.optionalFieldOf("description").forGetter(Power::description),
            ResourceLocation.CODEC.optionalFieldOf("icon", DEFAULT_ICON).forGetter(Power::icon),
            ResourceLocation.CODEC.optionalFieldOf("unlock").forGetter(Power::unlock),
            Codec.STRING.optionalFieldOf("hint").forGetter(Power::hint),
            SETS.forGetter(Power::sets)
    ).apply(i, Power::new));

    public Power {
        sets = List.copyOf(sets);
    }

    /** Every ability of every set. */
    public List<Ability> allAbilities() {
        return sets.stream().flatMap(s -> s.abilities().stream()).toList();
    }

    public Component displayName() {
        return Component.translatable(name);
    }

    public Optional<Component> displayDescription() {
        return description.map(Component::translatable);
    }
}
