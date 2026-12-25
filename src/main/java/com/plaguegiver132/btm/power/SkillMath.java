package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Mastery XP curve and skill point bookkeeping; pure. */
public final class SkillMath {
    private SkillMath() {}

    /** XP to go from {@code level} to the next one. */
    public static long xpToNext(SkillTree.Mastery m, int level) {
        return Math.round(m.baseXp() * Math.pow(m.growth(), level));
    }

    /** Total XP from level 0 to {@code level}, saturating at {@link Long#MAX_VALUE}. */
    public static long xpForLevel(SkillTree.Mastery m, int level) {
        long total = 0;
        for (int l = 0; l < level; l++) {
            long next = xpToNext(m, l);
            if (next >= Long.MAX_VALUE - total) return Long.MAX_VALUE;
            total += next;
        }
        return total;
    }

    /** The mastery level this much XP reaches, at most {@code maxLevel}. */
    public static int level(SkillTree.Mastery m, long xp) {
        int level = 0;
        while (level < m.maxLevel() && xp >= xpToNext(m, level)) xp -= xpToNext(m, level++);
        return level;
    }

    /** Current cost of the owned nodes; free nodes and ids not in the tree cost nothing. */
    public static int cost(SkillTree tree, List<String> nodes, Set<String> free) {
        return nodes.stream().filter(id -> !free.contains(id))
                .mapToInt(id -> tree.node(id).map(SkillTree.Node::cost).orElse(0)).sum();
    }

    /**
     * The owned nodes still held: ids not in the tree are dropped, then until nothing changes, non-free nodes whose
     * requires are not all held are dropped and (skill points trees only) the newest non-free node goes while the
     * nodes cost more than {@code earned}.
     */
    public static List<String> reconcile(SkillTree tree, List<String> nodes, Set<String> free, int earned) {
        List<String> kept = new ArrayList<>(nodes.stream().filter(id -> tree.node(id).isPresent()).distinct().toList());
        int budget = Math.max(earned, 0);
        boolean changed = true;
        while (changed) {
            Set<String> held = new HashSet<>(kept);
            changed = kept.removeIf(id -> !free.contains(id) && !held.containsAll(tree.node(id).orElseThrow().requires()));
            while (tree.currency() == SkillTree.Currency.SKILL_POINTS && budget < cost(tree, kept, free)) {
                int newest = kept.size() - 1;
                while (free.contains(kept.get(newest))) newest--; // cost > 0 means a non-free node is left
                kept.remove(newest);
                changed = true;
            }
        }
        return List.copyOf(kept);
    }
}
