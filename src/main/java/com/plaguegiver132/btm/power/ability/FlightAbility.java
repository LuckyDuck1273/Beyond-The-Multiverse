package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.common.NeoForgeMod;

/** Passive: creative-style flight at {@code speed} x vanilla flying speed. */
public record FlightAbility(float speed) implements Ability {
    public static final MapCodec<FlightAbility> CODEC = Settings.floatSetting("speed", 0.1f, 5f, 1.0f).xmap(FlightAbility::new, FlightAbility::speed);

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.FLIGHT.get();
    }

    public static final float VANILLA_FLYING_SPEED = 0.05f;

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        Settings.addModifier(player, NeoForgeMod.CREATIVE_FLIGHT, id, 1, AttributeModifier.Operation.ADD_VALUE);
        player.getAbilities().setFlyingSpeed(VANILLA_FLYING_SPEED * speed);
        player.onUpdateAbilities();
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        Settings.removeModifier(player, NeoForgeMod.CREATIVE_FLIGHT, id);
        player.getAbilities().setFlyingSpeed(VANILLA_FLYING_SPEED);
        if (!player.mayFly()) player.getAbilities().flying = false;
        player.onUpdateAbilities();
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.flight", Settings.num(speed));
    }
}
