package com.plaguegiver132.btm.power;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

class SkillMathTest {
    private static final SkillTree.Mastery SMALL = mastery(3, 10, 2f);

    private static SkillTree.Mastery mastery(int maxLevel, int baseXp, float growth) {
        return new SkillTree.Mastery(maxLevel, baseXp, growth, SkillTree.Xp.DEFAULT, Optional.empty());
    }

    private static SkillTree.Node node(String id, int cost, String... requires) {
        return new SkillTree.Node(id, Optional.empty(), Optional.empty(), Optional.empty(), 0, 0, List.of(requires), cost,
                Optional.empty(), 0, new SkillTree.Unlock(0, 0));
    }

    private static SkillTree tree(SkillTree.Currency currency, SkillTree.Node... nodes) {
        return new SkillTree(currency, Optional.empty(), List.of(), List.of(nodes));
    }

    /** a(1), b(2, requires a), c(2, requires b), d(1). */
    private static SkillTree abcd(SkillTree.Currency currency) {
        return tree(currency, node("a", 1), node("b", 2, "a"), node("c", 2, "b"), node("d", 1));
    }

    @Test
    void xpCurve() {
        assertEquals(10, SkillMath.xpToNext(SMALL, 0));
        assertEquals(20, SkillMath.xpToNext(SMALL, 1));
        assertEquals(40, SkillMath.xpToNext(SMALL, 2));
        assertEquals(70, SkillMath.xpForLevel(SMALL, 3));
        assertEquals(63, SkillMath.xpToNext(mastery(20, 50, 1.25f), 1));
        assertEquals(Long.MAX_VALUE, SkillMath.xpForLevel(mastery(100, 100000, 3f), 100));
    }

    @Test
    void levelFromXp() {
        long[] xp = {9, 10, 29, 30, 70, 10_000};
        int[] levels = {0, 1, 1, 2, 3, 3};
        for (int i = 0; i < xp.length; i++) assertEquals(levels[i], SkillMath.level(SMALL, xp[i]), "xp " + xp[i]);
    }

    @Test
    void reconcileRefundsNewestAndDependents() {
        SkillTree tree = abcd(SkillTree.Currency.SKILL_POINTS);
        assertEquals(List.of("a", "b", "d", "c"), SkillMath.reconcile(tree, List.of("a", "b", "d", "c"), Set.of(), 6));
        assertEquals(List.of("a", "b", "d"), SkillMath.reconcile(tree, List.of("a", "b", "d", "c"), Set.of(), 4));
        assertEquals(List.of("a"), SkillMath.reconcile(tree, List.of("a", "b", "d", "c"), Set.of(), 2));
        assertEquals(6, SkillMath.cost(tree, List.of("a", "b", "d", "c"), Set.of()));
        assertEquals(4, SkillMath.cost(tree, List.of("a", "b", "d", "c"), Set.of("c")));
    }

    @Test
    void reconcileDropsUnmetRequires() {
        SkillTree tree = tree(SkillTree.Currency.SKILL_POINTS, node("a", 1), node("b", 2, "a", "e"), node("e", 1));
        assertEquals(List.of("a"), SkillMath.reconcile(tree, List.of("a", "b"), Set.of(), 10));
    }

    @Test
    void reconcileKeepsFreeNodes() {
        assertEquals(List.of("c"), SkillMath.reconcile(abcd(SkillTree.Currency.SKILL_POINTS), List.of("c"), Set.of("c"), 0));
    }

    @Test
    void reconcileDropsUnknownIds() {
        assertEquals(List.of("a"), SkillMath.reconcile(abcd(SkillTree.Currency.SKILL_POINTS), List.of("ghost", "a"), Set.of(), 10));
    }

    @Test
    void xpLevelsTreeIgnoresEarned() {
        assertEquals(List.of("a", "b", "d", "c"), SkillMath.reconcile(abcd(SkillTree.Currency.XP_LEVELS), List.of("a", "b", "d", "c"), Set.of(), 0));
    }
}
