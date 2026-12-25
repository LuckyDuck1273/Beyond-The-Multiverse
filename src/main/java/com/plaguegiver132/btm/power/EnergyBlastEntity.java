package com.plaguegiver132.btm.power;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.EnergyBlastAbility;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.EventHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The energy blast: straight, gravity-free; hurts the first living thing it meets (not its shooter) and stops at blocks. */
public class EnergyBlastEntity extends Projectile implements GeoEntity {
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("animation.energy_blast.spin");
    protected static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(EnergyBlastEntity.class, EntityDataSerializers.INT);

    protected float damage;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    static final double HAND_SIDE = 0.35, HAND_DROP = 0.3; // blocks right of and below the eyes
    protected int maxTicks; // 0 for a blast not made by fire() (e.g. /summon): it vanishes at once
    private final PowerCredit.Credit credit = PowerCredit.current(); // the ability that fired it: its hits and kills earn mastery

    public EnergyBlastEntity(EntityType<? extends EnergyBlastEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    // Projectile keeps Entity's small-box render distance (~19 blocks for this orb); match ThrowableProjectile instead.
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double r = getBoundingBox().getSize() * 4.0;
        if (Double.isNaN(r)) r = 4.0;
        r *= 64.0 * getViewScale();
        return distance < r * r;
    }

    public static EnergyBlastEntity fire(ServerPlayer owner, EnergyBlastAbility ability) {
        EnergyBlastEntity blast = new EnergyBlastEntity(BeyondTheMultiverse.ENERGY_BLAST.get(), owner.level());
        blast.damage = ability.damage();
        blast.entityData.set(COLOR, ability.color());
        launch(blast, owner, ability.speed(), ability.range());
        owner.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.5f, 1f);
        return blast;
    }

    /** Aims {@code blast} from {@code owner}'s hand at what they look at, sets its life from {@code range}, and adds it to the level. */
    protected static <T extends EnergyBlastEntity> T launch(T blast, ServerPlayer owner, float speed, int range) {
        blast.setOwner(owner);
        blast.maxTicks = (int) Math.ceil(range / speed);
        // Fired from the eyes straight along the look it sits on the camera's centre ray: behind the head in
        // third person, a dot on the crosshair in first. Start beside the main hand and converge on what's aimed at.
        Vec3 eye = owner.getEyePosition();
        Vec3 look = owner.getLookAngle();
        Vec3 aim = owner.level().clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation();
        EntityHitResult mob = ProjectileUtil.getEntityHitResult(owner, eye, aim, owner.getBoundingBox().expandTowards(aim.subtract(eye)).inflate(1),
                e -> !e.isSpectator() && e.isPickable(), eye.distanceToSqr(aim));
        if (mob != null) aim = mob.getLocation();
        Vec3 right = Vec3.directionFromRotation(0, owner.getYRot() + (owner.getMainArm() == HumanoidArm.LEFT ? -90 : 90));
        Vec3 start = eye.add(right.scale(HAND_SIDE)).add(right.cross(look).scale(-HAND_DROP));
        // Too close to aim from the side, or the hand is inside a wall: fire from the eyes as before.
        if (eye.distanceToSqr(aim) < 4 || owner.level().clip(new ClipContext(eye, start, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() != HitResult.Type.MISS)
            start = eye;
        Vec3 dir = start == eye ? look : aim.subtract(start).normalize();
        blast.setPos(start.x, start.y - blast.getBbHeight() / 2, start.z);
        blast.setDeltaMovement(dir.scale(speed));
        blast.setYRot(owner.getYRot());
        blast.setXRot(owner.getXRot());
        owner.level().addFreshEntity(blast);
        return blast;
    }

    /** 0xRRGGBB. */
    public int color() {
        return entityData.get(COLOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, 0xFFFFFF);
    }

    @Override
    public void tick() {
        PowerCredit.run(credit, this::fly);
    }

    private void fly() {
        super.tick();
        if (!level().isClientSide && tickCount > maxTicks) {
            discard();
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hit)) hitTargetOrDeflectSelf(hit);
        if (isRemoved()) return;
        // The trail goes where the orb was, not where it is: opaque dust drawn on the orb hid it.
        if (tickCount > 1) trail(); // not on the first tick: that would be in the shooter's eyes
        setPos(position().add(getDeltaMovement()));
        updateRotation();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        // A part (ender dragon) passes its damage to its parent.
        return (target instanceof LivingEntity || target instanceof PartEntity<?>) && target != getOwner() && super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide) return;
        LivingEntity owner = getOwner() instanceof LivingEntity living ? living : null;
        Entity target = result.getEntity() instanceof PartEntity<?> part ? part.getParent() : result.getEntity();
        if (result.getEntity().hurt(damageSources().mobProjectile(this, owner), damage) && target instanceof LivingEntity living) PowerCredit.hit(living);
        impact();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide) impact();
    }

    /** Each tick before it moves, from the second tick, on both sides. */
    protected void trail() {
        if (level() instanceof ServerLevel server) server.sendParticles(dust(1f), getX(), getY() + getBbHeight() / 2, getZ(), 2, 0.05, 0.05, 0.05, 0);
    }

    /** Server side, when it hits a block or (after onHitEntity's damage) an entity. Must discard. */
    protected void impact() {
        ((ServerLevel) level()).sendParticles(dust(1.5f), getX(), getY() + getBbHeight() / 2, getZ(), 16, 0.25, 0.25, 0.25, 0);
        discard();
    }

    private DustParticleOptions dust(float scale) {
        return new DustParticleOptions(Vec3.fromRGB24(color()).toVector3f(), scale);
    }

    protected RawAnimation spin() {
        return SPIN;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(spin())));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
