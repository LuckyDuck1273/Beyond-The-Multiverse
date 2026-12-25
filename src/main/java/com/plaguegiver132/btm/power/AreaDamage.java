package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ability damage that follows the energy blast's player rules: the caster is the damage source's entity, so vanilla's PvP
 * and team checks ({@code ServerPlayer.hurt} / {@code canHarmPlayer}) apply. Never touches blocks; fire is set on entities only.
 */
public final class AreaDamage {
    private AreaDamage() {}

    /** Whether {@code caster}'s ability may affect {@code target} at all (also for effects without damage, like igniting). */
    public static boolean canHit(ServerPlayer caster, Entity target) {
        if (!(target instanceof LivingEntity living) || target == caster || !living.isAlive() || !living.isAttackable() || target.isSpectator()) return false;
        if (target.isAlliedTo(caster) || caster.isAlliedTo(target)) return false; // team mates, the caster's tamed pets
        if (target instanceof Player p) return !p.isCreative() && caster.canHarmPlayer(p);
        return true;
    }

    /** The attacker when {@code source} is a melee hit (a mob's or player's own attack, not a projectile or spell), else null. */
    public static LivingEntity meleeAttacker(DamageSource source) {
        return source.getDirectEntity() instanceof LivingEntity attacker && source.getEntity() == attacker
                && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.PLAYER_ATTACK)) ? attacker : null;
    }

    /** The damage source: a projectile's ({@code direct} not the caster) or a spell's, both owned by the caster. */
    public static DamageSource source(ServerPlayer caster, Entity direct) {
        return direct != null && direct != caster ? caster.damageSources().mobProjectile(direct, caster) : caster.damageSources().indirectMagic(caster, caster);
    }

    /**
     * Hurts, knocks back and ignites every hittable living thing within {@code radius} of {@code centre} that it can see
     * (blocks shield). Damage falls from {@code damage} at the centre to 40% at the edge; knockback pushes away from the
     * centre ({@code push} horizontal, {@code lift} up, both scaled by falloff and knockback resistance). Returns what was hurt.
     */
    public static List<LivingEntity> explode(ServerLevel level, ServerPlayer caster, Entity direct, Vec3 centre, double radius,
                                             float damage, double push, double lift, int burnSeconds, Predicate<LivingEntity> extra) {
        List<LivingEntity> hurt = new ArrayList<>();
        DamageSource source = source(caster, direct);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(radius))) {
            Vec3 at = target.getBoundingBox().getCenter();
            double d = Math.sqrt(target.getBoundingBox().distanceToSqr(centre)); // to the hitbox: a big mob is hit by its edge
            if (d > radius || !canHit(caster, target) || !extra.test(target) || !visible(level, centre, target)) continue;
            double falloff = 1 - 0.6 * d / radius;
            if (!hit(caster, target, source, (float) (damage * falloff), burnSeconds)) continue;
            Vec3 away = at.subtract(centre).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize();
            knock(target, away.scale(push * falloff).add(0, lift * falloff, 0));
            hurt.add(target);
        }
        return hurt;
    }

    /** One hit: damage, then fire if it landed. False if the target took no damage (rules, invulnerability). */
    public static boolean hit(ServerPlayer caster, LivingEntity target, DamageSource source, float damage, int burnSeconds) {
        if (!target.hurt(source, damage)) return false;
        if (burnSeconds > 0) target.igniteForSeconds(burnSeconds);
        target.setLastHurtByPlayer(caster);
        PowerCredit.hit(target);
        return true;
    }

    /** Adds {@code velocity}, reduced by knockback resistance, and makes sure a player's client hears about it. */
    public static void knock(LivingEntity target, Vec3 velocity) {
        double keep = 1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (keep <= 0) return;
        target.push(velocity.x * keep, velocity.y * keep, velocity.z * keep);
        target.hurtMarked = true;
    }

    /** True when no block stands between {@code from} and the target's centre or eyes. */
    public static boolean visible(ServerLevel level, Vec3 from, Entity target) {
        for (Vec3 to : new Vec3[] {target.getBoundingBox().getCenter(), target.getEyePosition()}) {
            if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }
}
