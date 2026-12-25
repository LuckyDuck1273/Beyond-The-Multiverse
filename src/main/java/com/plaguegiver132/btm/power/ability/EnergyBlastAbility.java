package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import com.plaguegiver132.btm.power.EnergyBlastEntity;
import net.minecraft.server.level.ServerPlayer;

/** Active: a straight projectile; {@code color} is 0xRRGGBB. */
public record EnergyBlastAbility(float damage, float speed, int range, int cooldown, int color) implements Ability {
    public static final MapCodec<EnergyBlastAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("damage", 0f, 100f, 6.0f).forGetter(EnergyBlastAbility::damage),
            Settings.floatSetting("speed", 0.1f, 3.9f, 1.5f) /* velocity packets clamp each axis to 3.9 */.forGetter(EnergyBlastAbility::speed),
            Settings.intSetting("range", 1, 128, 32).forGetter(EnergyBlastAbility::range),
            Settings.intSetting("cooldown", 0, 6000, 40).forGetter(EnergyBlastAbility::cooldown),
            Settings.colorSetting("color", 0x3FA9FF).forGetter(EnergyBlastAbility::color)
    ).apply(i, EnergyBlastAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.ENERGY_BLAST.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        EnergyBlastEntity.fire(player, this);
        return true;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.energy_blast", Settings.num(damage), Settings.seconds(cooldown));
    }
}
