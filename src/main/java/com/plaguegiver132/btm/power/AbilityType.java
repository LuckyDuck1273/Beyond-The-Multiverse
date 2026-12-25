package com.plaguegiver132.btm.power;

import com.mojang.serialization.MapCodec;

/** A kind of ability, registered in {@link BtmAbilities#REGISTRY_KEY}; packs use it as {@code "type": "<modid>:<name>"}. */
public record AbilityType<A extends Ability>(MapCodec<A> codec) {}
