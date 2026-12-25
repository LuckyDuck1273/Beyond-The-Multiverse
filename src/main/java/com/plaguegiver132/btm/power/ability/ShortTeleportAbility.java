package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.level.ServerPlayer;

/** Active: teleports up to {@code distance} blocks along the player's look. */
public record ShortTeleportAbility(int distance, int cooldown) implements Ability {
    public static final MapCodec<ShortTeleportAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("distance", 1, 64, 8).forGetter(ShortTeleportAbility::distance),
            Settings.intSetting("cooldown", 0, 6000, 60).forGetter(ShortTeleportAbility::cooldown)
    ).apply(i, ShortTeleportAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.SHORT_TELEPORT.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        Vec3 feet = destination(player, distance);
        if (feet == null) return false;
        player.stopRiding();
        player.teleportTo(feet.x, feet.y, feet.z);
        player.resetFallDistance();
        player.level().playSound(null, feet.x, feet.y, feet.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
        return true;
    }

    /**
     * Where a safe teleport of up to {@code distance} blocks along the look lands (feet position), or null. Lands with the
     * eyes where the look ray stops (walls, ceilings), or with the feet there when the ray hit the top of a floor, backed off
     * along the ray until the hitbox fits; null under 1 block. Stops at fluid surfaces. Shared by blink-style abilities.
     */
    public static Vec3 destination(ServerPlayer player, double distance) {
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        BlockHitResult ray = player.level().clip(new ClipContext(eye, eye.add(look.scale(distance)), ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, player));
        Vec3 hit = ray.getLocation();
        boolean floor = ray.getType() == HitResult.Type.BLOCK && ray.getDirection() == Direction.UP;
        Vec3 eyeOffset = new Vec3(0, player.getEyeHeight(), 0);
        Vec3 start = player.position();
        double along = hit.distanceTo(eye);
        Vec3 feet = null;
        for (double back = 0; back <= along && feet == null; back += 0.25) {
            Vec3 point = hit.subtract(look.scale(back));
            feet = fits(player, start, point.subtract(eyeOffset));
            if (feet == null && floor) feet = fits(player, start, point.add(0, 1e-4, 0));
        }
        return feet == null || feet.distanceTo(start) < 1 ? null : feet;
    }

    private static Vec3 fits(ServerPlayer player, Vec3 start, Vec3 feet) {
        return player.level().noCollision(player, player.getBoundingBox().move(feet.subtract(start))) ? feet : null;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.short_teleport", Settings.num(distance), Settings.seconds(cooldown));
    }
}
