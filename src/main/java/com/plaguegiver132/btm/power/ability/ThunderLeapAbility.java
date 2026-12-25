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

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

/**
 * Active: launches the player up and forward ({@code power} along the look, {@code lift} up). Until they land they take no
 * fall damage; landing sends out a shockwave: {@code damage} at the centre within {@code radius}, knocked back by {@code knockback}.
 */
public record ThunderLeapAbility(float power, float lift, float radius, float damage, float knockback, int cooldown) implements Ability {
    public static final MapCodec<ThunderLeapAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("power", 0f, 4f, 1.2f).forGetter(ThunderLeapAbility::power),
            Settings.floatSetting("lift", 0f, 3f, 0.95f).forGetter(ThunderLeapAbility::lift),
            Settings.floatSetting("radius", 1f, 12f, 4f).forGetter(ThunderLeapAbility::radius),
            Settings.floatSetting("damage", 0f, 100f, 6f).forGetter(ThunderLeapAbility::damage),
            Settings.floatSetting("knockback", 0f, 4f, 1f).forGetter(ThunderLeapAbility::knockback),
            Settings.intSetting("cooldown", 0, 6000, 160).forGetter(ThunderLeapAbility::cooldown)
    ).apply(i, ThunderLeapAbility::new));

    private static final int MAX_AIR_TICKS = 100; // a leap that never lands (water, flight, logging out) just ends
    // Player -> game time of the leap. Not saved: a leap cut short by a restart simply ends.
    private static final Map<UUID, Long> LEAPING = new ConcurrentHashMap<>();

    public static boolean leaping(ServerPlayer player) {
        return LEAPING.containsKey(player.getUUID());
    }

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.THUNDER_LEAP.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle(), flat = look.multiply(1, 0, 1);
        flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
        player.stopRiding();
        player.setDeltaMovement(flat.x * power, lift + Math.max(0, look.y) * power * 0.4, flat.z * power);
        player.hurtMarked = true;
        player.resetFallDistance();
        LEAPING.put(player.getUUID(), level.getGameTime());
        Vfx.fovKick(player, 0.12f, 8);

        Vec3 feet = player.position();
        Vfx.ring(level, feet, Storm.GLOW, 2.2f, 7);
        Storm.groundArcs(level, feet, 4, 1.6, 5);
        Storm.sparks(level, feet.add(0, 0.2, 0), 12, 0.3);
        Vfx.circle(level, ParticleTypes.CLOUD, feet.add(0, 0.1, 0), 0.5, 10, 0.18, 0.01);
        Vfx.sound(level, feet, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.8f, 1.3f);
        Vfx.sound(level, feet, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.4f, 1.9f);
        Vfx.sound(level, feet, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.6f, 1.4f);
        return true;
    }

    @Override
    public void everyTick(ServerPlayer player) {
        Long start = LEAPING.get(player.getUUID());
        if (start == null) return;
        ServerLevel level = player.serverLevel();
        long age = level.getGameTime() - start;
        if (age < 0 || age > MAX_AIR_TICKS || !player.isAlive() || player.isSpectator() || player.getAbilities().flying || player.isPassenger() || player.isInWater()) {
            LEAPING.remove(player.getUUID());
            return;
        }
        player.resetFallDistance();
        if (age >= 3 && player.onGround()) {
            LEAPING.remove(player.getUUID());
            slam(level, player);
            return;
        }
        // Airborne: static streaming off the player, a little arc licking out now and then.
        Vec3 c = player.getBoundingBox().getCenter();
        Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), player.tickCount % 2 == 0 ? Storm.CORE : Storm.GLOW), c, 2, 0.3, 0.05);
        if (player.tickCount % 3 == 0) {
            var r = level.random;
            Vfx.beam(level, c, c.add((r.nextDouble() - 0.5) * 2.2, (r.nextDouble() - 0.7) * 2, (r.nextDouble() - 0.5) * 2.2), Storm.GLOW, 0.04f, 3, 0.2f);
        }
    }

    private void slam(ServerLevel level, ServerPlayer player) {
        Vec3 centre = player.position();
        for (var hit : AreaDamage.explode(level, player, null, centre.add(0, 0.5, 0), radius, damage, knockback, 0.45, 0, e -> true))
            Storm.sparks(level, hit.getBoundingBox().getCenter(), 6, 0.25);
        Vfx.ring(level, centre, Storm.CORE, radius * 0.6f, 5);
        Vfx.ring(level, centre, Storm.GLOW, radius + 1f, 10);
        Vfx.ring(level, centre, Storm.DEEP, radius + 2.5f, 15);
        Storm.groundArcs(level, centre, 10, radius, 7);
        Vfx.circle(level, Vfx.tint(BtmParticles.SPARK.get(), Storm.CORE), centre.add(0, 0.2, 0), 0.6, 24, 0.45, 0.18);
        Vfx.circle(level, Vfx.tint(BtmParticles.SPARK.get(), Storm.GLOW), centre.add(0, 0.3, 0), 0.4, 16, 0.3, 0.3);
        Vfx.circle(level, ParticleTypes.ELECTRIC_SPARK, centre.add(0, 0.2, 0), radius * 0.8, 20, 0.05, 0.1);
        Vfx.circle(level, ParticleTypes.CLOUD, centre.add(0, 0.1, 0), 0.8, 16, 0.3, 0.02);
        Vfx.shake(level, centre, 14, 2.5f, 8);
        Vfx.sound(level, centre, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f, 0.8f);
        Vfx.sound(level, centre, SoundEvents.MACE_SMASH_GROUND, 1f, 0.9f);
        Vfx.sound(level, centre, SoundEvents.GENERIC_EXPLODE.value(), 0.4f, 1.7f);
    }

    @Override
    public float modifyIncomingDamage(ServerPlayer player, DamageSource source, float amount) {
        return source.is(DamageTypeTags.IS_FALL) && leaping(player) ? 0 : amount;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.thunder_leap", Settings.num(damage), Settings.num(radius), Settings.seconds(cooldown));
    }
}
