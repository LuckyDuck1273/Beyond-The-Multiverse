package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.FireballEntity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Active: a fire orb that bursts on impact, hurting ({@code damage} at the centre, less further out), igniting and knocking back everything within {@code radius}. */
public record FireballAbility(float damage, float radius, int burn, float speed, int range, int cooldown) implements Ability {
    public static final MapCodec<FireballAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("damage", 0f, 100f, 6f).forGetter(FireballAbility::damage),
            Settings.floatSetting("radius", 0.5f, 8f, 2.5f).forGetter(FireballAbility::radius),
            Settings.intSetting("burn", 0, 60, 4).forGetter(FireballAbility::burn),
            Settings.floatSetting("speed", 0.1f, 3.9f, 1.3f).forGetter(FireballAbility::speed),
            Settings.intSetting("range", 1, 128, 48).forGetter(FireballAbility::range),
            Settings.intSetting("cooldown", 0, 6000, 40).forGetter(FireballAbility::cooldown)
    ).apply(i, FireballAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.FIREBALL.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        FireballEntity.fire(player, this);
        return true;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.fireball", Settings.num(damage), Settings.num(radius), Settings.seconds(cooldown));
    }
}
