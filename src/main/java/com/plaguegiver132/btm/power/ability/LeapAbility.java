package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Active: launches the player along their look; while equipped also +{@code safeFall} safe fall distance. */
public record LeapAbility(float power, int cooldown, int safeFall) implements Ability {
    public static final MapCodec<LeapAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("power", 0.1f, 5f, 1.2f).forGetter(LeapAbility::power),
            Settings.intSetting("cooldown", 0, 6000, 40).forGetter(LeapAbility::cooldown),
            Settings.intSetting("safe_fall", 0, 64, 10).forGetter(LeapAbility::safeFall)
    ).apply(i, LeapAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.LEAP.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        Settings.addModifier(player, Attributes.SAFE_FALL_DISTANCE, id, safeFall, AttributeModifier.Operation.ADD_VALUE);
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        Settings.removeModifier(player, Attributes.SAFE_FALL_DISTANCE, id);
    }

    @Override
    public boolean activate(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        player.setDeltaMovement(look.x * power, Math.max(look.y * power, 0.6), look.z * power);
        player.hurtMarked = true;
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GOAT_LONG_JUMP, SoundSource.PLAYERS, 1f, 1f);
        return true;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.leap", Settings.num(power), Settings.seconds(cooldown));
    }
}
