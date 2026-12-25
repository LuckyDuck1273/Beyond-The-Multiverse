package com.plaguegiver132.btm.power;

import java.util.List;
import java.util.Set;

/**
 * A power as one player has it: the power file with their bought upgrades applied, the abilities their unbought
 * unlock nodes still lock, and their bought passive nodes in node order.
 */
public record EffectivePower(Power power, Set<AbilityRef> locked, List<NodePassive> passives) {
    public record AbilityRef(int set, int ability) {}

    public record NodePassive(String node, Ability ability) {}

    public EffectivePower {
        locked = Set.copyOf(locked);
        passives = List.copyOf(passives);
    }

    /** The power file as it is: nothing upgraded, locked or added. */
    public static EffectivePower of(Power power) {
        return new EffectivePower(power, Set.of(), List.of());
    }

    public boolean locked(int set, int ability) {
        return locked.contains(new AbilityRef(set, ability));
    }
}
