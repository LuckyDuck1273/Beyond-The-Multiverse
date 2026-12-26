package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.SummonAbility;
import com.plaguegiver132.btm.travel.LandingFinder;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.living.MobSplitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The mobs {@code btm:summon} calls. They work for any mob, goals or Brain, because everything goes through events and one
 * server tick: the tick hands them their target and walks them after the caster, the events refuse any other target and any harm to friends.
 */
public final class Summons {
    /** On a summoned mob and on what it shoots: whose it is. Shared by the mobs of one cast; only {@code target}, what the caster last fought, changes. */
    public static final class Summon {
        final ServerPlayer caster;
        final PowerCredit.Credit credit;
        final SummonAbility ability;
        final long until;
        LivingEntity target;

        Summon(ServerPlayer caster, SummonAbility ability) {
            this.caster = caster;
            this.credit = PowerCredit.current();
            this.ability = ability;
            this.until = caster == null ? 0 : caster.server.getTickCount() + ability.duration();
        }
    }

    /** What every saved summon loads as, also a live one edited by /data: it may not join a level again, hurts nobody and leaves. */
    static final Summon STALE = new Summon(null, null);

    private static final ResourceLocation STRENGTH = ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "summon_strength");
    private static final int REACH = 4;      // blocks around the caster to appear in
    private static final int FOLLOW = 5;     // idle and further than this: walk to the caster
    private static final int TELEPORT = 12;  // idle and further than this: teleport, as pets do
    private static final int LEASH = 32;     // a target further than this from the caster is given up
    private static final List<Mob> LIVE = new ArrayList<>();
    private static boolean finalizing; // server thread only

    private Summons() {}

    public static void register(IEventBus bus) {
        bus.addListener(Summons::onJoin);
        bus.addListener(Summons::onChangeTarget);
        bus.addListener(EventPriority.HIGH, Summons::onIncomingDamage); // before passives react to a hit that is refused
        bus.addListener(Summons::onDamaged);
        bus.addListener(EventPriority.HIGHEST, Summons::onDeath);
        bus.addListener(Summons::onImpact);
        bus.addListener(Summons::onEffect);
        bus.addListener(Summons::onExplosion);
        bus.addListener(Summons::onServerTick);
        bus.addListener(ServerStoppedEvent.class, event -> LIVE.clear());
        bus.addListener(EntityMobGriefingEvent.class, event -> {
            if (of(event.getEntity()) != null) event.setCanGrief(false); // also stops them picking up items
        });
        bus.addListener(EntityMountEvent.class, event -> {
            if (event.isMounting()) refuse(event, of(event.getEntityMounting()) != null ? event.getEntityMounting() : event.getEntityBeingMounted());
        });
        bus.addListener(LivingDropsEvent.class, event -> refuse(event, event.getEntity()));
        bus.addListener(LivingExperienceDropEvent.class, event -> refuse(event, event.getEntity()));
        bus.addListener(LivingConversionEvent.Pre.class, event -> refuse(event, event.getEntity()));
        bus.addListener(MobSplitEvent.class, event -> refuse(event, event.getParent()));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, event -> refuse(event, event.getTarget()));
        bus.addListener(PlayerInteractEvent.EntityInteractSpecific.class, event -> refuse(event, event.getTarget()));
    }

    private static void refuse(ICancellableEvent event, Entity entity) {
        if (of(entity) != null) event.setCanceled(true);
    }

    private static Summon of(Entity entity) {
        return entity == null ? null : entity.getExistingDataOrNull(PowerAttachments.SUMMON);
    }

    /** From who is responsible, or from the shot itself when its shooter is gone: one a rival deflected is the rival's. */
    private static Summon of(Entity responsible, Entity direct) {
        return of(responsible != null ? responsible : direct);
    }

    private static Summon of(DamageSource source) {
        return of(source.getEntity(), source.getDirectEntity());
    }

    /** Who summoned {@code entity}, or null. */
    public static ServerPlayer caster(Entity entity) {
        Summon summon = of(entity);
        return summon == null ? null : summon.caster;
    }

    private static boolean mayHurt(Summon summon, Entity target) {
        return summon != STALE && !AreaDamage.isFriend(summon.caster, target) && AreaDamage.canHit(summon.caster, target);
    }

    // ---- Coming and going.

    /** Puts {@code mobs} near the caster in place of the earlier ones of the same power and entity type. False if there is no room. */
    public static boolean summon(ServerPlayer caster, SummonAbility ability, List<Mob> mobs) {
        ServerLevel level = caster.serverLevel();
        List<Vec3> spots = spots(caster, ability.entity());
        if (spots.isEmpty()) return false;
        Summon summon = new Summon(caster, ability);
        List<Mob> earlier = LIVE.stream().filter(m -> of(m).caster == caster && m.getType() == ability.entity()
                && Objects.equals(power(of(m)), power(summon))).toList();
        boolean any = false;
        for (int i = 0; i < mobs.size(); i++) any |= spawn(level, summon, mobs.get(i), spots.get(i % spots.size()));
        if (any) earlier.forEach(Summons::dismiss);
        return any;
    }

    private static ResourceLocation power(Summon summon) {
        return summon.credit == null ? null : summon.credit.power();
    }

    private static boolean spawn(ServerLevel level, Summon summon, Mob mob, Vec3 at) {
        mob.setData(PowerAttachments.SUMMON, summon);
        mob.moveTo(at.x, at.y, at.z, summon.caster.getYRot(), 0);
        finalizing = true; // a jockey's mount would join the level by itself
        try {
            EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        } finally {
            finalizing = false;
        }
        mob.targetSelector.removeAllGoals(goal -> true);
        mob.setPersistenceRequired(); // no natural despawn, and not counted for the mob cap
        // shortcut: horns a goat rams off and seeds a sniffer digs up are not captured, catch them when a pack abuses it
        mob.captureDrops(new ArrayList<>()); // eggs, scutes and wool go in here instead of the world
        AttributeInstance reinforcements = mob.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (reinforcements != null) {
            reinforcements.removeModifiers();
            reinforcements.setBaseValue(0);
        }
        mob.getAttribute(Attributes.MAX_HEALTH).addPermanentModifier(
                new AttributeModifier(STRENGTH, summon.ability.strength() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        mob.setHealth(mob.getMaxHealth());
        if (!level.addFreshEntity(mob)) return false;
        LIVE.add(mob);
        puff(level, mob, summon.ability.color());
        Vfx.sound(level, at, SoundEvents.EVOKER_CAST_SPELL, 0.8f, 1.3f);
        return true;
    }

    private static void dismiss(Mob mob) {
        if (mob.isRemoved()) return;
        if (of(mob) != STALE) puff((ServerLevel) mob.level(), mob, of(mob).ability.color());
        Vfx.sound((ServerLevel) mob.level(), mob.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.7f, 1.2f);
        mob.discard();
    }

    private static void puff(ServerLevel level, Mob mob, int color) {
        Vec3 c = mob.getBoundingBox().getCenter();
        Vfx.burst(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), color), c, 16, mob.getBbWidth() * 0.5, 0.05);
        Vfx.burst(level, Vfx.tint(BtmParticles.EMBER.get(), color), c, 12, mob.getBbWidth() * 0.5, 0.1);
        Vfx.ring(level, mob.position(), color, mob.getBbWidth() + 0.8f, 8);
    }

    /** Safe ground around the caster, in their sight and with room for the mob, in random order. */
    private static List<Vec3> spots(ServerPlayer caster, EntityType<?> type) {
        ServerLevel level = caster.serverLevel();
        List<Vec3> spots = new ArrayList<>();
        for (BlockPos pos : BlockPos.withinManhattan(caster.blockPosition(), REACH, 3, REACH)) {
            Vec3 at = Vec3.atBottomCenterOf(pos);
            if (LandingFinder.safe(level, pos) && level.noCollision(type.getSpawnAABB(at.x, at.y, at.z)) && AreaDamage.visible(level, caster.getEyePosition(), at.add(0, 0.5, 0), caster))
                spots.add(at);
        }
        Util.shuffle(spots, caster.getRandom());
        return spots;
    }

    /** Never a saved summon, a mount made for one, or another mob one calls (vexes); what one shoots is marked as its own. */
    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        Entity entity = event.getEntity();
        if (finalizing || of(entity) == STALE) {
            event.setCanceled(true);
        } else if (entity instanceof TraceableEntity shot && of(shot.getOwner()) != null) {
            // shortcut: a modded summoner whose minions do not name their owner still gets them, track by its tick when one matters
            if (entity instanceof LivingEntity || entity instanceof ItemEntity) event.setCanceled(true);
            else entity.setData(PowerAttachments.SUMMON, of(shot.getOwner()));
        }
    }

    // ---- Every tick.

    private static void onServerTick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        LIVE.removeIf(Entity::isRemoved);
        for (Mob mob : List.copyOf(LIVE)) {
            Summon summon = of(mob);
            if (summon == STALE) {
                dismiss(mob);
                continue;
            }
            ServerPlayer caster = summon.caster;
            boolean lost = now % 20 == 0 && summon.credit != null && !PowerService.get(caster).slots().contains(Optional.of(summon.credit.power()));
            if (now >= summon.until || !caster.isAlive() || caster.isRemoved() || caster.level() != mob.level() || lost) dismiss(mob);
            else if (mob.isAlive()) tick(mob, summon, now);
        }
    }

    private static void tick(Mob mob, Summon summon, int now) {
        ServerPlayer caster = summon.caster;
        LivingEntity target = summon.target;
        if (target != null && (target.isRemoved() || target.level() != mob.level() || !mayHurt(summon, target) || target.distanceToSqr(caster) > LEASH * LEASH)) summon.target = null;
        if (mob.getTarget() != summon.target) aim(mob, summon.target); // a goal or behaviour dropped it or picked its own

        // shortcut: by day this also puts out an undead summon someone else set alight, tell the two apart when that matters
        if (mob.isOnFire() && mob.getType().is(EntityTypeTags.UNDEAD) && mob.level().isDay() && mob.level().canSeeSky(BlockPos.containing(mob.getEyePosition()))) mob.clearFire();

        // A mob with no attack (a cow) follows even when it has a target.
        if (now % 10 != 0 || summon.target != null && mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) return;
        double d = mob.distanceToSqr(caster);
        if (d > TELEPORT * TELEPORT) {
            List<Vec3> spots = spots(caster, mob.getType());
            if (spots.isEmpty()) return;
            mob.moveTo(spots.getFirst().x, spots.getFirst().y, spots.getFirst().z, mob.getYRot(), mob.getXRot());
            mob.resetFallDistance();
            mob.getNavigation().stop();
        } else if (d > FOLLOW * FOLLOW) {
            mob.getNavigation().moveTo(caster, 1.1);
            BehaviorUtils.setWalkAndLookTargetMemories(mob, caster, 1.1f, 3); // Brain mobs; without those memories it does nothing
        }
    }

    /** For goals the target field, for Brain mobs the memories they fight by; setting an unregistered memory does nothing. */
    private static void aim(Mob mob, LivingEntity target) {
        mob.setTarget(target);
        mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, target);
        mob.getBrain().setMemory(MemoryModuleType.ANGRY_AT, target == null ? null : target.getUUID()); // piglins only fight who they are angry at
    }

    // ---- Fighting.

    private static void onChangeTarget(LivingChangeTargetEvent event) {
        Summon summon = of(event.getEntity());
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (summon != null && target != null && target != summon.target) event.setCanceled(true);
    }

    /** {@code strength} scales the hit here, not the attack attribute, so arrows, fireballs and blasts get it too. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        Summon summon = of(event.getSource());
        if (summon == null) return;
        if (!mayHurt(summon, event.getEntity())) event.setCanceled(true);
        else event.setAmount(event.getAmount() * summon.ability.strength());
    }

    /** Before the victim's death is handled: a summon's hit is credited to its caster, and a hit by or on a caster picks their summons' target. */
    private static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        Summon summon = of(event.getSource());
        if (summon != null) {
            if (event.getNewDamage() <= 0) return;
            victim.setLastHurtByPlayer(summon.caster);
            PowerCredit.run(summon.credit, () -> PowerCredit.hit(victim));
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == victim) return;
        for (Mob mob : LIVE) {
            Summon s = of(mob);
            LivingEntity foe = attacker == s.caster ? victim : victim == s.caster ? attacker : null;
            if (foe != null && mayHurt(s, foe)) s.target = foe;
        }
    }

    /** Called off before anyone counts it, or a rival's summons would be free kills: no stats, advancements, mastery or sculk. A totem has had its turn by now. */
    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || of(mob) == null) return;
        event.setCanceled(true);
        dismiss(mob);
    }

    /** Without its shooter a shot passes for one that may light fires (vanilla only asks mobs), so it ends at the block it hits. */
    private static void onImpact(ProjectileImpactEvent event) {
        Projectile shot = event.getProjectile();
        if (of(shot) == null || shot.getOwner() != null || event.getRayTraceResult().getType() != HitResult.Type.BLOCK) return;
        event.setCanceled(true);
        shot.discard();
    }

    /** Harmful effects that come without a hit: a witch's splash, a warden's darkness. */
    private static void onEffect(MobEffectEvent.Applicable event) {
        Summon summon = of(event.getEffectSource());
        if (summon != null && !event.getEffectInstance().getEffect().value().isBeneficial() && !mayHurt(summon, event.getEntity()))
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /** No blocks, no items or decorations, and no knockback for friends. */
    private static void onExplosion(ExplosionEvent.Detonate event) {
        Entity shot = event.getExplosion().getDirectSourceEntity();
        Summon summon = of(event.getExplosion().getIndirectSourceEntity(), shot);
        if (summon != null || of(shot) != null) event.getAffectedBlocks().clear(); // a deflected shot too
        if (summon != null) event.getAffectedEntities().removeIf(e -> !mayHurt(summon, e));
    }
}
