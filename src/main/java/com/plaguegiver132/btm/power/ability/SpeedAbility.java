package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Passive: +{@code amount} x base movement speed. */
public record SpeedAbility(float amount) implements Ability {
    public static final MapCodec<SpeedAbility> CODEC = Settings.floatSetting("amount", 0f, 5f, 0.3f).xmap(SpeedAbility::new, SpeedAbility::amount);

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.SPEED.get();
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        Settings.addModifier(player, Attributes.MOVEMENT_SPEED, id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        Settings.removeModifier(player, Attributes.MOVEMENT_SPEED, id);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.speed", Settings.percent(amount));
    }
}
