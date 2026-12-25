package com.plaguegiver132.btm.universe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Who owns which dimension. Pure logic (no server) so it can be unit tested.
 * A dimension belongs to exactly one universe; dimensions nobody claims go to {@link BtmRegistries#BASE}.
 */
public final class UniverseIndex {
    /** {@code universe}: the one whose file has the mistake. */
    public record Problem(boolean error, ResourceKey<Universe> universe, String message) {}

    // "Sorts first" means namespace:path string order (ResourceLocation's own compareTo puts the path first).
    private static final Comparator<ResourceKey<?>> BY_ID = Comparator.comparing(k -> k.location().toString());

    private final List<ResourceKey<Universe>> universes;
    private final Map<ResourceKey<Universe>, List<ResourceKey<Level>>> dimensions = new HashMap<>();
    private final Map<ResourceKey<Level>, ResourceKey<Universe>> owners = new HashMap<>();
    private final List<Problem> problems = new ArrayList<>();

    public UniverseIndex(Map<ResourceKey<Universe>, Universe> all, Set<ResourceKey<Level>> existing) {
        // Claims are processed in id order so the universe whose id sorts first wins a duplicate.
        List<ResourceKey<Universe>> byId = all.keySet().stream().sorted(BY_ID).toList();
        for (ResourceKey<Universe> id : byId) {
            List<ResourceKey<Level>> owned = new ArrayList<>();
            for (ResourceKey<Level> dim : all.get(id).dimensions()) {
                ResourceKey<Universe> owner = owners.get(dim);
                if (!existing.contains(dim)) {
                    problems.add(new Problem(false, id, "Universe " + id.location() + " lists dimension " + dim.location()
                            + ", which does not exist on this server; skipped"));
                } else if (owner == null) {
                    owners.put(dim, id);
                    owned.add(dim);
                } else if (!owner.equals(id)) {
                    problems.add(new Problem(true, id, "Dimension " + dim.location() + " is claimed by universes " + owner.location()
                            + " and " + id.location() + "; " + owner.location() + " keeps it"));
                }
            }
            dimensions.put(id, owned);
        }

        List<ResourceKey<Level>> unclaimed = existing.stream().filter(d -> !owners.containsKey(d))
                .sorted(BY_ID).toList();
        if (all.containsKey(BtmRegistries.BASE)) {
            unclaimed.forEach(d -> owners.put(d, BtmRegistries.BASE));
            dimensions.get(BtmRegistries.BASE).addAll(unclaimed);
        } else {
            problems.add(new Problem(false, BtmRegistries.BASE, "Universe " + BtmRegistries.BASE.location() + " is missing" + (unclaimed.isEmpty() ? ""
                    : ", so these unclaimed dimensions belong to no universe: " + unclaimed.stream().map(ResourceKey::location).toList())));
        }
        dimensions.replaceAll((id, dims) -> List.copyOf(dims));

        universes = byId.stream().sorted(Comparator.comparing((ResourceKey<Universe> id) -> all.get(id).number())
                .thenComparing(BY_ID)).toList();
    }

    /** Universe ids sorted by number, then id. */
    public List<ResourceKey<Universe>> universes() {
        return universes;
    }

    /** The dimensions a universe owns, in the order it lists them (base: then unclaimed dimensions by id). */
    public List<ResourceKey<Level>> dimensions(ResourceKey<Universe> universe) {
        return dimensions.getOrDefault(universe, List.of());
    }

    public Optional<ResourceKey<Universe>> owner(ResourceKey<Level> dim) {
        return Optional.ofNullable(owners.get(dim));
    }

    public List<Problem> problems() {
        return List.copyOf(problems);
    }
}
