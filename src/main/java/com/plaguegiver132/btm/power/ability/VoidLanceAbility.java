package com.plaguegiver132.btm.power.ability;

import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Abyss;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.Storm;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Active: a piercing beam from the hand, {@code length} blocks along the look or until a block, dealing {@code damage}
 * to every living thing along it. A dark core with violet edges that lingers 0.7s and fades.
 */
public record VoidLanceAbility(int length, float damage, int cooldown) implements Ability {
    public static final MapCodec<VoidLanceAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("length", 1, 64, 24).forGetter(VoidLanceAbility::length),
            Settings.floatSetting("damage", 0f, 100f, 8f).forGetter(VoidLanceAbility::damage),
            Settings.intSetting("cooldown", 0, 6000, 100).forGetter(VoidLanceAbility::cooldown)
    ).apply(i, VoidLanceAbility::new));

    private static final int TICKS = 14;

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.VOID_LANCE.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        BlockHitResult ray = level.clip(new ClipContext(eye, eye.add(look.scale(length)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = ray.getLocation(), hand = Storm.hand(player);
        DamageSource source = AreaDamage.source(player, null);
        for (LivingEntity target : pierced(player, eye, end)) {
            if (!AreaDamage.hit(player, target, source, damage, 0)) continue;
            AreaDamage.knock(target, look.multiply(1, 0, 1).scale(0.3).add(0, 0.1, 0));
            Vec3 c = target.getBoundingBox().getCenter();
            Abyss.motes(level, c, 8, 0.25, 0.15);
            Vfx.burst(level, Abyss.DARK, c, 6, 0.2, 0.02);
        }

        // Violet edges and white-hot glow, a dark core drawn over the middle, and a helix of motes winding round it.
        Vfx.beam(level, hand, end, Abyss.GLOW, 0.32f, TICKS, 0);
        Vfx.beam(level, hand, end, Abyss.PALE, 0.08f, TICKS - 2, 0.08f);
        Vfx.darkBeam(level, hand, end, Abyss.DEEP, 0.2f, TICKS);
        Vec3 dir = end.subtract(hand);
        double len = dir.length();
        dir = dir.normalize();
        Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(dir);
        for (double t = 0.5; t < len; t += 0.45) {
            double a = t * 2.2;
            Vec3 off = side.scale(Math.cos(a) * 0.35).add(up.scale(Math.sin(a) * 0.35));
            Vfx.moving(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), ((int) (t / 0.45)) % 3 == 0 ? Abyss.PALE : Abyss.GLOW), hand.add(dir.scale(t)).add(off), off.scale(0.06));
        }
        Abyss.motes(level, hand, 6, 0.08, 0.08);
        if (ray.getType() == HitResult.Type.BLOCK) {
            Vec3 face = Vec3.atLowerCornerOf(ray.getDirection().getNormal());
            Abyss.motes(level, end, 14, 0.2, 0.2);
            Vfx.burst(level, ParticleTypes.REVERSE_PORTAL, end.add(face.scale(0.2)), 20, 0.15, 0.25);
            Vfx.burst(level, Abyss.BLACK, end.add(face.scale(0.15)), 8, 0.2, 0.01);
            Vfx.burst(level, ParticleTypes.FLASH, end.add(face.scale(0.1)), 1, 0, 0);
        }

        Vfx.sound(level, hand, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 1.6f);
        Vfx.sound(level, hand, SoundEvents.ILLUSIONER_CAST_SPELL, 1f, 0.6f);
        Vfx.sound(level, end, SoundEvents.END_PORTAL_FRAME_FILL, 1f, 0.6f);
        Vfx.sound(level, end, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 0.5f);
        return true;
    }

    /** Every living thing the segment {@code from}..{@code to} passes through that the caster may hit. */
    public static List<LivingEntity> pierced(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, to).inflate(1),
                e -> AreaDamage.canHit(player, e) && (e.getBoundingBox().inflate(0.3).clip(from, to).isPresent() || e.getBoundingBox().contains(from)));
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.void_lance", Settings.num(damage), Settings.num(length), Settings.seconds(cooldown));
    }
}
