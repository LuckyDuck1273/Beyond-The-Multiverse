package com.plaguegiver132.btm.portal;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.travel.TravelService;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A portal opened by the Portal Device. Its age drives everything: it opens over {@link #OPEN_TICKS}, sends every
 * player who touches it once until {@link #CLOSE_AT}, closes, and is removed at {@link #REMOVE_AT}. Never saved.
 */
public class PortalEntity extends Entity implements GeoEntity, IEntityWithComplexSpawn {
    public static final int OPEN_TICKS = 20;
    public static final int CLOSE_AT = 200;
    public static final int REMOVE_AT = 220;

    private static final RawAnimation OPEN = RawAnimation.begin().thenPlay("animation.portal.open");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.portal.idle");
    private static final RawAnimation CLOSE = RawAnimation.begin().thenPlayAndHold("animation.portal.close");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    // Server only.
    private ResourceKey<Level> destination;
    private final Set<UUID> travelled = new HashSet<>();

    public PortalEntity(EntityType<? extends PortalEntity> type, Level level) {
        super(type, level);
    }

    /** Opens a portal to {@code dim} in front of {@code owner}, facing them; null if the level refused it. */
    @Nullable
    public static PortalEntity open(ServerPlayer owner, ResourceKey<Level> dim) {
        PortalEntity portal = new PortalEntity(BeyondTheMultiverse.PORTAL.get(), owner.level());
        Vec3 pos = PortalPlacer.place(owner);
        portal.moveTo(pos.x, pos.y, pos.z, Mth.wrapDegrees(owner.getYRot() + 180), 0);
        portal.destination = dim;
        return owner.serverLevel().addFreshEntity(portal) ? portal : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            if (isUsable()) spawnSparks();
            return;
        }
        // No destination: made some other way than open(), such as /summon.
        if (destination == null || tickCount >= REMOVE_AT) {
            discard();
            return;
        }
        // The level ticks tickCount up before tick(), so the first tick sees 1.
        if (tickCount == 1) playSound(SoundEvents.PORTAL_TRIGGER, 0.3f, 1.2f);
        if (tickCount == CLOSE_AT) playSound(SoundEvents.BEACON_DEACTIVATE, 1, 1);
        if (!isUsable()) return;
        for (ServerPlayer player : level().getEntitiesOfClass(ServerPlayer.class, getBoundingBox(),
                EntitySelector.NO_SPECTATORS.and(EntitySelector.ENTITY_STILL_ALIVE))) {
            if (travelled.add(player.getUUID())) {
                TravelService.Result result = TravelService.teleport(player, destination);
                player.displayClientMessage(result.message(), !result.success());
                if (result.success()) {
                    // Heard by those left behind at the portal, and by the traveller where they land.
                    playSound(SoundEvents.ENDERMAN_TELEPORT, 1, 1);
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1);
                }
            }
        }
    }

    /** Client: a couple of sparks per tick drifting outward (and a little forward) from the rim. */
    private void spawnSparks() {
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        double rightX = -front.z, rightZ = front.x; // horizontal, across the portal's face
        for (int i = 0; i < 2; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, c = Math.cos(angle), s = Math.sin(angle);
            // The rim: the frame is 1.5 x 2.5 blocks, centred 1.25 above the feet.
            level().addParticle(BeyondTheMultiverse.PORTAL_SPARK.get(),
                    getX() + rightX * c * 0.7, getY() + 1.25 + s * 1.2, getZ() + rightZ * c * 0.7,
                    (rightX * c + front.x * 0.3) * 0.04, s * 0.04, (rightZ * c + front.z * 0.3) * 0.04);
        }
    }

    /** Between the end of the open animation and the start of the close one. */
    public boolean isUsable() {
        return tickCount >= OPEN_TICKS && tickCount < CLOSE_AT;
    }

    /** 0 to 1: rises over the open animation, falls over the close one. */
    public float openProgress(float partialTick) {
        float age = tickCount + partialTick;
        return Mth.clamp(Math.min(age / OPEN_TICKS, (REMOVE_AT - age) / (REMOVE_AT - CLOSE_AT)), 0, 1);
    }

    public boolean hasTravelled(UUID player) {
        return travelled.contains(player);
    }

    // Vanilla does not sync tickCount; a player who starts tracking the portal late still needs its real age.
    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(tickCount);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        tickCount = buffer.readVarInt();
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.PLAYERS;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Picked from the age each frame, so a client that starts tracking the portal late shows the right phase.
        controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(
                tickCount < OPEN_TICKS ? OPEN : tickCount < CLOSE_AT ? IDLE : CLOSE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
