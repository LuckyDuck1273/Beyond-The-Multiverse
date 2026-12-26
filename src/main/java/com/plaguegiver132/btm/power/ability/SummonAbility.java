package com.plaguegiver132.btm.power.ability;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.Summons;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

/**
 * Active: calls {@code count} mobs of type {@code entity} that fight for the caster for {@code duration} ticks, with their
 * health and damage multiplied by {@code strength}. How they behave is in {@link Summons}.
 */
public record SummonAbility(EntityType<?> entity, int count, float strength, int duration, int cooldown, int color) implements Ability {
    private static final Codec<EntityType<?>> LIVING = BuiltInRegistries.ENTITY_TYPE.byNameCodec().validate(type ->
            type.canSummon() && DefaultAttributes.hasSupplier(type) ? DataResult.success(type)
                    : DataResult.error(() -> "entity must be a mob, got " + EntityType.getKey(type)));

    public static final MapCodec<SummonAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LIVING.fieldOf("entity").forGetter(SummonAbility::entity),
            Settings.intSetting("count", 1, 8, 1).forGetter(SummonAbility::count),
            Settings.floatSetting("strength", 0.1f, 10f, 1f).forGetter(SummonAbility::strength),
            Settings.intSetting("duration", 20, 12000, 600).forGetter(SummonAbility::duration),
            Settings.intSetting("cooldown", 0, 6000, 600).forGetter(SummonAbility::cooldown),
            Settings.colorSetting("color", 0xC79BFF).forGetter(SummonAbility::color)
    ).apply(i, SummonAbility::new));

    /** Checked when cast, not when decoded: powers load before tags do. */
    public static final TagKey<EntityType<?>> NOT_SUMMONABLE =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "not_summonable"));

    private static final Set<EntityType<?>> REFUSED = new HashSet<>(); // logged already

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.SUMMON.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        if (entity.is(NOT_SUMMONABLE)) return refuse("is in the tag #btm:not_summonable");
        List<Mob> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (!(entity.create(player.serverLevel()) instanceof Mob mob)) return refuse("is not a mob"); // an armor stand
            mobs.add(mob);
        }
        return Summons.summon(player, this, mobs);
    }

    private boolean refuse(String why) {
        if (REFUSED.add(entity)) BeyondTheMultiverse.LOGGER.warn("btm:summon can't summon {}: it {}", EntityType.getKey(entity), why);
        return false;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.summon", Settings.num(count), entity.getDescription(), Settings.seconds(duration), Settings.seconds(cooldown));
    }
}
