package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

/** Passive: incoming damage x (1 - {@code amount}). */
public record DamageResistanceAbility(float amount) implements Ability {
    public static final MapCodec<DamageResistanceAbility> CODEC = Settings.floatSetting("amount", 0f, 0.8f, 0.2f).xmap(DamageResistanceAbility::new, DamageResistanceAbility::amount);

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.DAMAGE_RESISTANCE.get();
    }

    @Override
    public float modifyIncomingDamage(ServerPlayer player, DamageSource source, float amount) {
        return amount * (1 - this.amount);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.damage_resistance", Settings.percent(amount));
    }
}
