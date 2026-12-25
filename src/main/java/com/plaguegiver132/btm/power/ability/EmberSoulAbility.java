package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.FireballEntity;
import com.plaguegiver132.btm.power.PowerCredit;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Passive: immune to fire and lava (an endless, particle-free fire resistance), melee attackers are set alight for
 * {@code burn} seconds, and ember wisps drift off the player while sprinting.
 */
public record EmberSoulAbility(int burn) implements Ability {
    public static final MapCodec<EmberSoulAbility> CODEC = Settings.intSetting("burn", 0, 60, 3).xmap(EmberSoulAbility::new, EmberSoulAbility::burn);

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.EMBER_SOUL.get();
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        tick(player);
    }

    @Override
    public void tick(ServerPlayer player) {
        MobEffectInstance current = player.getEffect(MobEffects.FIRE_RESISTANCE);
        if (current == null || !current.isInfiniteDuration())
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0, true, false, true));
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        removeOurs(player);
    }

    /** Removes fire resistance only if it is this ability's (endless, ambient, no particles), so a potion's survives. */
    public static void removeOurs(ServerPlayer player) {
        MobEffectInstance current = player.getEffect(MobEffects.FIRE_RESISTANCE);
        if (current != null && current.isInfiniteDuration() && current.isAmbient() && !current.isVisible()) player.removeEffect(MobEffects.FIRE_RESISTANCE);
    }

    @Override
    public float modifyIncomingDamage(ServerPlayer player, DamageSource source, float amount) {
        // Melee only: another player's ability damage (a spell owned by them) must not set them alight.
        LivingEntity attacker = AreaDamage.meleeAttacker(source);
        if (amount > 0 && burn > 0 && attacker != null && AreaDamage.canHit(player, attacker)) {
            attacker.igniteForSeconds(burn);
            PowerCredit.hit(attacker);
            Vfx.burst(player.serverLevel(), Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.OUTER), attacker.getBoundingBox().getCenter(), 8, 0.25, 0.04);
            Vfx.burst(player.serverLevel(), Vfx.tint(BtmParticles.EMBER.get(), FireballEntity.CORE), attacker.getBoundingBox().getCenter(), 6, 0.2, 0.15);
        }
        return amount;
    }

    @Override
    public void everyTick(ServerPlayer player) {
        if (!player.isSprinting() || player.tickCount % 2 != 0) return;
        Vec3 back = player.position().add(0, 0.9, 0).subtract(player.getLookAngle().multiply(1, 0, 1).scale(0.35));
        Vfx.burst(player.serverLevel(), Vfx.tint(BtmParticles.EMBER.get(), player.tickCount % 4 == 0 ? FireballEntity.CORE : FireballEntity.OUTER), back, 2, 0.25, 0.02);
        if (player.tickCount % 6 == 0) Vfx.burst(player.serverLevel(), Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.OUTER), player.position().add(0, 0.15, 0), 1, 0.2, 0.01);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.ember_soul", Settings.num(burn));
    }
}
