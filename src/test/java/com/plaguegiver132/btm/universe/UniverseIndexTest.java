package com.plaguegiver132.btm.universe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

class UniverseIndexTest {
    private static final ResourceKey<Level> OVERWORLD = dim("minecraft:overworld");
    private static final ResourceKey<Level> NETHER = dim("minecraft:the_nether");
    private static final ResourceKey<Level> END = dim("minecraft:the_end");
    private static final ResourceKey<Level> EMBER_PRIME = dim("btm:ember_prime");
    private static final ResourceKey<Level> ASH_MOON = dim("btm:ash_moon");

    private static ResourceKey<Level> dim(String id) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(id));
    }

    private static ResourceKey<Universe> uni(String id) {
        return ResourceKey.create(BtmRegistries.UNIVERSE, ResourceLocation.parse(id));
    }

    @SafeVarargs
    private static Universe universe(String number, ResourceKey<Level>... dims) {
        return new Universe(number, "universe.test", List.of(dims), List.of());
    }

    @Test
    void ordersByNumberThenId() {
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(uni("zeta:a"), universe("002"));
        all.put(uni("alpha:b"), universe("002"));
        all.put(uni("mid:c"), universe("001"));
        all.put(BtmRegistries.BASE, universe("001"));

        UniverseIndex index = new UniverseIndex(all, Set.of());

        // Ids compare as namespace:path strings, so alpha:b sorts before zeta:a despite its later path.
        assertEquals(List.of(BtmRegistries.BASE, uni("mid:c"), uni("alpha:b"), uni("zeta:a")), index.universes());
    }

    @Test
    void duplicateClaimWinnerUsesFullIdStringOrder() {
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(uni("zzz:aaa"), universe("002", EMBER_PRIME));
        all.put(uni("btm:zzz"), universe("003", EMBER_PRIME));
        all.put(BtmRegistries.BASE, universe("001"));

        UniverseIndex index = new UniverseIndex(all, Set.of(EMBER_PRIME));

        assertEquals(Optional.of(uni("btm:zzz")), index.owner(EMBER_PRIME));
        assertEquals(1, index.problems().size());
    }

    @Test
    void duplicateClaimGoesToFirstIdWithOneError() {
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(uni("b:second"), universe("003", EMBER_PRIME));
        all.put(uni("a:first"), universe("004", EMBER_PRIME, ASH_MOON));
        all.put(BtmRegistries.BASE, universe("001"));

        UniverseIndex index = new UniverseIndex(all, Set.of(EMBER_PRIME, ASH_MOON));

        assertEquals(Optional.of(uni("a:first")), index.owner(EMBER_PRIME));
        assertEquals(List.of(EMBER_PRIME, ASH_MOON), index.dimensions(uni("a:first")));
        assertEquals(List.of(), index.dimensions(uni("b:second")));
        assertEquals(1, index.problems().size());
        UniverseIndex.Problem problem = index.problems().get(0);
        assertTrue(problem.error());
        assertTrue(problem.message().contains("a:first"), problem.message());
        assertTrue(problem.message().contains("b:second"), problem.message());
        assertTrue(problem.message().contains("btm:ember_prime"), problem.message());
    }

    @Test
    void missingDimensionIsSkippedWithWarning() {
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(uni("btm:ember"), universe("002", EMBER_PRIME, ASH_MOON));
        all.put(BtmRegistries.BASE, universe("001"));

        UniverseIndex index = new UniverseIndex(all, Set.of(EMBER_PRIME));

        assertEquals(List.of(EMBER_PRIME), index.dimensions(uni("btm:ember")));
        assertEquals(Optional.empty(), index.owner(ASH_MOON));
        assertEquals(1, index.problems().size());
        UniverseIndex.Problem problem = index.problems().get(0);
        assertFalse(problem.error());
        assertTrue(problem.message().contains("btm:ember"), problem.message());
        assertTrue(problem.message().contains("btm:ash_moon"), problem.message());
    }

    @Test
    void unclaimedDimensionsAreAppendedToBaseSortedById() {
        // Path order would put zmod:place first; full id string order puts amod:zone first.
        ResourceKey<Level> zMod = dim("zmod:place");
        ResourceKey<Level> aMod = dim("amod:zone");
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(BtmRegistries.BASE, universe("001", OVERWORLD, NETHER, END));

        UniverseIndex index = new UniverseIndex(all, Set.of(OVERWORLD, NETHER, END, zMod, aMod));

        assertEquals(List.of(OVERWORLD, NETHER, END, aMod, zMod), index.dimensions(BtmRegistries.BASE));
        assertEquals(Optional.of(BtmRegistries.BASE), index.owner(zMod));
        assertEquals(List.of(), index.problems());
    }

    @Test
    void withoutBaseUnclaimedDimensionsStayUnassignedWithWarning() {
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(uni("btm:ember"), universe("002", EMBER_PRIME));

        UniverseIndex index = new UniverseIndex(all, Set.of(OVERWORLD, EMBER_PRIME));

        assertEquals(Optional.empty(), index.owner(OVERWORLD));
        assertEquals(Optional.of(uni("btm:ember")), index.owner(EMBER_PRIME));
        assertEquals(1, index.problems().size());
        UniverseIndex.Problem problem = index.problems().get(0);
        assertFalse(problem.error());
        assertTrue(problem.message().contains("btm:base"), problem.message());
        assertTrue(problem.message().contains("minecraft:overworld"), problem.message());
    }

    @Test
    void withoutBaseAndNothingUnclaimedTheWarningHasNoList() {
        Map<ResourceKey<Universe>, Universe> all = new HashMap<>();
        all.put(uni("btm:ember"), universe("002", EMBER_PRIME));

        UniverseIndex index = new UniverseIndex(all, Set.of(EMBER_PRIME));

        assertEquals(List.of(new UniverseIndex.Problem(false, BtmRegistries.BASE, "Universe btm:base is missing")), index.problems());
    }
}
