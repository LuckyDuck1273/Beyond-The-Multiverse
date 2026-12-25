package com.plaguegiver132.btm.power;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.FireballAbility;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.RawAnimation;

/** The Pyromancer's fireball: an energy blast that bursts into an area of fire on whatever it hits. */
public class FireballEntity extends EnergyBlastEntity {
    public static final int CORE = 0xFFD34D, OUTER = 0xFF7A1A, DEEP = 0xD83A0A;
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("animation.fireball.spin");

    private float radius;
    private int burn;

    public FireballEntity(EntityType<? extends FireballEntity> type, Level level) {
        super(type, level);
    }

    public static FireballEntity fire(ServerPlayer owner, FireballAbility ability) {
        FireballEntity ball = new FireballEntity(BeyondTheMultiverse.FIREBALL.get(), owner.level());
        ball.damage = ability.damage();
        ball.radius = ability.radius();
        ball.burn = ability.burn();
        launch(ball, owner, ability.speed(), ability.range());
        ServerLevel level = owner.serverLevel();
        Vec3 at = owner.getEyePosition();
        Vfx.sound(level, at, SoundEvents.BLAZE_SHOOT, 0.8f, 0.9f);
        Vfx.sound(level, at, SoundEvents.FIRECHARGE_USE, 0.6f, 1.3f);
        return ball;
    }

    @Override
    protected RawAnimation spin() {
        return SPIN;
    }

    // Client side, so every watcher sees it without network traffic: a hot core of flames, embers shed behind, smoke wisps.
    @Override
    protected void trail() {
        if (!level().isClientSide) return;
        Vec3 c = getBoundingBox().getCenter(), v = getDeltaMovement();
        var r = random;
        for (int i = 0; i < 3; i++) {
            Vec3 p = c.subtract(v.scale(r.nextDouble() * 0.8));
            level().addParticle(Vfx.tint(BtmParticles.FLAME.get(), i == 0 ? CORE : OUTER), p.x + r.nextGaussian() * 0.08, p.y + r.nextGaussian() * 0.08, p.z + r.nextGaussian() * 0.08,
                    v.x * 0.1, v.y * 0.1 + 0.01, v.z * 0.1);
        }
        for (int i = 0; i < 2; i++) {
            level().addParticle(Vfx.tint(BtmParticles.EMBER.get(), OUTER), c.x, c.y, c.z,
                    -v.x * 0.05 + r.nextGaussian() * 0.04, r.nextGaussian() * 0.04 + 0.02, -v.z * 0.05 + r.nextGaussian() * 0.04);
        }
        if (tickCount % 2 == 0) level().addParticle(ParticleTypes.SMOKE, c.x - v.x, c.y - v.y, c.z - v.z, 0, 0.02, 0);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        // No separate hit damage: the burst is centred on the point hit, so what was hit takes it at full strength.
        if (!level().isClientSide) burstAt(result.getLocation());
    }

    @Override
    protected void impact() {
        burstAt(getBoundingBox().getCenter().subtract(getDeltaMovement().normalize().scale(0.2))); // just outside a hit wall
    }

    private void burstAt(Vec3 c) {
        ServerLevel level = (ServerLevel) level();
        if (getOwner() instanceof ServerPlayer owner)
            AreaDamage.explode(level, owner, this, c, radius, damage, 0.7, 0.35, burn, e -> true);
        burst(level, c, radius);
        discard();
    }

    /** The fiery burst: a flash, a ground ring, a ball of flame, flying embers and sparks, smoke; boom and crackle. */
    public static void burst(ServerLevel level, Vec3 c, float radius) {
        Vfx.burst(level, ParticleTypes.FLASH, c, 1, 0, 0);
        Vfx.ring(level, c.subtract(0, 0.4, 0), OUTER, radius * 1.3f, 9);
        Vfx.burst(level, Vfx.tint(BtmParticles.FLAME.get(), CORE), c, 18, radius * 0.25, 0.06);
        Vfx.burst(level, Vfx.tint(BtmParticles.FLAME.get(), OUTER), c, 22, radius * 0.4, 0.1);
        Vfx.burst(level, Vfx.tint(BtmParticles.EMBER.get(), OUTER), c, 30, 0.3, 0.28);
        Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), CORE), c, 14, 0.2, 0.45);
        Vfx.burst(level, ParticleTypes.LARGE_SMOKE, c, 8, radius * 0.3, 0.03);
        Vfx.burst(level, ParticleTypes.LAVA, c, 5, 0.3, 0);
        Vfx.sound(level, c, SoundEvents.GENERIC_EXPLODE.value(), 0.7f, 1.5f);
        Vfx.sound(level, c, SoundEvents.FIRECHARGE_USE, 1f, 0.7f);
        Vfx.sound(level, c, SoundEvents.FIRE_AMBIENT, 1.2f, 1.2f);
    }
}
