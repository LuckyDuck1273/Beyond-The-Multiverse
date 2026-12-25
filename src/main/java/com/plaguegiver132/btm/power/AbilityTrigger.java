package com.plaguegiver132.btm.power;

import java.util.Optional;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.CriterionValidator;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.loot.LootContext;

/**
 * {@code btm:ability_used} and {@code btm:ability_kill}: a power's ability fired or killed. Optional {@code power} and
 * {@code ability} (type id) filters, {@code count} against the player's all-time total of matching uses or kills, and
 * (kills only) an {@code entity} predicate on the victim.
 */
public class AbilityTrigger extends SimpleCriterionTrigger<AbilityTrigger.Instance> {
    private final boolean kills;

    public AbilityTrigger(boolean kills) {
        this.kills = kills;
    }

    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    /** Call after the use or kill is counted. {@code victim} is null for a use. */
    public void trigger(ServerPlayer player, ResourceLocation power, ResourceLocation ability, @Nullable LivingEntity victim) {
        LootContext context = victim == null ? null : EntityPredicate.createContext(player, victim);
        trigger(player, instance -> instance.matches(player, power, ability, kills, context));
    }

    public record Instance(Optional<ContextAwarePredicate> player, Optional<ResourceLocation> power, Optional<ResourceLocation> ability,
                           Optional<ContextAwarePredicate> entity, MinMaxBounds.Ints count) implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                ResourceLocation.CODEC.optionalFieldOf("power").forGetter(Instance::power),
                ResourceLocation.CODEC.optionalFieldOf("ability").forGetter(Instance::ability),
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("entity").forGetter(Instance::entity),
                MinMaxBounds.Ints.CODEC.optionalFieldOf("count", MinMaxBounds.Ints.ANY).forGetter(Instance::count)
        ).apply(i, Instance::new));

        /** A given {@code entity} needs a victim, so it never matches a use. */
        boolean matches(ServerPlayer player, ResourceLocation usedPower, ResourceLocation usedAbility, boolean kills, @Nullable LootContext victim) {
            return power.map(usedPower::equals).orElse(true) && ability.map(usedAbility::equals).orElse(true)
                    && (entity.isEmpty() || victim != null && entity.get().matches(victim))
                    && count.matches(SkillService.count(player, power, ability, kills));
        }

        @Override
        public void validate(CriterionValidator validator) {
            SimpleCriterionTrigger.SimpleInstance.super.validate(validator);
            validator.validateEntity(entity, ".entity");
        }
    }
}
