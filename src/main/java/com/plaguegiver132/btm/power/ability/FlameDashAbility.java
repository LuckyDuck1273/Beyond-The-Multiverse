package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.FireballEntity;
import com.plaguegiver132.btm.power.PowerCredit;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Active: dashes up to {@code distance} blocks along the look (lands safely like a short teleport, stops at walls) and leaves
 * a line of fire on the path for {@code trail} ticks that sets anything touching it alight for {@code burn} seconds.
 */
public record FlameDashAbility(int distance, int trail, int burn, int cooldown) implements Ability {
    public static final MapCodec<FlameDashAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("distance", 1, 32, 8).forGetter(FlameDashAbility::distance),
            Settings.intSetting("trail", 0, 200, 40).forGetter(FlameDashAbility::trail),
            Settings.intSetting("burn", 0, 60, 3).forGetter(FlameDashAbility::burn),
            Settings.intSetting("cooldown", 0, 6000, 100).forGetter(FlameDashAbility::cooldown)
    ).apply(i, FlameDashAbility::new));

    private static final int STEP = 4; // trail ticks between flame pulses and burn checks

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.FLAME_DASH.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        Vec3 feet = ShortTeleportAbility.destination(player, distance);
        if (feet == null) return false;
        ServerLevel level = player.serverLevel();
        Vec3 from = player.position(), look = player.getLookAngle();
        player.stopRiding();
        player.teleportTo(feet.x, feet.y, feet.z);
        player.resetFallDistance();
        // A little of the dash's speed carries on, so it feels like a lunge rather than a blink.
        player.setDeltaMovement(look.scale(0.35));
        player.hurtMarked = true;
        Vfx.fovKick(player, 0.18f, 10);

        Vec3 a = from.add(0, 0.15, 0), b = feet.add(0, 0.15, 0), mid = a.lerp(b, 0.5);
        Vfx.burst(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.CORE), from.add(0, 1, 0), 14, 0.3, 0.05);
        Vfx.line(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.OUTER), a.add(0, 0.8, 0), b.add(0, 0.8, 0), 0.4, 0.25);
        Vfx.line(level, Vfx.tint(BtmParticles.EMBER.get(), FireballEntity.CORE), a.add(0, 1, 0), b.add(0, 1, 0), 0.6, 0.35);
        Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), FireballEntity.CORE), feet.add(0, 0.5, 0), 10, 0.2, 0.3);
        Vfx.sound(level, mid, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.6f);
        Vfx.sound(level, mid, SoundEvents.FIRECHARGE_USE, 0.8f, 1.4f);
        Vfx.sound(level, feet, SoundEvents.BLAZE_SHOOT, 0.5f, 1.8f);

        if (trail > 0) Scheduler.repeat(STEP, Math.max(1, trail / STEP), n -> burnLine(level, player, a, b, n == 0));
        return true;
    }

    /** One pulse of the lingering fire line: flames along the path, and everything touching it set alight. */
    private void burnLine(ServerLevel level, ServerPlayer caster, Vec3 a, Vec3 b, boolean first) {
        Vfx.line(level, Vfx.tint(BtmParticles.FLAME.get(), first ? FireballEntity.CORE : FireballEntity.OUTER), a, b, 0.55, 0.18);
        if (level.random.nextInt(3) == 0) Vfx.line(level, ParticleTypes.SMOKE, a.add(0, 0.3, 0), b.add(0, 0.3, 0), 1.5, 0.2);
        AABB area = new AABB(a, b).inflate(0.5, 0.6, 0.5);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, e -> AreaDamage.canHit(caster, e))) {
            AABB box = e.getBoundingBox().inflate(0.35);
            if (box.contains(a) || box.clip(a, b).isPresent()) {
                e.igniteForSeconds(burn);
                PowerCredit.hit(e);
            }
        }
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.flame_dash", Settings.num(distance), Settings.seconds(cooldown));
    }
}
