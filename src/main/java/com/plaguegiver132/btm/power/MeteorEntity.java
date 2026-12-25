package com.plaguegiver132.btm.power;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.MeteorAbility;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The Meteor ability's falling rock: flies straight at its target and explodes there (or at the first block in the way). Never breaks blocks. */
public class MeteorEntity extends Projectile implements GeoEntity {
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("animation.fireball.spin");
    public static final double SPEED = 1.9;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Vec3 target = Vec3.ZERO;
    private float damage, radius;
    private int burn, maxTicks; // maxTicks 0 for one not made by fall() (e.g. /summon): it vanishes at once
    private final PowerCredit.Credit credit = PowerCredit.current(); // the ability that dropped it: its hits and kills earn mastery

    public MeteorEntity(EntityType<? extends MeteorEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    /** Drops a meteor on {@code target} from high up behind the caster, at an angle. */
    public static MeteorEntity fall(ServerPlayer owner, Vec3 target, MeteorAbility ability) {
        MeteorEntity meteor = new MeteorEntity(BeyondTheMultiverse.METEOR.get(), owner.level());
        meteor.setOwner(owner);
        meteor.target = target;
        meteor.damage = ability.damage();
        meteor.radius = ability.radius();
        meteor.burn = ability.burn();
        Vec3 back = owner.getLookAngle().multiply(-1, 0, -1);
        back = back.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : back.normalize();
        Vec3 start = target.add(back.scale(14)).add(0, 26, 0);
        Vec3 velocity = target.subtract(start).normalize().scale(SPEED);
        meteor.maxTicks = (int) Math.ceil(start.distanceTo(target) / SPEED) + 5;
        meteor.setPos(start);
        meteor.setDeltaMovement(velocity);
        owner.level().addFreshEntity(meteor);
        Vfx.sound((ServerLevel) owner.level(), start, SoundEvents.BLAZE_SHOOT, 3f, 0.4f);
        return meteor;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        PowerCredit.run(credit, this::fly);
    }

    private void fly() {
        super.tick();
        Vec3 pos = position(), v = getDeltaMovement(), next = pos.add(v);
        if (level().isClientSide) {
            trail(pos, v);
            setPos(next);
            return;
        }
        if (tickCount > maxTicks) {
            discard();
            return;
        }
        HitResult hit = level().clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() != HitResult.Type.MISS || pos.distanceTo(target) <= SPEED) {
            impact(hit.getType() != HitResult.Type.MISS ? hit.getLocation() : target);
            return;
        }
        setPos(next);
    }

    // Client side: a thick column of fire and smoke behind it, embers flung off.
    private void trail(Vec3 pos, Vec3 v) {
        var r = random;
        Vec3 c = pos.add(0, getBbHeight() / 2, 0);
        for (int i = 0; i < 6; i++) {
            Vec3 p = c.subtract(v.scale(r.nextDouble())).add(r.nextGaussian() * 0.35, r.nextGaussian() * 0.35, r.nextGaussian() * 0.35);
            level().addParticle(Vfx.tint(BtmParticles.FLAME.get(), i < 2 ? FireballEntity.CORE : i < 4 ? FireballEntity.OUTER : FireballEntity.DEEP),
                    p.x, p.y, p.z, -v.x * 0.05, -v.y * 0.05, -v.z * 0.05);
        }
        for (int i = 0; i < 3; i++)
            level().addParticle(Vfx.tint(BtmParticles.EMBER.get(), FireballEntity.OUTER), c.x, c.y, c.z, r.nextGaussian() * 0.15, r.nextGaussian() * 0.15, r.nextGaussian() * 0.15);
        level().addParticle(ParticleTypes.LARGE_SMOKE, c.x - v.x * 1.5, c.y - v.y * 1.5, c.z - v.z * 1.5, 0, 0.02, 0);
        if (tickCount % 3 == 0) level().addParticle(ParticleTypes.LAVA, c.x, c.y, c.z, 0, 0, 0);
    }

    private void impact(Vec3 at) {
        ServerLevel level = (ServerLevel) level();
        Vec3 c = at.add(0, 0.3, 0);
        if (getOwner() instanceof ServerPlayer owner) AreaDamage.explode(level, owner, this, c, radius, damage, 1.4, 0.7, burn, e -> true);
        explosion(level, at, radius);
        discard();
    }

    /** The meteor's blast: flash, vanilla explosion cloud, three shockwave rings, a wave of ground fire, debris, shake. */
    public static void explosion(ServerLevel level, Vec3 at, float radius) {
        Vec3 c = at.add(0, 0.6, 0);
        Vfx.burst(level, ParticleTypes.FLASH, c, 1, 0, 0);
        Vfx.burst(level, ParticleTypes.EXPLOSION_EMITTER, c, 1, 0, 0);
        Vfx.ring(level, at, FireballEntity.CORE, radius * 0.9f, 6);
        Vfx.ring(level, at, FireballEntity.OUTER, radius * 2f, 12);
        Vfx.ring(level, at, FireballEntity.DEEP, radius * 3f, 22);
        Vfx.circle(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.OUTER), at.add(0, 0.2, 0), 1.2, 36, 0.38, 0.03);
        Vfx.circle(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.CORE), at.add(0, 0.4, 0), 0.8, 20, 0.25, 0.06);
        Vfx.burst(level, Vfx.tint(BtmParticles.FLAME.get(), FireballEntity.CORE), c, 30, radius * 0.3, 0.12);
        Vfx.burst(level, Vfx.tint(BtmParticles.EMBER.get(), FireballEntity.OUTER), c, 50, 0.6, 0.55);
        Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), FireballEntity.CORE), c, 24, 0.4, 0.8);
        Vfx.burst(level, ParticleTypes.LARGE_SMOKE, c, 24, radius * 0.4, 0.08);
        Vfx.burst(level, ParticleTypes.LAVA, c, 12, 0.6, 0);
        Vfx.shake(level, at, 28, 3.5f, 18);
        Vfx.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 3f, 0.6f);
        Vfx.sound(level, at, SoundEvents.DRAGON_FIREBALL_EXPLODE, 2f, 0.8f);
        Vfx.sound(level, at, SoundEvents.FIRECHARGE_USE, 2f, 0.5f);
        Vfx.sound(level, at, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f, 0.6f);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(SPIN)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
