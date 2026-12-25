package com.plaguegiver132.btm.power.ability;

import java.util.List;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Active: heals the caster, or every friend in sight within {@code radius}, for {@code amount} health: at once, or spread
 * over {@code duration} ticks in one part a second. Does not fire when none of them is hurt.
 */
public record HealAbility(float amount, int duration, float radius, int cooldown, int color) implements Ability {
    public static final MapCodec<HealAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("amount", 0.5f, 100f, 6f).forGetter(HealAbility::amount),
            Settings.intSetting("duration", 0, 1200, 0).forGetter(HealAbility::duration),
            Settings.floatSetting("radius", 0f, 16f, 0f).forGetter(HealAbility::radius),
            Settings.intSetting("cooldown", 0, 6000, 200).forGetter(HealAbility::cooldown),
            Settings.colorSetting("color", 0x5BE07A).forGetter(HealAbility::color)
    ).apply(i, HealAbility::new));

    private record Link(UUID caster, UUID target) {}

    // Who heals whom over time -> the cast doing it, so a recast takes over from the one before. Not saved.
    private static final Map<Link, Object> HEALING = new ConcurrentHashMap<>();

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.HEAL.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<LivingEntity> friends = AreaDamage.friends(player, radius);
        if (friends.stream().noneMatch(HealAbility::hurt)) return false;
        for (LivingEntity friend : friends) {
            if (duration == 0) heal(level, friend, amount);
            else healOverTime(level, new Link(player.getUUID(), friend.getUUID()), friend);
        }
        Vfx.ring(level, player.position(), color, Math.max(1.5f, radius), 10);
        Vfx.circle(level, Vfx.tint(BtmParticles.EMBER.get(), color), player.position().add(0, 0.2, 0), 0.8, 14, 0.02, 0.1);
        Vfx.sound(level, player.position(), SoundEvents.BEACON_POWER_SELECT, 0.7f, 1.7f);
        return true;
    }

    private static boolean hurt(LivingEntity entity) {
        return entity.getHealth() < entity.getMaxHealth();
    }

    private void healOverTime(ServerLevel level, Link link, LivingEntity target) {
        Object cast = new Object();
        HEALING.put(link, cast);
        int parts = Mth.positiveCeilDiv(duration, 20);
        for (int i = 1; i <= parts; i++) {
            boolean last = i == parts;
            Scheduler.later(Math.min(i * 20, duration), () -> {
                if (HEALING.get(link) != cast) return;
                boolean gone = !target.isAlive() || target.isRemoved() || target.level() != level;
                if (gone || last) HEALING.remove(link);
                if (!gone) heal(level, target, amount / parts);
            });
        }
    }

    private void heal(ServerLevel level, LivingEntity target, float health) {
        if (!hurt(target)) return;
        target.heal(health);
        Vfx.burst(level, Vfx.tint(BtmParticles.EMBER.get(), color), target.getBoundingBox().getCenter(), 10, target.getBbWidth() * 0.6, 0.04);
        Vfx.sound(level, target.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.4f);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.heal", Settings.num(amount), Settings.seconds(cooldown));
    }
}
