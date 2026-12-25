package com.plaguegiver132.btm.power.ability;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.FireballEntity;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Active: a ring of flame rushes out from where the player stands to {@code radius} over {@code expand} ticks. Each living
 * thing it passes (within 2.5 blocks up or down, not behind walls) is hit once: {@code damage}, set alight for {@code burn}
 * seconds and thrown outwards and up by {@code launch}.
 */
public record InfernoRingAbility(float radius, float damage, int burn, float launch, int expand, int cooldown) implements Ability {
    public static final MapCodec<InfernoRingAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("radius", 1f, 16f, 6f).forGetter(InfernoRingAbility::radius),
            Settings.floatSetting("damage", 0f, 100f, 5f).forGetter(InfernoRingAbility::damage),
            Settings.intSetting("burn", 0, 60, 4).forGetter(InfernoRingAbility::burn),
            Settings.floatSetting("launch", 0f, 3f, 0.9f).forGetter(InfernoRingAbility::launch),
            Settings.intSetting("expand", 1, 40, 10).forGetter(InfernoRingAbility::expand),
            Settings.intSetting("cooldown", 0, 6000, 240).forGetter(InfernoRingAbility::cooldown)
    ).apply(i, InfernoRingAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.INFERNO_RING.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 centre = player.position();
        Vec3 chest = centre.add(0, 1, 0);
        Set<UUID> hit = new HashSet<>();
        DamageSource source = AreaDamage.source(player, null);

        // The cast: a flash of heat round the player, two rings (a fast bright one, the slower main wave), scorched ground.
        Vfx.burst(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.CORE), chest, 20, 0.4, 0.08);
        Vfx.ring(level, centre, FireballEntity.CORE, radius * 0.6f, Math.max(4, expand / 2));
        Vfx.ring(level, centre, FireballEntity.OUTER, radius + 0.5f, expand + 4);
        for (int i = 0; i < 16; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, r = Math.sqrt(level.random.nextDouble()) * radius;
            Vfx.burst(level, ParticleTypes.LARGE_SMOKE, centre.add(Math.cos(a) * r, 0.1, Math.sin(a) * r), 1, 0.1, 0.01);
        }
        Vfx.sound(level, chest, SoundEvents.BLAZE_SHOOT, 1f, 0.6f);
        Vfx.sound(level, chest, SoundEvents.FIRECHARGE_USE, 1f, 0.8f);
        Vfx.sound(level, chest, SoundEvents.GENERIC_EXPLODE.value(), 0.5f, 1.8f);

        Scheduler.repeat(1, expand + 1, step -> {
            double outer = radius * step / expand;
            // A wall of flame on the ring's edge: flames licking up and outwards, embers flung, sparks at the front.
            int points = Math.min(48, 10 + (int) (outer * 6));
            Vfx.circle(level, Vfx.tint(BtmParticles.FLAME.get(), step % 2 == 0 ? FireballEntity.OUTER : FireballEntity.DEEP), centre.add(0, 0.2, 0), outer, points, 0.06, 0.08);
            Vfx.circle(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.CORE), centre.add(0, 0.6, 0), outer, points / 2, 0.04, 0.12);
            Vfx.circle(level, Vfx.tint(BtmParticles.EMBER.get(), FireballEntity.CORE), centre.add(0, 0.4, 0), outer, points / 3, 0.15, 0.2);
            if (step == expand) Vfx.circle(level, ParticleTypes.LARGE_SMOKE, centre.add(0, 0.5, 0), outer, 16, 0.05, 0.05);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(outer + 1, 2.5, outer + 1))) {
                double d = Math.sqrt(e.getBoundingBox().distanceToSqr(new Vec3(centre.x, e.getY(), centre.z))); // horizontal, to the hitbox
                if (d > outer || Math.abs(e.getY() - centre.y) > 2.5 || hit.contains(e.getUUID()) || !AreaDamage.canHit(player, e)
                        || !AreaDamage.visible(level, centre.add(0, 0.5, 0), e)) continue;
                hit.add(e.getUUID());
                if (!AreaDamage.hit(player, e, source, damage, burn)) continue;
                Vec3 away = e.position().subtract(centre).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? player.getLookAngle().multiply(1, 0, 1).normalize() : away.normalize();
                AreaDamage.knock(e, away.scale(launch).add(0, launch * 0.6, 0));
                Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), FireballEntity.CORE), e.getBoundingBox().getCenter(), 8, 0.2, 0.3);
            }
        });
        return true;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.inferno_ring", Settings.num(damage), Settings.num(radius), Settings.seconds(cooldown));
    }
}
