package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Abyss;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Active: opens a singularity at the crosshair (up to {@code range} blocks; in the air if the look hits nothing) for
 * {@code duration} ticks. It pulls in everything within {@code pull_radius} that the caster may hit (never the caster),
 * then collapses: {@code damage} at the centre within {@code radius}, flung outwards.
 */
public record GravityWellAbility(int range, int duration, float pullRadius, float radius, float damage, int cooldown) implements Ability {
    public static final MapCodec<GravityWellAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("range", 1, 48, 20).forGetter(GravityWellAbility::range),
            Settings.intSetting("duration", 1, 400, 60).forGetter(GravityWellAbility::duration),
            Settings.floatSetting("pull_radius", 1f, 24f, 8f).forGetter(GravityWellAbility::pullRadius),
            Settings.floatSetting("radius", 1f, 12f, 3f).forGetter(GravityWellAbility::radius),
            Settings.floatSetting("damage", 0f, 100f, 6f).forGetter(GravityWellAbility::damage),
            Settings.intSetting("cooldown", 0, 6000, 280).forGetter(GravityWellAbility::cooldown)
    ).apply(i, GravityWellAbility::new));

    private static final double PULL = 0.1;

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.GRAVITY_WELL.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 centre = centre(player, range);
        Vec3 eye = player.getEyePosition();
        Vfx.beam(level, eye.add(player.getLookAngle().scale(0.6)), centre, Abyss.GLOW, 0.05f, 6, 0.12f);
        Abyss.motes(level, centre, 16, 0.3, 0.2);
        Vfx.burst(level, ParticleTypes.FLASH, centre, 1, 0, 0);
        Vfx.sound(level, centre, SoundEvents.BEACON_ACTIVATE, 1.2f, 0.5f);
        Vfx.sound(level, centre, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1f, 0.5f);
        Vfx.sound(level, eye, SoundEvents.ILLUSIONER_CAST_SPELL, 0.8f, 0.5f);
        Scheduler.repeat(1, duration + 1, t -> {
            if (t < duration) swirl(level, player, centre, t);
            else collapse(level, player, centre);
        });
        return true;
    }

    /** One tick of the singularity: pull, spiral of motes falling in, the dark core and its spinning disc. */
    private void swirl(ServerLevel level, ServerPlayer caster, Vec3 centre, int t) {
        float grow = Math.min(1, t / 10f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(pullRadius),
                e -> AreaDamage.canHit(caster, e) && AreaDamage.visible(level, centre, e))) {
            Vec3 to = centre.subtract(e.getBoundingBox().getCenter());
            double d = to.length();
            if (d > pullRadius || d < 0.6) continue;
            double keep = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            if (keep <= 0) continue;
            // Damp what it was doing and drag it in, harder near the core; enough to beat walking but not a launch.
            Vec3 pull = to.normalize().scale(PULL * (1.4 - d / pullRadius) * keep * grow);
            e.setDeltaMovement(e.getDeltaMovement().scale(0.75).add(pull));
            e.hurtMarked = true;
            e.resetFallDistance();
            if (t % 5 == 0) Vfx.beam(level, centre, e.getBoundingBox().getCenter(), Abyss.GLOW, 0.035f, 4, 0.18f);
        }

        // Motes spiralling in from two radii, portal sparkle imploding, and a dark core that swells as it charges.
        Abyss.inward(level, centre, 3.2 * grow + 0.6, 6, t, 0.16);
        if (t % 2 == 0) Abyss.inward(level, centre, pullRadius * 0.7 * grow + 0.5, 4, -t * 0.7, 0.3);
        for (int k = 0; k < 3; k++) {
            double a = level.random.nextDouble() * Math.PI * 2, r = 2 + level.random.nextDouble() * 2.5;
            Vfx.send(level, ParticleTypes.PORTAL, centre.x, centre.y, centre.z, 0, Math.cos(a) * r, (level.random.nextDouble() - 0.5) * 2, Math.sin(a) * r, 1);
        }
        Vfx.burst(level, Abyss.BLACK, centre, 3, 0.18 + 0.12 * grow, 0.0);
        Vfx.burst(level, Abyss.DARK, centre, 2, 0.3 * grow, 0.0);
        // The accretion disc: tilted ring of motes orbiting the core.
        for (int k = 0; k < 4; k++) {
            double a = t * 0.45 + k * Math.PI / 2;
            Vec3 at = centre.add(Math.cos(a) * 0.9 * grow, Math.sin(a) * 0.25, Math.sin(a) * 0.9 * grow);
            Vfx.moving(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), k % 2 == 0 ? Abyss.PALE : Abyss.GLOW), at, new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.12));
        }
        if (t % 10 == 0) Vfx.ring(level, centre.subtract(0, 0.4, 0), Abyss.DEEP, 0.4f, 10);
        if (t % 20 == 0) {
            Vfx.sound(level, centre, SoundEvents.PORTAL_AMBIENT, 0.6f, 1.8f);
            Vfx.sound(level, centre, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.6f);
        }
    }

    private void collapse(ServerLevel level, ServerPlayer caster, Vec3 centre) {
        if (!caster.isRemoved() && caster.level() == level) {
            for (LivingEntity hit : AreaDamage.explode(level, caster, null, centre, radius, damage, 0.9, 0.45, 0, e -> true))
                Abyss.motes(level, hit.getBoundingBox().getCenter(), 6, 0.2, 0.15);
        }
        Vfx.burst(level, ParticleTypes.FLASH, centre, 1, 0, 0);
        Vfx.ring(level, centre, Abyss.PALE, radius * 0.6f, 5);
        Vfx.ring(level, centre, Abyss.GLOW, radius + 1.5f, 10);
        Vfx.ring(level, centre, Abyss.DEEP, radius + 3f, 16);
        Vfx.circle(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), Abyss.GLOW), centre, 0.4, 28, 0.5, 0.05);
        Vfx.circle(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), Abyss.PALE), centre, 0.3, 18, 0.32, 0.15);
        Vfx.circle(level, Abyss.DARK, centre, 0.5, 20, 0.35, 0.0);
        Vfx.burst(level, ParticleTypes.REVERSE_PORTAL, centre, 50, 0.3, 0.5);
        Vfx.burst(level, Abyss.BLACK, centre, 16, radius * 0.4, 0.02);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + level.random.nextDouble() * 0.5;
            Vfx.beam(level, centre, centre.add(Math.cos(a) * radius * 1.2, (level.random.nextDouble() - 0.3) * 1.5, Math.sin(a) * radius * 1.2), Abyss.GLOW, 0.06f, 5, 0.25f);
        }
        Vfx.shake(level, centre, 16, 2f, 8);
        Vfx.sound(level, centre, SoundEvents.GENERIC_EXPLODE.value(), 0.8f, 0.6f);
        Vfx.sound(level, centre, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 0.8f);
        Vfx.sound(level, centre, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1f, 0.7f);
    }

    /** Where the well opens: just short of the block under the crosshair (on top of a floor), or {@code range} blocks out. */
    public static Vec3 centre(ServerPlayer player, int range) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        BlockHitResult ray = player.level().clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ray.getType() == HitResult.Type.MISS) return ray.getLocation();
        Vec3 at = ray.getLocation().subtract(look.scale(0.8));
        return ray.getDirection() == Direction.UP ? at.add(0, 1.2, 0) : at;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.gravity_well", Settings.num(damage), Settings.num(radius), Settings.seconds(cooldown));
    }
}
