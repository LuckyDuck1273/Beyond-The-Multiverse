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
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Active: {@code hearts} absorption hearts for {@code duration} ticks, for the caster or every friend in sight within
 * {@code radius}, with a shell of particles while they last. Leaves a stronger absorption alone; does not fire if all have one.
 */
public record ShieldAbility(int hearts, int duration, float radius, int cooldown, int color) implements Ability {
    public static final MapCodec<ShieldAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("hearts", 2, 40, 4).forGetter(ShieldAbility::hearts),
            Settings.intSetting("duration", 1, 6000, 200).forGetter(ShieldAbility::duration),
            Settings.floatSetting("radius", 0f, 16f, 0f).forGetter(ShieldAbility::radius),
            Settings.intSetting("cooldown", 0, 6000, 300).forGetter(ShieldAbility::cooldown),
            Settings.colorSetting("color", 0x7FC8FF).forGetter(ShieldAbility::color)
    ).apply(i, ShieldAbility::new));

    private static final int SHELL_POINTS = 8, SHELL_INTERVAL = 4;
    // Shielded entity -> the cast whose shell it wears, so a recast takes over from the one before. Not saved.
    private static final Map<UUID, Object> SHELLS = new ConcurrentHashMap<>();

    public static boolean shielded(LivingEntity entity) {
        return SHELLS.containsKey(entity.getUUID());
    }

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.SHIELD.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        int amplifier = (hearts + 1) / 2 - 1; // each absorption level is 2 hearts
        boolean any = false;
        for (LivingEntity friend : AreaDamage.friends(player, radius)) {
            MobEffectInstance old = friend.getEffect(MobEffects.ABSORPTION);
            if (old != null && old.getAmplifier() > amplifier) continue;
            friend.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, amplifier, false, false, true), player);
            if (!friend.hasEffect(MobEffects.ABSORPTION)) continue; // another mod refused it
            Object cast = new Object();
            SHELLS.put(friend.getUUID(), cast);
            shell(friend, cast, level.getServer().getTickCount() + duration);
            any = true;
        }
        if (!any) return false;
        Vfx.ring(level, player.position(), color, Math.max(1.8f, radius), 8);
        Vfx.sound(level, player.position(), SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
        Vfx.sound(level, player.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.9f);
        return true;
    }

    /** Draws the shell and comes back until the absorption ends or is used up, then breaks it. */
    private void shell(LivingEntity entity, Object cast, long until) {
        if (SHELLS.get(entity.getUUID()) != cast) return;
        ServerLevel level = (ServerLevel) entity.level();
        Vec3 c = entity.getBoundingBox().getCenter();
        double wide = entity.getBbWidth() * 0.5 + 0.6, high = entity.getBbHeight() * 0.5 + 0.3;
        long left = until - level.getServer().getTickCount();
        if (left <= 0 || !entity.isAlive() || entity.getAbsorptionAmount() <= 0 || !entity.hasEffect(MobEffects.ABSORPTION)) {
            SHELLS.remove(entity.getUUID());
            if (entity.isRemoved()) return;
            Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), color), c, 14, wide * 0.5, 0.2);
            Vfx.sound(level, c, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.9f, 1.2f);
            return;
        }
        for (int i = 0; i < SHELL_POINTS; i++) {
            double y = level.random.nextDouble() * 2 - 1, r = Math.sqrt(1 - y * y), a = level.random.nextDouble() * Math.PI * 2;
            Vec3 at = c.add(Math.cos(a) * r * wide, y * high, Math.sin(a) * r * wide);
            for (ServerPlayer seer : level.players()) { // the wearer gets none in front of their own eyes: that close they fill the screen
                if (seer.distanceToSqr(at) < Vfx.RANGE * Vfx.RANGE && (seer != entity || at.y < seer.getEyeY() - 0.7))
                    level.sendParticles(seer, Vfx.tint(BtmParticles.VOID_MOTE.get(), color), true, at.x, at.y, at.z, 0, 0, 0, 0, 1);
            }
        }
        Scheduler.later((int) Math.min(SHELL_INTERVAL, left), () -> shell(entity, cast, until));
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.shield", Settings.num(hearts), Settings.seconds(duration), Settings.seconds(cooldown));
    }
}
