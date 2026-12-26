package com.plaguegiver132.btm.power;

import static com.plaguegiver132.btm.power.PowerGameTests.aimedUp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.HealAbility;
import com.plaguegiver132.btm.power.ability.ShieldAbility;
import com.plaguegiver132.btm.power.ability.SummonAbility;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** btm:heal, btm:shield and btm:summon. Each test that fights has a batch of its own, on a stone floor in the open air. */
@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class CreatorAbilityGameTests {
    private static final ResourceLocation GUARDIAN = ResourceLocation.parse("testpack:guardian");
    private static final int FLOOR = 7;

    // ---- Heal.

    @GameTest(template = "empty", batch = "heal_once")
    public static void healsAtOnce(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        helper.assertTrue(!ActiveAbilities.use(player, 0) && player.getData(PowerAttachments.COOLDOWNS).isEmpty(), "fired at full health");
        player.setHealth(5);
        helper.assertTrue(ActiveAbilities.use(player, 0) && !ActiveAbilities.use(player, 0), "refused, or no cooldown");
        assertHealth(helper, player, 11);
        player.setHealth(19);
        helper.assertTrue(heal(6, 0, 0).activate(player), "refused");
        assertHealth(helper, player, 20);
        end(helper, player);
    }

    @GameTest(template = "empty", batch = "heal_over_time", timeoutTicks = 200)
    public static void healsOverTime(GameTestHelper helper) {
        MockPlayer player = guardian(helper), recaster = friend(helper, player, 2), leaver = friend(helper, player, -2);
        for (ServerPlayer p : List.of(player, recaster, leaver)) p.setHealth(1);
        helper.assertTrue(heal(7, 70, 0).activate(player) && heal(4, 40, 0).activate(recaster) && heal(6, 60, 0).activate(leaver), "refused");
        assertHealth(helper, player, 1);
        helper.runAfterDelay(30, () -> {
            assertHealth(helper, player, 2.75f);
            assertHealth(helper, recaster, 3);
            heal(4, 40, 0).activate(recaster); // drops the 2 left of the first cast
            leaver.teleportTo(helper.getLevel().getServer().getLevel(Level.NETHER), 0, 100, 0, Set.of(), 0, 0);
        });
        helper.runAfterDelay(110, () -> {
            assertHealth(helper, player, 8);
            assertHealth(helper, recaster, 7);
            assertHealth(helper, leaver, 3);
            end(helper, player);
        });
    }

    @GameTest(template = "empty", batch = "heal_radius")
    public static void healsFriendsInSight(GameTestHelper helper) {
        MockPlayer player = guardian(helper), near = friend(helper, player, 3), far = friend(helper, player, 7), hidden = friend(helper, player, -4),
                rival = friend(helper, player, 2), spectator = friend(helper, player, 1);
        TamableAnimal pet = EntityType.WOLF.create(helper.getLevel()), wild = EntityType.WOLF.create(helper.getLevel());
        pet.tame(player);
        for (TamableAnimal wolf : List.of(pet, wild)) add(player, wolf, 0, 3);
        BlockPos wall = player.blockPosition().offset(-2, 0, 0);
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(0, 0, -3), wall.offset(0, 4, 3))) helper.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        spectator.spectator = true;
        List<LivingEntity> all = List.of(near, far, hidden, rival, spectator, pet, wild);
        all.forEach(e -> e.setHealth(2));
        teams(helper, player, rival, () -> helper.assertTrue(heal(3, 0, 5).activate(player), "a friend is hurt, but refused"));
        for (LivingEntity e : all) assertHealth(helper, e, e == near || e == pet ? 5 : 2);
        // Without teams the rival is a friend.
        heal(3, 0, 5).activate(player);
        assertHealth(helper, rival, 5);
        helper.assertTrue(!heal(3, 0, 0).activate(player), "radius 0 fired for others");
        end(helper, player);
    }

    // ---- Shield.

    @GameTest(template = "empty", batch = "shield", timeoutTicks = 120)
    public static void shieldAbsorbs(GameTestHelper helper) {
        MockPlayer player = guardian(helper), friend = friend(helper, player, 2), strong = friend(helper, player, 3);
        strong.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1000, 9));
        helper.assertTrue(shield(5, 40, 6).activate(player), "refused");
        for (ServerPlayer p : List.of(player, friend)) helper.assertTrue(p.getAbsorptionAmount() == 12 && ShieldAbility.shielded(p), "absorption " + p.getAbsorptionAmount()); // 5 hearts round up to 6
        helper.assertTrue(strong.getEffect(MobEffects.ABSORPTION).getAmplifier() == 9 && strong.getAbsorptionAmount() == 40 && !ShieldAbility.shielded(strong), "stronger one replaced");
        helper.assertTrue(!shield(5, 40, 0).activate(strong), "fired for nothing");
        player.setAbsorptionAmount(1);
        shield(5, 40, 0).activate(player);
        helper.assertTrue(player.getAbsorptionAmount() == 12, "not refilled: " + player.getAbsorptionAmount());
        friend.setAbsorptionAmount(0);
        helper.runAfterDelay(6, () -> helper.assertTrue(ShieldAbility.shielded(player) && !ShieldAbility.shielded(friend), "shell on a used up shield"));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(!ShieldAbility.shielded(player), "shell outlived the shield");
            end(helper, player);
        });
    }

    // ---- Summon.

    @GameTest(template = "empty")
    public static void summonSettings(GameTestHelper helper) {
        SummonAbility wolf = parse("{\"entity\":\"minecraft:wolf\"}").getOrThrow();
        helper.assertTrue(wolf.equals(new SummonAbility(EntityType.WOLF, 1, 1, 600, 600, 0xC79BFF)), "defaults: " + wolf);
        var json = SummonAbility.CODEC.codec().encodeStart(JsonOps.INSTANCE, wolf).getOrThrow().getAsJsonObject();
        helper.assertTrue(json.keySet().equals(Set.of("entity", "count", "strength", "duration", "cooldown", "color")), "encoded: " + json);
        for (Map.Entry<String, String> bad : Map.of("{}", "entity", "{\"entity\":\"minecraft:wofl\"}", "wofl", "{\"entity\":\"minecraft:boat\"}", "entity must be a mob",
                "{\"entity\":\"minecraft:player\"}", "entity must be a mob", "{\"entity\":\"minecraft:wolf\",\"count\":9}", "count must be between",
                "{\"entity\":\"minecraft:wolf\",\"strength\":0}", "strength must be between", "{\"entity\":\"minecraft:wolf\",\"duration\":19}", "duration must be between").entrySet()) {
            DataResult<SummonAbility> result = parse(bad.getKey());
            helper.assertTrue(result.error().map(e -> e.message().contains(bad.getValue())).orElse(false), bad.getKey() + " gave " + result);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "summon_refused")
    public static void summonRefusals(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        for (EntityType<?> type : List.of(EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.BEE, EntityType.VILLAGER, EntityType.SHULKER, EntityType.ARMOR_STAND)) // all by the tag but the last, which is no Mob
            helper.assertTrue(!cast(player, summon(type, 1, 1)), type + " summoned");
        player.teleportTo(player.getX(), player.getY() + 10, player.getZ());
        helper.assertTrue(!cast(player, summon(EntityType.WOLF, 1, 1)) && mine(player).isEmpty(), "summoned in mid air");
        player.teleportTo(player.getX(), player.getY() - 10, player.getZ());
        end(helper, player);
    }

    @GameTest(template = "empty", batch = "summon_spawn")
    public static void summonsExactMobs(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        helper.assertTrue(cast(player, summon(EntityType.SKELETON, 8, 1)) && mine(player).size() == 8, "skeletons " + mine(player).size());
        for (Mob mob : mine(player)) helper.assertTrue(!mob.getMainHandItem().isEmpty() && mob.isPersistenceRequired() && mob.distanceTo(player) < 7, "skeleton " + mob);
        helper.assertTrue(cast(player, summon(EntityType.IRON_GOLEM, 1, 2.5f)), "golem refused");
        Mob golem = mine(player, EntityType.IRON_GOLEM).getFirst();
        helper.assertTrue(golem.getMaxHealth() == 250 && golem.getHealth() == 250, "golem health " + golem.getHealth());
        // A recast replaces only its own kind.
        helper.assertTrue(cast(player, summon(EntityType.SKELETON, 2, 1)) && mine(player, EntityType.SKELETON).size() == 2 && golem.isAlive(), "after a recast: " + mine(player));
        // Jockeys are rare, so make many: no chicken, spider rider or other extra may join.
        for (int i = 0; i < 150; i++) {
            cast(player, summon(EntityType.ZOMBIE, 8, 1));
            cast(player, summon(EntityType.SPIDER, 8, 1));
        }
        List<Mob> mobs = helper.getLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(12));
        helper.assertTrue(mobs.size() == 19 && mobs.stream().noneMatch(m -> m.isPassenger() || m.isVehicle()), mobs.size() + " mobs: " + mobs);
        for (Mob zombie : mine(player, EntityType.ZOMBIE)) helper.assertTrue(zombie.getAttributeValue(Attributes.SPAWN_REINFORCEMENTS_CHANCE) == 0, "calls reinforcements");
        end(helper, player);
    }

    /** The Guardian's own wolves (2, strength 1.5): idle, then on what the caster hit; the kill is the caster's. */
    @GameTest(template = "empty", batch = "summon_fight", timeoutTicks = 400)
    public static void summonsFightForTheCaster(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        Mob bystander = add(player, EntityType.PIG.create(helper.getLevel()), -5, -5), foe = add(player, EntityType.COW.create(helper.getLevel()), 4, 0);
        for (Mob mob : List.of(bystander, foe)) mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        foe.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1); // or a bite can throw it off the floor
        helper.assertTrue(ActiveAbilities.use(player, 2) && mine(player).size() == 2, "wolves " + mine(player));
        long[] xp = {0};
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(foe.getHealth() == foe.getMaxHealth() && mine(player).stream().allMatch(m -> m.getTarget() == null), "attacked unasked");
            xp[0] = SkillService.progress(player, GUARDIAN).masteryXp();
            foe.hurt(player.damageSources().playerAttack(player), 1);
        });
        boolean[] checked = {false};
        helper.onEachTick(() -> {
            if (checked[0] || foe.getHealth() >= 9) return;
            helper.assertTrue(Math.abs(foe.getHealth() - 3) < 1e-3, "a 4 damage bite at strength 1.5 left " + foe.getHealth());
            helper.assertTrue(foe.getKillCredit() == player && foe.getLastHurtByMob() instanceof Mob, "credit " + foe.getKillCredit());
            checked[0] = true;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(checked[0] && !foe.isAlive(), "foe alive");
            helper.assertTrue(SkillService.count(player, Optional.of(GUARDIAN), Optional.of(ResourceLocation.parse("btm:summon")), true) == 1, "no ability_kill");
            helper.assertTrue(SkillService.progress(player, GUARDIAN).masteryXp() > xp[0], "no mastery XP");
            helper.assertTrue(!around(player, ExperienceOrb.class).isEmpty(), "the kill gave no XP");
            helper.assertTrue(bystander.getHealth() == bystander.getMaxHealth(), "bystander hurt");
            cleanUp(player);
        });
    }

    /** What attacks the caster is a target too, unless it is a friend or untouchable; hits on friends are refused whatever deals them. */
    @GameTest(template = "empty", batch = "summon_friends", timeoutTicks = 120)
    public static void summonsSpareFriends(GameTestHelper helper) {
        MockPlayer player = guardian(helper), friend = friend(helper, player, 3), rival = friend(helper, player, -3);
        friend.creative = rival.creative = false;
        cast(player, summon(EntityType.ZOMBIE, 1, 2));
        Mob zombie = mine(player).getFirst(), cow = add(player, EntityType.COW.create(helper.getLevel()), 0, 4);
        helper.runAfterDelay(65, () -> teams(helper, player, rival, () -> { // players can't be hurt for 60 ticks after joining
            for (LivingEntity spared : List.of(player, friend, zombie)) {
                helper.assertTrue(!spared.hurt(zombie.damageSources().mobAttack(zombie), 1), "hurt " + spared);
                spared.addEffect(new MobEffectInstance(MobEffects.POISON, 100), zombie);
                helper.assertTrue(!spared.hasEffect(MobEffects.POISON), "poisoned " + spared);
                zombie.setTarget(spared);
                helper.assertTrue(zombie.getTarget() == null, "targets " + spared);
            }
            player.hurt(friend.damageSources().playerAttack(friend), 1);
            helper.assertTrue(target(zombie) == null, "turned on a friend");
            rival.setHealth(20);
            helper.assertTrue(rival.hurt(zombie.damageSources().mobAttack(zombie), 1) && rival.getKillCredit() == player, "a rival was spared");
            player.invulnerableTime = 0;
            player.hurt(cow.damageSources().mobAttack(cow), 1);
            helper.assertTrue(target(zombie) == cow, "does not defend: " + target(zombie));
            // Nor do the caster's and friends' powers reach the summon.
            helper.assertTrue(!AreaDamage.canHit(player, zombie) && !AreaDamage.canHit(friend, zombie) && AreaDamage.canHit(rival, zombie), "canHit");
            end(helper, player);
        }));
    }

    /** Mobs with a Brain, that attack players or everything on their own: they spare a friend beside them, and still fight on command. */
    @GameTest(template = "empty", batch = "summon_brain", timeoutTicks = 500)
    public static void brainMobsObey(GameTestHelper helper) {
        // A caster and a foe each: hits on a shared foe would be lost to the hurt immunity the others' hits give it.
        List<EntityType<? extends Mob>> types = List.of(EntityType.PIGLIN_BRUTE, EntityType.ZOGLIN, EntityType.PIGLIN, EntityType.WARDEN);
        List<MockPlayer> casters = types.stream().map(t -> guardian(helper)).toList();
        MockPlayer player = casters.getFirst(), friend = friend(helper, player, 2);
        friend.creative = false;
        List<Mob> foes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int x = i < 2 ? 4 : -4, z = i % 2 == 0 ? 4 : -4;
            casters.get(i).creative = false;
            // The first stays with the friend, the rest go behind their foes: four in one place shove back a mob that walks through them.
            if (i > 0) casters.get(i).teleportTo(player.getX() + x * 1.5, player.getY(), player.getZ() + z * 1.5);
            helper.assertTrue(cast(casters.get(i), summon(types.get(i), 1, 1)), types.get(i) + " refused");
            foes.add(add(player, EntityType.IRON_GOLEM.create(helper.getLevel()), x, z));
            foes.get(i).setNoAi(true);
        }
        Mob bystander = add(player, EntityType.COW.create(helper.getLevel()), 0, 3);
        bystander.setNoAi(true);
        Set<EntityType<?>> fought = new HashSet<>();
        int[] ticks = {0};
        helper.onEachTick(() -> {
            for (LivingEntity spared : casters) helper.assertTrue(spared.getHealth() == spared.getMaxHealth(), "hurt: " + spared);
            helper.assertTrue(friend.getHealth() == friend.getMaxHealth() && !friend.hasEffect(MobEffects.DARKNESS), "friend hurt or darkened");
            if (++ticks[0] == 150) {
                helper.assertTrue(foes.stream().allMatch(f -> f.getHealth() == 100) && bystander.getHealth() == bystander.getMaxHealth(), "attacked unasked");
                for (int i = 0; i < 4; i++) foes.get(i).hurt(casters.get(i).damageSources().playerAttack(casters.get(i)), 1);
            }
            for (int i = 0; i < 4; i++) {
                if (ticks[0] > 150 && foes.get(i).getLastHurtByMob() instanceof Mob mob) {
                    helper.assertTrue(mob.getType() == types.get(i), mob + " hit another's foe");
                    fought.add(mob.getType());
                }
                foes.get(i).setHealth(100);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(fought.containsAll(List.of(EntityType.PIGLIN_BRUTE, EntityType.ZOGLIN)), "only these fought: " + fought);
            cleanUp(player);
        });
    }

    @GameTest(template = "empty", batch = "summon_end", timeoutTicks = 200)
    public static void summonsLeave(GameTestHelper helper) {
        MockPlayer stays = guardian(helper), dies = guardian(helper), leaves = guardian(helper), travels = guardian(helper), loses = guardian(helper);
        List<MockPlayer> all = List.of(stays, dies, leaves, travels, loses);
        for (MockPlayer p : all) helper.assertTrue(cast(p, new SummonAbility(EntityType.WOLF, 1, 1, p == stays ? 60 : 1000, 0, 0xFFFFFF)) && mine(p).size() == 1, "refused");
        List<Mob> wolves = all.stream().map(p -> mine(p).getFirst()).toList();
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(wolves.stream().allMatch(Mob::isAlive), "gone early: " + wolves);
            dies.setHealth(0);
            leaves.server.getPlayerList().remove(leaves);
            travels.teleportTo(travels.server.getLevel(Level.NETHER), 0, 100, 0, Set.of(), 0, 0);
            PowerService.revoke(loses, ResourceKey.create(BtmRegistries.POWER, GUARDIAN));
        });
        helper.runAfterDelay(50, () -> {
            for (int i = 0; i < 5; i++) helper.assertTrue(wolves.get(i).isRemoved() == (i > 0), "wolf " + i + " removed " + wolves.get(i).isRemoved());
        });
        helper.runAfterDelay(63, () -> {
            helper.assertTrue(wolves.getFirst().isRemoved(), "outlived its duration");
            end(helper, stays);
        });
    }

    @GameTest(template = "empty", batch = "summon_follow", timeoutTicks = 100)
    public static void summonsFollow(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        cast(player, summon(EntityType.COW, 1, 1));
        cast(player, summon(EntityType.PIGLIN_BRUTE, 1, 1));
        player.teleportTo(player.getX(), player.getY(), player.getZ() + 15); // stays in the chunks forced to load
        floor(helper.getLevel(), player.blockPosition());
        helper.succeedWhen(() -> {
            helper.assertTrue(mine(player).size() == 2 && mine(player).stream().allMatch(m -> m.distanceTo(player) < 7), "left behind: " + mine(player));
            cleanUp(player);
            player.setPos(player.getX(), player.getY(), player.getZ() - 15);
            cleanUp(player);
        });
    }

    @GameTest(template = "empty", batch = "summon_saved")
    public static void savedSummonsDoNotReturn(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        cast(player, summon(EntityType.WOLF, 1, 1));
        CompoundTag tag = new CompoundTag();
        helper.assertTrue(mine(player).getFirst().save(tag), "not saved");
        mine(player).getFirst().discard();
        Entity loaded = EntityType.loadEntityRecursive(tag, helper.getLevel(), e -> e);
        helper.assertTrue(loaded != null && !helper.getLevel().addFreshEntity(loaded), "a saved summon came back");
        end(helper, player);
    }

    /** /data merge reloads a live summon or shot as a saved one: it leaves, and hurts nobody and lights nothing until then. */
    @GameTest(template = "empty", batch = "summon_edited", timeoutTicks = 100)
    public static void editedSummonsLeave(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        Mob cow = add(player, EntityType.COW.create(helper.getLevel()), 4, 0);
        cow.setNoAi(true);
        cast(player, summon(EntityType.BLAZE, 1, 1));
        cast(player, summon(EntityType.WOLF, 1, 1));
        Mob blaze = mine(player, EntityType.BLAZE).getFirst(), wolf = mine(player, EntityType.WOLF).getFirst();
        List<SmallFireball> shots = List.of(shoot(blaze, player, 4, 0), shoot(blaze, player, -4, 0)); // at the cow and the floor
        for (Entity e : List.of(wolf, shots.get(0), shots.get(1)))
            player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack().withSuppressedOutput(), "data merge entity " + e.getUUID() + " {Glowing:1b}");
        helper.assertTrue(wolf.hasGlowingTag() && !cow.hurt(wolf.damageSources().mobAttack(wolf), 1), "not edited, or it still bites");
        blaze.discard();
        cow.hurt(player.damageSources().playerAttack(player), 1); // looks for a target for every summon
        float health = cow.getHealth();
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(wolf.isRemoved() && shots.stream().allMatch(Entity::isRemoved), "still there");
            helper.assertTrue(cow.getHealth() == health && !cow.isOnFire(), "the cow was hurt");
            helper.assertTrue(helper.getLevel().getBlockState(player.blockPosition().offset(-4, 0, 0)).isAir(), "lit the floor");
            end(helper, player);
        });
    }

    /** A rival who kills a summon gets nothing a kill gives, and what saves a mob from death still saves a summon. */
    @GameTest(template = "empty", batch = "summon_killed")
    public static void killingASummonIsNoKill(GameTestHelper helper) {
        MockPlayer player = guardian(helper), rival = guardian(helper);
        cast(player, summon(EntityType.COW, 1, 1));
        cast(player, summon(EntityType.ZOMBIE, 1, 1));
        Mob cow = mine(player, EntityType.COW).getFirst(), zombie = mine(player, EntityType.ZOMBIE).getFirst();
        PowerCredit.Credit credit = PowerCredit.of(rival, GUARDIAN, heal(1, 0, 0));
        long xp = SkillService.progress(rival, GUARDIAN).masteryXp();
        PowerCredit.run(credit, () -> cow.hurt(rival.damageSources().playerAttack(rival), 1000));
        helper.assertTrue(cow.isRemoved() && rival.getStats().getValue(Stats.CUSTOM.get(Stats.MOB_KILLS)) == 0 && rival.getStats().getValue(Stats.ENTITY_KILLED.get(EntityType.COW)) == 0, "a kill, or not gone");
        helper.assertTrue(SkillService.progress(rival, GUARDIAN).masteryXp() == xp, "mastery XP");
        zombie.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        zombie.hurt(rival.damageSources().playerAttack(rival), 1000);
        helper.assertTrue(zombie.isAlive() && zombie.getOffhandItem().isEmpty(), "the totem did not save it");
        // The same blow on a wild cow is a kill.
        Mob wild = add(player, EntityType.COW.create(helper.getLevel()), 3, 0);
        PowerCredit.run(credit, () -> wild.hurt(rival.damageSources().playerAttack(rival), 1000));
        helper.assertTrue(rival.getStats().getValue(Stats.ENTITY_KILLED.get(EntityType.COW)) == 1 && SkillService.progress(rival, GUARDIAN).masteryXp() > xp, "the wild cow did not count");
        end(helper, player);
    }

    /** A shot a rival punches back is the rival's: it hurts the caster, by itself and by its blast, but still breaks no blocks. */
    @GameTest(template = "empty", batch = "summon_deflected", timeoutTicks = 100)
    public static void deflectedShotsChangeSides(GameTestHelper helper) {
        MockPlayer player = guardian(helper), rival = friend(helper, player, -5);
        player.creative = rival.creative = false;
        cast(player, summon(EntityType.BLAZE, 1, 1));
        Mob blaze = mine(player).getFirst();
        helper.runAfterDelay(65, () -> teams(helper, player, rival, () -> { // players can't be hurt for 60 ticks after joining
            LargeFireball shot = new LargeFireball(helper.getLevel(), blaze, Vec3.ZERO, 1);
            shot.moveTo(player.getX() + 1, player.getY() + 1, player.getZ());
            helper.getLevel().addFreshEntity(shot);
            helper.assertTrue(!player.hurt(player.damageSources().fireball(shot, shot.getOwner()), 1), "hurt by their own summon");
            shot.deflect(ProjectileDeflection.AIM_DEFLECT, rival, rival, true);
            helper.assertTrue(player.hurt(player.damageSources().fireball(shot, shot.getOwner()), 1) && player.getKillCredit() == rival, "spared by the rival's shot");
            player.invulnerableTime = 0;
            float health = player.getHealth();
            BlockPos glass = shot.blockPosition().above();
            helper.getLevel().setBlockAndUpdate(glass, Blocks.GLASS.defaultBlockState());
            helper.getLevel().explode(shot, shot.getX(), shot.getY(), shot.getZ(), 1, false, Level.ExplosionInteraction.BLOCK);
            boolean broken = helper.getLevel().getBlockState(glass).isAir();
            helper.getLevel().removeBlock(glass, false);
            helper.assertTrue(!broken, "broke a block");
            helper.assertTrue(player.getHealth() < health, "spared by its blast");
            end(helper, player);
        }));
    }

    @GameTest(template = "empty", batch = "summon_abuse", timeoutTicks = 100)
    public static void summonsGiveNothing(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        for (EntityType<?> type : List.of(EntityType.SHEEP, EntityType.COW, EntityType.SLIME, EntityType.PIG, EntityType.CHICKEN)) helper.assertTrue(cast(player, summon(type, 1, 1)), type + " refused");
        Mob sheep = mine(player, EntityType.SHEEP).getFirst(), cow = mine(player, EntityType.COW).getFirst(), pig = mine(player, EntityType.PIG).getFirst();
        Slime slime = (Slime) mine(player, EntityType.SLIME).getFirst();
        slime.setSize(4, true);
        for (var use : Map.of(sheep, Items.SHEARS, cow, Items.BUCKET, pig, Items.LEAD).entrySet()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(use.getValue()));
            player.interactOn(use.getKey(), InteractionHand.MAIN_HAND);
            helper.assertTrue(player.getMainHandItem().is(use.getValue()), use.getValue() + " worked");
        }
        helper.assertTrue(!pig.isLeashed() && !player.startRiding(pig, true) && !pig.startRiding(cow, true), "leashed or ridden");
        mine(player, EntityType.CHICKEN).getFirst().spawnAtLocation(Items.EGG);
        helper.assertTrue(!EventHooks.canLivingConvert(pig, EntityType.ZOMBIFIED_PIGLIN, t -> {}), "converts");
        for (Mob mob : mine(player)) {
            mob.setLastHurtByPlayer(player);
            mob.hurt(mob.damageSources().genericKill(), Float.MAX_VALUE);
        }
        helper.succeedWhen(() -> { // not a fixed delay: a chunk just loaded may not tick deaths yet
            helper.assertTrue(around(player, ItemEntity.class).isEmpty() && around(player, ExperienceOrb.class).isEmpty(), "dropped: " + around(player, ItemEntity.class));
            helper.assertTrue(around(player, Mob.class).isEmpty(), "left: " + around(player, Mob.class));
            cleanUp(player);
        });
    }

    @GameTest(template = "empty", batch = "summon_grief", timeoutTicks = 180)
    public static void summonsBreakNothing(GameTestHelper helper) {
        MockPlayer player = guardian(helper);
        ServerLevel level = helper.getLevel();
        Mob cow = add(player, EntityType.COW.create(level), 2, 0);
        cow.setNoAi(true);
        ItemEntity item = new ItemEntity(level, player.getX(), player.getY(), player.getZ() + 2, new ItemStack(Items.DIAMOND_SWORD));
        level.addFreshEntity(item);
        cast(player, summon(EntityType.ZOMBIE, 2, 1));
        mine(player).forEach(m -> m.setCanPickUpLoot(true));
        cast(player, summon(EntityType.CREEPER, 1, 1));
        cast(player, summon(EntityType.BLAZE, 1, 1));
        Mob shooter = mine(player, EntityType.BLAZE).getFirst();
        Creeper creeper = (Creeper) mine(player, EntityType.CREEPER).getFirst();
        LargeFireball fireball = new LargeFireball(level, shooter, new Vec3(0, -1, 0), 3); // at the cow
        SmallFireball[] small = {null}; // at the floor
        helper.runAfterDelay(65, () -> { // players can't be hurt for 60 ticks after joining
            fireball.moveTo(cow.getX(), player.getY() + 4, cow.getZ());
            level.addFreshEntity(fireball);
            small[0] = shoot(shooter, player, -4, -4);
            shooter.discard(); // the shots outlive their shooter
            creeper.ignite();
        });
        helper.runAfterDelay(125, () -> {
            helper.assertTrue(creeper.isRemoved() && fireball.isRemoved() && small[0].isRemoved(), "nothing blew up");
            helper.assertTrue(cow.getHealth() < cow.getMaxHealth(), "the blasts hurt nobody");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the caster was hurt");
            helper.assertTrue(item.isAlive() && item.getItem().is(Items.DIAMOND_SWORD), "item taken or destroyed");
            BlockPos centre = player.blockPosition().below();
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-FLOOR, 0, -FLOOR), centre.offset(FLOOR, 1, FLOOR)))
                helper.assertTrue(level.getBlockState(pos).is(pos.getY() == centre.getY() ? Blocks.STONE : Blocks.AIR), "changed " + pos + " to " + level.getBlockState(pos));
            item.discard();
            end(helper, player);
        });
    }

    @GameTest(template = "empty", batch = "summon_sun", timeoutTicks = 400)
    public static void summonsDoNotBurnByDay(GameTestHelper helper) {
        helper.setDayTime(6000);
        MockPlayer player = guardian(helper);
        cast(player, summon(EntityType.ZOMBIE, 4, 1));
        Mob wild = add(player, EntityType.ZOMBIE.create(helper.getLevel()), 5, 5);
        wild.setNoAi(true); // it burns all the same, but starts no fight
        List<Mob> mobs = mine(player);
        mobs.forEach(m -> m.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
        helper.onEachTick(() -> mobs.forEach(m -> helper.assertTrue(m.getHealth() == m.getMaxHealth(), "burning")));
        helper.succeedWhen(() -> {
            helper.assertTrue(wild.isOnFire(), "no sun: the wild zombie does not burn either");
            helper.assertTrue(helper.getTick() > 80, "wait");
            cleanUp(player);
        });
    }

    // ---- The example power's tree.

    @GameTest(template = "empty")
    public static void treeUpgradesEachAbility(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, ResourceKey.create(BtmRegistries.POWER, GUARDIAN));
        SkillService.set(player, GUARDIAN, new SkillProgress(List.of("mending", "bulwark", "pack"), Set.of(), Map.of(), 0, 10, Map.of(), Map.of()));
        PowerService.changed(player);
        List<Ability> a = SkillService.effective(player, GUARDIAN).power().sets().getFirst().abilities();
        helper.assertTrue(a.get(0) instanceof HealAbility h && h.amount() == 10 && a.get(1) instanceof ShieldAbility s && s.hearts() == 6
                && a.get(2) instanceof SummonAbility w && w.count() == 3 && w.entity() == EntityType.WOLF, "upgraded: " + a);
        helper.succeed();
    }

    // ---- Helpers.

    /** A survival player with the Guardian power on a stone floor of their own, high above the test's block. */
    private static MockPlayer guardian(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        BlockPos feet = player.blockPosition().above(30);
        floor(helper.getLevel(), feet);
        player.teleportTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        PowerService.unlock(player, ResourceKey.create(BtmRegistries.POWER, GUARDIAN));
        return player;
    }

    private static MockPlayer friend(GameTestHelper helper, ServerPlayer player, double dx) {
        MockPlayer friend = aimedUp(helper);
        friend.teleportTo(player.getX() + dx, player.getY(), player.getZ());
        return friend;
    }

    private static void floor(ServerLevel level, BlockPos feet) {
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-FLOOR, -1, -FLOOR), feet.offset(FLOOR, 5, FLOOR)))
            level.setBlockAndUpdate(pos, (pos.getY() < feet.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
    }

    private static <T extends Mob> T add(ServerPlayer player, T mob, double dx, double dz) {
        mob.moveTo(player.getX() + dx, player.getY(), player.getZ() + dz);
        mob.setPersistenceRequired();
        player.serverLevel().addFreshEntity(mob);
        return mob;
    }

    /** A shot of {@code shooter}'s falling from 4 blocks above that place on the floor. */
    private static SmallFireball shoot(Mob shooter, ServerPlayer player, double dx, double dz) {
        SmallFireball shot = new SmallFireball(player.level(), shooter, new Vec3(0, -1, 0));
        shot.moveTo(player.getX() + dx, player.getY() + 4, player.getZ() + dz);
        player.level().addFreshEntity(shot);
        return shot;
    }

    /** Runs {@code action} while the two players are on different teams. */
    private static void teams(GameTestHelper helper, MockPlayer a, MockPlayer b, Runnable action) {
        a.team = new PlayerTeam(helper.getLevel().getScoreboard(), "a");
        b.team = new PlayerTeam(helper.getLevel().getScoreboard(), "b");
        a.server.setPvpAllowed(true); // off on the GameTest server
        try {
            action.run();
        } finally {
            a.server.setPvpAllowed(false);
            a.team = b.team = null;
        }
    }

    private static HealAbility heal(float amount, int duration, float radius) {
        return new HealAbility(amount, duration, radius, 0, 0x5BE07A);
    }

    private static ShieldAbility shield(int hearts, int duration, float radius) {
        return new ShieldAbility(hearts, duration, radius, 0, 0x7FC8FF);
    }

    private static SummonAbility summon(EntityType<?> type, int count, float strength) {
        return new SummonAbility(type, count, strength, 1000, 0, 0xC79BFF);
    }

    private static DataResult<SummonAbility> parse(String json) {
        return SummonAbility.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static boolean cast(ServerPlayer player, Ability ability) {
        return PowerCredit.call(PowerCredit.of(player, GUARDIAN, ability), () -> ability.activate(player));
    }

    /** The target the next server tick would settle on. */
    private static LivingEntity target(Mob mob) {
        return mob.getExistingDataOrNull(PowerAttachments.SUMMON).target;
    }

    private static List<Mob> mine(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60), m -> m.isAlive() && Summons.caster(m) == player);
    }

    private static List<Mob> mine(ServerPlayer player, EntityType<?> type) {
        return mine(player).stream().filter(m -> m.getType() == type).toList();
    }

    private static <T extends Entity> List<T> around(ServerPlayer player, Class<T> type) {
        return player.serverLevel().getEntitiesOfClass(type, new AABB(player.blockPosition()).inflate(12));
    }

    /** Later tests aim at the sky, count what is around and heal who is hurt: leave nothing and nobody. */
    private static void cleanUp(ServerPlayer player) {
        for (Entity e : around(player, Entity.class)) {
            if (e instanceof ServerPlayer p) player.server.getPlayerList().remove(p);
            else e.discard();
        }
        BlockPos.betweenClosed(player.blockPosition().offset(-FLOOR, -1, -FLOOR), player.blockPosition().offset(FLOOR, 5, FLOOR))
                .forEach(pos -> player.serverLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
    }

    private static void end(GameTestHelper helper, ServerPlayer player) {
        cleanUp(player);
        helper.succeed();
    }

    private static void assertHealth(GameTestHelper helper, LivingEntity entity, float expected) {
        helper.assertTrue(Math.abs(entity.getHealth() - expected) < 1e-3, entity + " health " + entity.getHealth() + ", expected " + expected);
    }
}
