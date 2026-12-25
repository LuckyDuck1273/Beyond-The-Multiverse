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

/** Passive: +{@code amount} attack damage. */
public record StrengthAbility(float amount) implements Ability {
    public static final MapCodec<StrengthAbility> CODEC = Settings.floatSetting("amount", 0f, 100f, 4.0f).xmap(StrengthAbility::new, StrengthAbility::amount);

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.STRENGTH.get();
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        Settings.addModifier(player, Attributes.ATTACK_DAMAGE, id, amount, AttributeModifier.Operation.ADD_VALUE);
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        Settings.removeModifier(player, Attributes.ATTACK_DAMAGE, id);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.strength", Settings.num(amount));
    }
}
