package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Passive: infinite night vision. No settings. */
public record NightVisionAbility() implements Ability {
    public static final MapCodec<NightVisionAbility> CODEC = MapCodec.unit(NightVisionAbility::new);

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.NIGHT_VISION.get();
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        tick(player);
    }

    @Override
    public void tick(ServerPlayer player) {
        MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
        if (current == null || !current.isInfiniteDuration()) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, true, false, true));
        }
    }

    /** Removes night vision only if it is this ability's (infinite, ambient, no particles), so a potion's survives. */
    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
        if (current != null && current.isInfiniteDuration() && current.isAmbient() && !current.isVisible()) player.removeEffect(MobEffects.NIGHT_VISION);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.night_vision");
    }
}
