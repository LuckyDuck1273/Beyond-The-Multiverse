package com.plaguegiver132.btm.power.ability;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.Storm;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Active: an arc from the hand to the nearest mob within {@code range} blocks and {@code angle} degrees of the crosshair, then
 * on to up to {@code hops} more, each the nearest not yet hit within {@code hop_range} blocks of the last (never through
 * walls). {@code damage} to each, one hop every 2 ticks. Refused when nothing is in the cone.
 */
public record ChainLightningAbility(int range, float angle, int hops, float hopRange, float damage, int cooldown) implements Ability {
    public static final MapCodec<ChainLightningAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("range", 1, 48, 12).forGetter(ChainLightningAbility::range),
            Settings.floatSetting("angle", 1f, 90f, 35f).forGetter(ChainLightningAbility::angle),
            Settings.intSetting("hops", 0, 16, 4).forGetter(ChainLightningAbility::hops),
            Settings.floatSetting("hop_range", 1f, 24f, 6f).forGetter(ChainLightningAbility::hopRange),
            Settings.floatSetting("damage", 0f, 100f, 5f).forGetter(ChainLightningAbility::damage),
            Settings.intSetting("cooldown", 0, 6000, 120).forGetter(ChainLightningAbility::cooldown)
    ).apply(i, ChainLightningAbility::new));

    private static final int HOP_TICKS = 2;

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.CHAIN_LIGHTNING.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        List<LivingEntity> chain = chain(player);
        if (chain.isEmpty()) return false;
        ServerLevel level = player.serverLevel();
        DamageSource source = AreaDamage.source(player, null);
        Vec3 hand = Storm.hand(player);
        Storm.sparks(level, hand, 8, 0.2);
        Vfx.sound(level, hand, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6f, 1.9f);
        Vfx.sound(level, hand, SoundEvents.TRIDENT_THUNDER.value(), 0.3f, 2f);
        Scheduler.repeat(HOP_TICKS, chain.size(), n -> {
            LivingEntity target = chain.get(n);
            Vec3 from = n == 0 ? Storm.hand(player) : chain.get(n - 1).getBoundingBox().getCenter(), to = target.getBoundingBox().getCenter();
            Vfx.beam(level, from, to, Storm.GLOW, 0.13f, 16, 0.45f);
            Vfx.beam(level, from, to, Storm.CORE, 0.05f, 10, 0.3f);
            Storm.sparks(level, to, 10, 0.3);
            Vfx.sound(level, to, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5f, 1.4f + n * 0.12f);
            Vfx.sound(level, to, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.6f, 1.2f + n * 0.1f);
            if (player.isRemoved() || target.level() != level || !AreaDamage.canHit(player, target)) return;
            if (AreaDamage.hit(player, target, source, damage, 0))
                AreaDamage.knock(target, to.subtract(from).multiply(1, 0, 1).normalize().scale(0.25).add(0, 0.15, 0));
        });
        return true;
    }

    /** Who gets hit, in order: the first in the cone, then each nearest unhit neighbour. Empty when the cone is empty. */
    public List<LivingEntity> chain(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        double cos = Math.cos(Math.toRadians(angle));
        List<LivingEntity> chain = new ArrayList<>();
        LivingEntity next = level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(range), e -> {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            return AreaDamage.canHit(player, e) && to.length() <= range && to.normalize().dot(look) >= cos && AreaDamage.visible(level, eye, e);
        }).stream().min(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceToSqr(eye))).orElse(null);
        while (next != null) {
            chain.add(next);
            if (chain.size() > hops) break;
            Vec3 at = next.getBoundingBox().getCenter();
            next = level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(hopRange), e -> !chain.contains(e)
                    && AreaDamage.canHit(player, e) && e.getBoundingBox().getCenter().distanceTo(at) <= hopRange && AreaDamage.visible(level, at, e))
                    .stream().min(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceToSqr(at))).orElse(null);
        }
        return chain;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.chain_lightning", Settings.num(damage), Settings.num(hops + 1), Settings.seconds(cooldown));
    }
}
