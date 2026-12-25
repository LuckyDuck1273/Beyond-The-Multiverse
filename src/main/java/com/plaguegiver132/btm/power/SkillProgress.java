package com.plaguegiver132.btm.power;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;

/**
 * A player's progress in one power's skill tree: owned nodes in purchase order, those given free by command (never
 * refunded), XP levels paid per node, mastery XP, points given by command, and use/kill counts per ability type.
 * Immutable. Skill points are never stored; {@link SkillService} recalculates them.
 */
public record SkillProgress(List<String> nodes, Set<String> free, Map<String, Integer> spentLevels, long masteryXp, int bonusPoints,
                            Map<ResourceLocation, Integer> uses, Map<ResourceLocation, Integer> kills) {
    public static final int MAX_BONUS = 1_000_000;
    public static final SkillProgress EMPTY = new SkillProgress(List.of(), Set.of(), Map.of(), 0, 0, Map.of(), Map.of());

    public static final Codec<SkillProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().lenientOptionalFieldOf("nodes", List.of()).forGetter(SkillProgress::nodes),
            Codec.STRING.listOf().<Set<String>>xmap(Set::copyOf, List::copyOf).lenientOptionalFieldOf("free", Set.of()).forGetter(SkillProgress::free),
            Codec.unboundedMap(Codec.STRING, Codec.INT).lenientOptionalFieldOf("spent_levels", Map.of()).forGetter(SkillProgress::spentLevels),
            Codec.LONG.lenientOptionalFieldOf("mastery_xp", 0L).forGetter(SkillProgress::masteryXp),
            Codec.INT.lenientOptionalFieldOf("bonus_points", 0).forGetter(SkillProgress::bonusPoints),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).lenientOptionalFieldOf("uses", Map.of()).forGetter(SkillProgress::uses),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).lenientOptionalFieldOf("kills", Map.of()).forGetter(SkillProgress::kills)
    ).apply(i, SkillProgress::new));

    public SkillProgress {
        bonusPoints = Math.clamp(bonusPoints, -MAX_BONUS, MAX_BONUS); // keeps earned points far from int overflow
        nodes = List.copyOf(nodes);
        free = Set.copyOf(free);
        spentLevels = Map.copyOf(spentLevels);
        uses = Map.copyOf(uses);
        kills = Map.copyOf(kills);
    }
}
