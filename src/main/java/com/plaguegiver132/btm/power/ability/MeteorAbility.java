package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.FireballEntity;
import com.plaguegiver132.btm.power.MeteorEntity;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Active: marks the ground under the crosshair (within {@code range} blocks; refused if nothing is in range) with a pulsing
 * ring and a pillar of light for {@code delay} ticks, then a meteor falls on it: {@code damage} at the centre within
 * {@code radius}, a big shockwave and burning for {@code burn} seconds. Never breaks blocks.
 */
public record MeteorAbility(int range, float radius, float damage, int burn, int delay, int cooldown) implements Ability {
    public static final MapCodec<MeteorAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("range", 1, 64, 30).forGetter(MeteorAbility::range),
            Settings.floatSetting("radius", 1f, 12f, 4f).forGetter(MeteorAbility::radius),
            Settings.floatSetting("damage", 0f, 100f, 10f).forGetter(MeteorAbility::damage),
            Settings.intSetting("burn", 0, 60, 5).forGetter(MeteorAbility::burn),
            Settings.intSetting("delay", 1, 100, 20).forGetter(MeteorAbility::delay),
            Settings.intSetting("cooldown", 0, 6000, 400).forGetter(MeteorAbility::cooldown)
    ).apply(i, MeteorAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.METEOR.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        Vec3 target = target(player, range);
        if (target == null) return false;
        ServerLevel level = player.serverLevel();
        Vfx.beam(level, target.add(0, 24, 0), target, FireballEntity.OUTER, 0.18f, delay + 4, 0);
        Vfx.sound(level, target, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.5f, 0.6f);
        Vfx.sound(level, player.getEyePosition(), SoundEvents.FIRECHARGE_USE, 0.8f, 0.5f);
        Scheduler.repeat(5, Math.max(1, delay / 5), n -> {
            Vfx.ring(level, target, n % 2 == 0 ? FireballEntity.CORE : FireballEntity.OUTER, radius * 0.8f, 6);
            Vfx.circle(level, Vfx.tint(BtmParticles.EMBER.get(), FireballEntity.CORE), target.add(0, 0.1, 0), radius * 0.8, 16, -0.05, 0.06);
        });
        Scheduler.later(delay, () -> {
                if (!player.isRemoved() && player.level() == level) MeteorEntity.fall(player, target, this);
            else MeteorEntity.explosion(level, target, radius); // the caster left: still land the visuals, without an owner to deal damage
        });
        return true;
    }

    /** The point on the ground under the crosshair within {@code range}, or null when the look ray hits nothing. */
    public static Vec3 target(ServerPlayer player, int range) {
        Vec3 eye = player.getEyePosition();
        BlockHitResult ray = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        if (ray.getType() == HitResult.Type.MISS) return null;
        // Step out of the face that was hit, then drop to the ground below (for walls and ceilings).
        Vec3 out = ray.getLocation().add(Vec3.atLowerCornerOf(ray.getDirection().getNormal()).scale(0.1));
        BlockHitResult down = player.level().clip(new ClipContext(out, out.subtract(0, 16, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        return down.getType() == HitResult.Type.MISS ? out : down.getLocation();
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.meteor", Settings.num(damage), Settings.num(radius), Settings.seconds(cooldown));
    }
}
