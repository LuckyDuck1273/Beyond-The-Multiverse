package com.plaguegiver132.btm.power;

import com.plaguegiver132.btm.power.ability.MeteorAbility;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The Stormcaller's colours and shared bits: where the hand is, what the crosshair points at, crackling spark bursts and ground arcs. */
public final class Storm {
    public static final int GLOW = 0x6FD8FF, CORE = 0xFFFFFF, DEEP = 0x2E8BFF;

    private Storm() {}

    /** Beside the main hand, a little below the eyes (the same spot energy blasts leave from). */
    public static Vec3 hand(ServerPlayer player) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + (player.getMainArm() == HumanoidArm.LEFT ? -90 : 90));
        Vec3 hand = eye.add(right.scale(EnergyBlastEntity.HAND_SIDE)).add(right.cross(look).scale(-EnergyBlastEntity.HAND_DROP)).add(look.scale(0.3));
        return player.level().clip(new ClipContext(eye, hand, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS ? hand : eye;
    }

    /** The feet of the living thing under the crosshair within {@code range} (not behind blocks), else the ground there; null when the look hits nothing. */
    public static Vec3 target(ServerPlayer player, int range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        EntityHitResult mob = ProjectileUtil.getEntityHitResult(player, eye, end, player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable(), eye.distanceToSqr(end));
        return mob != null ? mob.getEntity().position() : MeteorAbility.target(player, range);
    }

    /** A crackle of white and blue sparks with vanilla electric sparks mixed in. */
    public static void sparks(ServerLevel level, Vec3 at, int count, double speed) {
        Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), CORE), at, count, 0.15, speed);
        Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), GLOW), at, count, 0.25, speed * 0.7);
        Vfx.burst(level, ParticleTypes.ELECTRIC_SPARK, at, count / 2 + 1, 0.3, speed * 0.6);
    }

    /** {@code count} short arcs crawling over the ground from {@code centre} out to about {@code length} blocks. */
    public static void groundArcs(ServerLevel level, Vec3 centre, int count, double length, int ticks) {
        double offset = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double a = offset + i * Math.PI * 2 / count + (level.random.nextDouble() - 0.5) * 0.5;
            double len = length * (0.6 + level.random.nextDouble() * 0.4);
            Vec3 from = centre.add(0, 0.12, 0), to = from.add(Math.cos(a) * len, 0, Math.sin(a) * len);
            Vfx.beam(level, from, to, GLOW, 0.06f, ticks, (float) Math.min(0.35, len * 0.12));
            Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), CORE), to, 2, 0.05, 0.12);
        }
    }
}
