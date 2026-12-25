package com.plaguegiver132.btm.power.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.Storm;
import com.plaguegiver132.btm.vfx.Scheduler;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/**
 * Active: a bolt from the sky (or the ceiling) onto the mob or block under the crosshair within {@code range} blocks, hurting
 * everything within {@code radius} ({@code damage} at the centre). Not a vanilla lightning bolt: no fire, no mob conversion,
 * no item damage, no block changes. Refused when the crosshair points at nothing in range.
 */
public record LightningBoltAbility(int range, float damage, float radius, int cooldown) implements Ability {
    public static final MapCodec<LightningBoltAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("range", 1, 64, 32).forGetter(LightningBoltAbility::range),
            Settings.floatSetting("damage", 0f, 100f, 7f).forGetter(LightningBoltAbility::damage),
            Settings.floatSetting("radius", 0.5f, 8f, 1.5f).forGetter(LightningBoltAbility::radius),
            Settings.intSetting("cooldown", 0, 6000, 60).forGetter(LightningBoltAbility::cooldown)
    ).apply(i, LightningBoltAbility::new));

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.LIGHTNING_BOLT.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        Vec3 target = Storm.target(player, range);
        if (target == null) return false;
        ServerLevel level = player.serverLevel();
        var r = level.random;
        // From high above, leaning a little, cut short by any roof over the target.
        Vec3 sky = target.add((r.nextDouble() - 0.5) * 6, 28, (r.nextDouble() - 0.5) * 6);
        Vec3 top = level.clip(new ClipContext(target.add(0, 0.5, 0), sky, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        // Lingers ~0.8s (fading over the last 40%): a 0.2-0.45s bolt was gone before anyone could see it.
        Vfx.beam(level, top, target, Storm.GLOW, 0.34f, 16, 1.4f);
        Vfx.beam(level, top, target, Storm.CORE, 0.12f, 10, 0.9f);
        // The re-strike: real lightning flickers down the same channel a moment later.
        Scheduler.later(3, () -> {
            Vfx.beam(level, top, target, Storm.GLOW, 0.2f, 12, 1.1f);
        });

        for (LivingEntity hit : AreaDamage.explode(level, player, null, target.add(0, 0.4, 0), radius, damage, 0.35, 0.3, 0, e -> true))
            Storm.sparks(level, hit.getBoundingBox().getCenter(), 6, 0.25);

        Vec3 at = target.add(0, 0.2, 0);
        Storm.sparks(level, at, 22, 0.45);
        Storm.groundArcs(level, target, 6, radius + 1.5, 6);
        Vfx.ring(level, target, Storm.CORE, radius * 0.9f, 5);
        Vfx.ring(level, target, Storm.GLOW, radius + 1.8f, 11);
        Vfx.burst(level, ParticleTypes.SMOKE, at, 8, 0.3, 0.03);
        Vfx.shake(level, target, 12, 1.4f, 6);
        Vfx.sound(level, target, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.4f, 1.1f);
        Vfx.sound(level, target, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.45f, 1.8f);
        Vfx.sound(level, target, SoundEvents.FIREWORK_ROCKET_BLAST, 1f, 0.6f);
        Vfx.sound(level, player.getEyePosition(), SoundEvents.TRIDENT_THUNDER.value(), 0.35f, 1.6f);
        return true;
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.lightning_bolt", Settings.num(damage), Settings.num(radius), Settings.seconds(cooldown));
    }
}
