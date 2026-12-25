package com.plaguegiver132.btm.power.ability;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.Storm;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Active: {@code duration} ticks of {@code hearts} absorption hearts and a ring of sparks orbiting the player; melee
 * attackers are zapped for {@code zap} damage and knocked back by {@code knockback}.
 */
public record StormShieldAbility(int duration, int hearts, float zap, float knockback, int cooldown) implements Ability {
    public static final MapCodec<StormShieldAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("duration", 1, 1200, 120).forGetter(StormShieldAbility::duration),
            Settings.intSetting("hearts", 2, 40, 6).forGetter(StormShieldAbility::hearts),
            Settings.floatSetting("zap", 0f, 100f, 3f).forGetter(StormShieldAbility::zap),
            Settings.floatSetting("knockback", 0f, 4f, 0.6f).forGetter(StormShieldAbility::knockback),
            Settings.intSetting("cooldown", 0, 6000, 300).forGetter(StormShieldAbility::cooldown)
    ).apply(i, StormShieldAbility::new));

    private static final int ORBITERS = 4;
    // Player -> game time the shield ends. Not saved: after a restart only the absorption effect remains.
    private static final Map<UUID, Long> SHIELDED = new ConcurrentHashMap<>();

    public static boolean shielded(ServerPlayer player) {
        return SHIELDED.containsKey(player.getUUID());
    }

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.STORM_SHIELD.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        // Each absorption level is 2 hearts.
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, (hearts + 1) / 2 - 1, false, false, true));
        SHIELDED.put(player.getUUID(), level.getGameTime() + duration);
        Vec3 c = player.getBoundingBox().getCenter();
        Vfx.ring(level, player.position(), Storm.GLOW, 2.5f, 8);
        Vfx.ring(level, player.position(), Storm.CORE, 1.2f, 5);
        Storm.sparks(level, c, 16, 0.3);
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5;
            Vfx.beam(level, c, c.add(Math.cos(a) * 1.3, (level.random.nextDouble() - 0.5) * 1.6, Math.sin(a) * 1.3), Storm.GLOW, 0.05f, 5, 0.25f);
        }
        Vfx.sound(level, c, SoundEvents.BEACON_ACTIVATE, 1f, 1.8f);
        Vfx.sound(level, c, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.4f, 1.6f);
        Vfx.sound(level, c, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.7f);
        return true;
    }

    @Override
    public void everyTick(ServerPlayer player) {
        Long until = SHIELDED.get(player.getUUID());
        if (until == null) return;
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (now >= until || now < until - duration - 1 || !player.isAlive() || !player.hasEffect(MobEffects.ABSORPTION)) {
            SHIELDED.remove(player.getUUID());
            Storm.sparks(level, player.getBoundingBox().getCenter(), 12, 0.25);
            Vfx.sound(level, player.position(), SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.8f);
            return;
        }
        // Sparks orbiting the chest on tilted, bobbing paths; every few ticks an arc jumps between two of them.
        Vec3 c = player.position().add(0, player.getBbHeight() * 0.55, 0);
        Vec3[] at = new Vec3[ORBITERS];
        for (int k = 0; k < ORBITERS; k++) {
            double a = now * 0.32 + k * Math.PI * 2 / ORBITERS;
            at[k] = c.add(Math.cos(a) * 0.95, Math.sin(a * 2 + k) * 0.45, Math.sin(a) * 0.95);
            Vfx.moving(level, Vfx.tint(BtmParticles.SPARK.get(), k % 2 == 0 ? Storm.CORE : Storm.GLOW), at[k], Vec3.ZERO);
            if (now % 2 == 0) Vfx.moving(level, Vfx.tint(BtmParticles.EMBER.get(), Storm.GLOW), at[k], Vec3.ZERO);
        }
        if (now % 5 == 0) {
            int k = level.random.nextInt(ORBITERS);
            Vfx.beam(level, at[k], at[(k + 1) % ORBITERS], Storm.GLOW, 0.04f, 3, 0.15f);
        }
        if (now % 20 == 0) Vfx.sound(level, c, SoundEvents.BEACON_AMBIENT, 0.4f, 2f);
    }

    @Override
    public float modifyIncomingDamage(ServerPlayer player, DamageSource source, float amount) {
        LivingEntity attacker = AreaDamage.meleeAttacker(source);
        if (attacker == null || amount <= 0 || !shielded(player) || player.invulnerableTime > 10 || !AreaDamage.canHit(player, attacker)) return amount;
        ServerLevel level = player.serverLevel();
        Vec3 from = player.getBoundingBox().getCenter(), to = attacker.getBoundingBox().getCenter();
        if (AreaDamage.hit(player, attacker, AreaDamage.source(player, null), zap, 0)) {
            Vec3 away = to.subtract(from).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize();
            AreaDamage.knock(attacker, away.scale(knockback).add(0, knockback * 0.4, 0));
        }
        Vfx.beam(level, from, to, Storm.GLOW, 0.12f, 6, 0.3f);
        Vfx.beam(level, from, to, Storm.CORE, 0.04f, 4, 0.2f);
        Storm.sparks(level, to, 10, 0.3);
        Vfx.sound(level, to, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6f, 1.7f);
        Vfx.sound(level, to, SoundEvents.FIREWORK_ROCKET_BLAST, 0.6f, 1.4f);
        return amount;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.storm_shield", Settings.num(hearts), Settings.seconds(duration), Settings.seconds(cooldown));
    }
}
