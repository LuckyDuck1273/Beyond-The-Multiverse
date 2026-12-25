package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Abyss;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Active: steps through the void up to {@code distance} blocks towards the crosshair, landing safely like a blink (stops
 * at walls, never inside blocks). A rift tears open where the player left and where they arrive.
 */
public record VoidStepAbility(int distance, int cooldown) implements Ability {
    public static final MapCodec<VoidStepAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("distance", 1, 64, 12).forGetter(VoidStepAbility::distance),
            Settings.intSetting("cooldown", 0, 6000, 60).forGetter(VoidStepAbility::cooldown)
    ).apply(i, VoidStepAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.VOID_STEP.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        Vec3 to = ShortTeleportAbility.destination(player, distance);
        if (to == null) return false;
        ServerLevel level = player.serverLevel();
        Vec3 from = player.position();
        tear(level, from);
        player.stopRiding();
        player.teleportTo(to.x, to.y, to.z);
        player.resetFallDistance();
        Vfx.fovKick(player, 0.1f, 8);
        tear(level, to);

        // A streak of motes through the gap, drifting back towards where the player left.
        Vec3 dir = to.subtract(from).normalize();
        Vec3 a = from.add(0, 1, 0), b = to.add(0, 1, 0);
        int n = Math.max(2, (int) (a.distanceTo(b) / 0.6));
        for (int k = 0; k <= n; k++)
            Vfx.moving(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), k % 3 == 0 ? Abyss.PALE : Abyss.GLOW), a.lerp(b, k / (double) n), dir.scale(-0.04));
        Vfx.circle(level, Abyss.DARK, to.add(0, 0.1, 0), 0.4, 12, 0.2, 0.02);
        Vfx.ring(level, to, Abyss.GLOW, 2f, 7);
        Vfx.ring(level, from, Abyss.DEEP, 1.4f, 6);

        Vfx.sound(level, from, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.6f);
        Vfx.sound(level, from, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f, 0.8f);
        Vfx.sound(level, to, SoundEvents.CHORUS_FRUIT_TELEPORT, 0.9f, 0.7f);
        Vfx.sound(level, to, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.6f, 0.6f);
        return true;
    }

    /** A rift that crackles for a moment and keeps sucking motes in while it closes. */
    private static void tear(ServerLevel level, Vec3 feet) {
        Abyss.rift(level, feet, 2.1, 14);
        Abyss.motes(level, feet.add(0, 1, 0), 10, 0.35, 0.12);
        Vec3 mid = feet.add(0, 1.1, 0);
        Scheduler.repeat(2, 5, n -> Abyss.inward(level, mid, 1.4 - n * 0.15, 5, n * 3, 0.12));
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.void_step", Settings.num(distance), Settings.seconds(cooldown));
    }
}
