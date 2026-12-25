package com.plaguegiver132.btm.power;

import static com.plaguegiver132.btm.power.PowerGameTests.advancement;
import static com.plaguegiver132.btm.power.PowerGameTests.aimedUp;
import static com.plaguegiver132.btm.power.PowerGameTests.assertKey;
import static com.plaguegiver132.btm.power.PowerGameTests.assertNoBtmModifiers;
import static com.plaguegiver132.btm.power.PowerGameTests.awardAll;
import static com.plaguegiver132.btm.power.PowerGameTests.command;
import static com.plaguegiver132.btm.power.PowerGameTests.pigAbove;
import static com.plaguegiver132.btm.power.PowerGameTests.placed;
import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.network.BtmNetwork;
import com.plaguegiver132.btm.network.BuySkillPayload;
import com.plaguegiver132.btm.network.PowerCooldownPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.PowerSyncPayload.CodexView;
import com.plaguegiver132.btm.network.PowerSyncPayload.MasteryView;
import com.plaguegiver132.btm.network.PowerSyncPayload.NodeView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;
import com.plaguegiver132.btm.network.PowerSyncPayload.TreeView;
import com.plaguegiver132.btm.network.ResetSkillTreePayload;
import com.plaguegiver132.btm.power.ability.EnergyBlastAbility;
import com.plaguegiver132.btm.power.ability.FireballAbility;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.vfx.Scheduler;

import io.netty.buffer.Unpooled;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class SkillGameTests {
    static final ResourceLocation APPRENTICE = ResourceLocation.parse("testpack:apprentice");
    static final ResourceLocation FROST = ResourceLocation.parse("testpack:frost_step");
    private static final ResourceLocation GIFT = ResourceLocation.parse("testpack:skill/gift");
    private static final ResourceLocation GATE = ResourceLocation.parse("testpack:skill/gate");

    @GameTest(template = "empty")
    public static void skillTreesLoad(GameTestHelper helper) {
        SkillTree apprentice = SkillTrees.get(APPRENTICE).orElse(null);
        helper.assertTrue(apprentice != null && apprentice.nodes().size() == 6 && apprentice.currency() == SkillTree.Currency.SKILL_POINTS
                && apprentice.mastery().map(m -> m.maxLevel() == 3).orElse(false), "apprentice: " + apprentice);
        SkillTree frost = SkillTrees.get(FROST).orElse(null);
        helper.assertTrue(frost != null && frost.currency() == SkillTree.Currency.XP_LEVELS && frost.nodes().size() == 3, "frost: " + frost);
        SkillTree.Node armor = frost.node("frost_armor").orElse(null);
        helper.assertTrue(armor != null && armor.effect().equals(new SkillTree.Unlock(0, 2)) && armor.mastery() == 2, "frost_armor: " + armor);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void builtInTreesLoad(GameTestHelper helper) {
        var advancements = helper.getLevel().getServer().getAdvancements();
        for (String name : List.of("pyromancer", "stormcaller", "voidwalker")) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("btm", name);
            SkillTree tree = SkillTrees.get(id).orElse(null);
            helper.assertTrue(tree != null && tree.currency() == SkillTree.Currency.SKILL_POINTS, name + ": " + tree);
            helper.assertTrue(tree.mastery().equals(Optional.of(new SkillTree.Mastery(20, 50, 1.25f, new SkillTree.Xp(1, 2, 10, 0), Optional.of(1)))),
                    name + " mastery " + tree.mastery());
            helper.assertTrue(tree.nodes().size() >= 10 && tree.nodes().size() <= 12, name + " nodes " + tree.nodes().size());
            helper.assertTrue(tree.nodes().stream().noneMatch(n -> n.effect() instanceof SkillTree.Unlock), name + " has an unlock node");
            List<ResourceLocation> conditions = tree.nodes().stream().flatMap(n -> n.condition().stream()).toList();
            helper.assertTrue(conditions.stream().anyMatch(c -> advancements.get(c) != null && advancements.get(c).value().criteria().values().stream()
                    .anyMatch(k -> k.trigger() == BeyondTheMultiverse.ABILITY_USED.get() || k.trigger() == BeyondTheMultiverse.ABILITY_KILL.get())),
                    name + " has no ability advancement condition: " + conditions);
            helper.assertTrue(conditions.stream().anyMatch(c -> c.getNamespace().equals("minecraft")), name + " has no minecraft condition: " + conditions);
            for (ResourceLocation a : conditions) helper.assertTrue(advancements.get(a) != null, name + " condition " + a + " missing");
            for (SkillTree.PointsFrom from : tree.pointsFrom()) helper.assertTrue(advancements.get(from.advancement()) != null, name + " points_from " + from + " missing");
            int cost = tree.nodes().stream().mapToInt(SkillTree.Node::cost).sum();
            int budget = 20 + tree.pointsFrom().stream().mapToInt(SkillTree.PointsFrom::points).sum();
            helper.assertTrue(Math.abs(cost - budget) <= 2, name + " costs " + cost + ", budget " + budget);
        }
        ResourceLocation pyro = ResourceLocation.fromNamespaceAndPath("btm", "pyromancer");
        Ability fireball = SkillTrees.effective(pyro, powers(helper).get(pyro), SkillTrees.get(pyro), List.of("kindling")).power().sets().get(0).abilities().get(0);
        helper.assertTrue(fireball instanceof FireballAbility f && f.damage() == 8, "kindled fireball: " + fireball);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void treeChecksAgainstPower(GameTestHelper helper) {
        Power power = powers(helper).get(APPRENTICE);
        assertCheckFails(helper, power, "\"type\":\"upgrade\",\"set\":1,\"ability\":0,\"setting\":\"damage\",\"add\":1", "set 1");
        assertCheckFails(helper, power, "\"type\":\"upgrade\",\"ability\":5,\"setting\":\"damage\",\"add\":1", "ability 5");
        assertCheckFails(helper, power, "\"type\":\"upgrade\",\"ability\":0,\"setting\":\"nope\",\"add\":1", "nope");
        assertCheckFails(helper, power, "\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":200", "overkill");
        assertCheckFails(helper, power, "\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":200", "damage");
        assertCheckFails(helper, power, "\"type\":\"passive\",\"ability\":{\"type\":\"btm:fireball\"}", "passive");
        assertCheckFails(helper, power, "\"type\":\"upgrade\",\"ability\":0,\"setting\":\"color\",\"multiply\":2", "color");

        DataResult<SkillTree> valid = parse("{\"nodes\":["
                + "{\"id\":\"a\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":2}},"
                + "{\"id\":\"b\",\"x\":0,\"y\":1,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"multiply\":1.5}},"
                + "{\"id\":\"c\",\"x\":1,\"y\":0,\"effect\":{\"type\":\"unlock\",\"ability\":2}},"
                + "{\"id\":\"d\",\"x\":2,\"y\":0,\"effect\":{\"type\":\"passive\",\"ability\":{\"type\":\"btm:speed\",\"amount\":0.1}}}]}")
                .flatMap(tree -> SkillTrees.check(tree, power));
        helper.assertTrue(valid.result().isPresent(), "valid tree refused: " + valid);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void loaderNamesFileAndNode(GameTestHelper helper) {
        String node = "{\"id\":\"ok\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":1}}";
        ResourceLocation ghost = ResourceLocation.parse("testpack:ghost_power");
        SkillTrees.Loaded missing = SkillTrees.load(Map.of(ghost, JsonParser.parseString("{\"nodes\":[" + node + "]}")), powers(helper)::get, JsonOps.INSTANCE);
        helper.assertTrue(missing.trees().isEmpty() && missing.errors().isEmpty() && missing.warnings().size() == 1
                && missing.warnings().get(0).contains("ghost_power"), "ghost: " + missing);

        String bad = "{\"id\":\"bad\",\"x\":0,\"y\":1,\"cost\":101,\"effect\":{\"type\":\"unlock\",\"ability\":2}}";
        SkillTrees.Loaded broken = SkillTrees.load(Map.of(APPRENTICE, JsonParser.parseString("{\"nodes\":[" + node + "," + bad + "]}")), powers(helper)::get, JsonOps.INSTANCE);
        helper.assertTrue(broken.trees().isEmpty() && broken.errors().stream().anyMatch(e -> e.contains(APPRENTICE.toString()) && e.contains("bad")),
                "broken: " + broken);

        SkillTrees.Loaded levels = SkillTrees.load(Map.of(APPRENTICE, JsonParser.parseString("{\"currency\":\"xp_levels\","
                + "\"points_from\":[{\"advancement\":\"testpack:skill/gift\",\"points\":1}],\"nodes\":[" + node + "]}")), powers(helper)::get, JsonOps.INSTANCE);
        helper.assertTrue(levels.trees().containsKey(APPRENTICE) && levels.errors().isEmpty() && levels.warnings().size() == 1, "xp_levels: " + levels);
        helper.succeed();
    }

    // ---- Player progress: points are recalculated and owned nodes reconciled after every change.

    @GameTest(template = "empty")
    public static void pointsFromCountsWhileHeld(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 0, "before the gift: " + SkillService.availablePoints(player, APPRENTICE));
        awardAll(player, GIFT);
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 3, "with the gift: " + SkillService.availablePoints(player, APPRENTICE));
        List<String> three = List.of("power_shot", "focus", "quick_shot");
        SkillService.set(player, APPRENTICE, owning(three, 0));
        PowerService.changed(player);
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().equals(three), "bought: " + SkillService.progress(player, APPRENTICE));
        AdvancementHolder gift = advancement(player, GIFT);
        for (String criterion : gift.value().criteria().keySet()) player.getAdvancements().revoke(gift, criterion);
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().isEmpty(), "after revoking: " + SkillService.progress(player, APPRENTICE));

        // Retro: an advancement earned before the progress existed counts at login.
        awardAll(player, GIFT);
        player.setData(PowerAttachments.SKILLS, Map.of());
        PowerService.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 3, "retro: " + SkillService.availablePoints(player, APPRENTICE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void loweringMasteryRefundsNewest(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        List<String> owned = List.of("power_shot", "might", "focus");
        SkillService.set(player, APPRENTICE, owning(owned, 70));
        PowerService.changed(player);
        helper.assertTrue(SkillService.masteryLevel(player, APPRENTICE) == 3 && SkillService.progress(player, APPRENTICE).nodes().equals(owned),
                "level 3: " + SkillService.progress(player, APPRENTICE));
        SkillService.set(player, APPRENTICE, owning(owned, 30));
        PowerService.changed(player);
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().equals(List.of("power_shot", "might")),
                "level 2: " + SkillService.progress(player, APPRENTICE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void savedNodeRemovedIsDropped(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(FROST));
        SkillService.set(player, FROST, new SkillProgress(List.of("spring_step", "ghost"), Set.of(), Map.of("spring_step", 3, "ghost", 4), 0, 0,
                Map.of(), Map.of()));
        PowerService.changed(player);
        SkillProgress after = SkillService.progress(player, FROST);
        helper.assertTrue(after.nodes().equals(List.of("spring_step")) && after.spentLevels().equals(Map.of("spring_step", 3)), "after: " + after);
        helper.assertTrue(player.experienceLevel == 4, "levels refunded: " + player.experienceLevel);
        PowerService.changed(player);
        helper.assertTrue(player.experienceLevel == 4, "refunded twice: " + player.experienceLevel);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void progressKeptWithoutTree(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        ResourceLocation blink = ResourceLocation.parse("testpack:blink");
        ResourceLocation fireball = ResourceLocation.parse("btm:fireball");
        PowerService.unlock(player, key(blink));
        SkillProgress saved = new SkillProgress(List.of("x"), Set.of("x"), Map.of("x", 2), 5, 7, Map.of(fireball, 3), Map.of(fireball, 1));
        SkillService.set(player, blink, saved);
        PowerService.changed(player);
        helper.assertTrue(SkillService.progress(player, blink).equals(saved), "changed: " + SkillService.progress(player, blink));

        Map<ResourceLocation, SkillProgress> all = player.getData(PowerAttachments.SKILLS);
        Codec<Map<ResourceLocation, SkillProgress>> codec = Codec.unboundedMap(ResourceLocation.CODEC, SkillProgress.CODEC);
        Tag tag = codec.encodeStart(NbtOps.INSTANCE, all).getOrThrow();
        helper.assertTrue(codec.parse(NbtOps.INSTANCE, tag).getOrThrow().equals(all), "round trip: " + tag);
        ServerPlayer respawned = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        helper.assertTrue(respawned.getData(PowerAttachments.SKILLS).equals(all), "after respawn: " + respawned.getData(PowerAttachments.SKILLS));
        helper.succeed();
    }

    // ---- Effective abilities: bought nodes change what fires, what is applied and what is locked.

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void upgradesChangeActivation(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, key(APPRENTICE));
        buy(player, "power_shot", "focus", "quick_shot");
        Ability blast = SkillService.effective(player, APPRENTICE).power().sets().get(0).abilities().get(0);
        helper.assertTrue(blast instanceof EnergyBlastAbility b && b.damage() == 9 && b.cooldown() == 34, "effective blast: " + blast);
        Pig pig = pigAbove(helper, player, 4);
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        helper.assertTrue(ActiveAbilities.use(player, 0), "use refused");
        player.channel.flushOutbound();
        helper.assertTrue(player.channel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundCustomPayloadPacket p
                && p.payload().equals(new PowerCooldownPayload(APPRENTICE, 0, 0, 34))), "no 34-tick cooldown payload");
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.getHealth() == 1, "pig health " + pig.getHealth());
            pig.discard();
        });
    }

    @GameTest(template = "empty")
    public static void upgradedPassiveReapplies(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        double base = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        PowerService.unlock(player, key(APPRENTICE));
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == base + 2, "attack " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        buy(player, "might");
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == base + 3, "with might " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        buy(player);
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == base + 2, "might sold " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        PowerService.equip(player, 0, Optional.empty());
        assertNoBtmModifiers(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unlockNodeGatesAbility(GameTestHelper helper) {
        MockPlayer player = placed(helper);
        PowerService.unlock(player, key(APPRENTICE));
        player.setXRot(0);
        helper.assertTrue(!ActiveAbilities.use(player, 2), "locked leap fired");
        buy(player, "might", "spring");
        helper.assertTrue(ActiveAbilities.use(player, 2), "unlocked leap refused");
        helper.assertTrue(player.getDeltaMovement().y >= 0.6, "delta " + player.getDeltaMovement());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nodePassiveAppliesWhileEquipped(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        buy(player, "might", "swift");
        ResourceLocation swift = ResourceLocation.parse("btm:power/0/node/swift");
        helper.assertTrue(player.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(swift), "no swift modifier");
        PowerService.equip(player, 0, Optional.empty());
        helper.assertTrue(!player.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(swift), "swift left after unequip");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void effectiveSurvivesRespawn(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        buy(player, "might");
        ServerPlayer respawned = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        helper.assertTrue(respawned.getAttributeValue(Attributes.ATTACK_DAMAGE) == respawned.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) + 3,
                "attack after respawn " + respawned.getAttributeValue(Attributes.ATTACK_DAMAGE));
        helper.assertTrue(!ActiveAbilities.use(respawned, 2), "locked leap fired after respawn");
        helper.succeed();
    }

    /** Both nodes bought pass the load check, but "down" alone takes damage below 0: the file's ability is kept (and one ERROR logged). */
    @GameTest(template = "empty")
    public static void badUpgradeSubsetKeepsFileAbility(GameTestHelper helper) {
        Power power = powers(helper).get(APPRENTICE);
        SkillTree tree = parse("{\"nodes\":["
                + "{\"id\":\"down\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":-5}},"
                + "{\"id\":\"up\",\"x\":1,\"y\":0,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":5}}]}")
                .flatMap(t -> SkillTrees.check(t, power)).getOrThrow();
        EffectivePower effective = SkillTrees.effective(APPRENTICE, power, Optional.of(tree), List.of("down"));
        Ability file = power.sets().get(0).abilities().get(0);
        helper.assertTrue(effective.power().sets().get(0).abilities().get(0) == file, "ability " + effective.power().sets().get(0).abilities().get(0));
        helper.succeed();
    }

    // ---- Buying and resetting: the server checks every rule, and a reset gives back exactly what was paid.

    @GameTest(template = "empty")
    public static void buyRules(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        assertKey(helper, SkillService.buy(player, APPRENTICE, "power_shot"), "message.btm.skill.unavailable");
        PowerService.unlock(player, key(APPRENTICE));
        assertKey(helper, SkillService.buy(player, APPRENTICE, "power_shot"), "message.btm.skill.point"); // costs 1: the singular key
        SkillService.set(player, APPRENTICE, bonus(5));
        PowerService.changed(player);
        assertBuys(helper, player, APPRENTICE, "power_shot");
        assertKey(helper, player.messages.getLast(), "message.btm.skill.learned");
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 4, "available " + SkillService.availablePoints(player, APPRENTICE));
        assertKey(helper, SkillService.buy(player, APPRENTICE, "power_shot"), "message.btm.skill.unavailable");
        assertKey(helper, SkillService.buy(player, APPRENTICE, "nope"), "message.btm.skill.unavailable");
        assertBuys(helper, player, APPRENTICE, "focus");
        assertKey(helper, SkillService.buy(player, APPRENTICE, "spring"), "message.btm.skill.requires");
        assertBuys(helper, player, APPRENTICE, "might");
        assertKey(helper, SkillService.buy(player, APPRENTICE, "spring"), "message.btm.skill.condition");
        awardAll(player, GATE);
        assertBuys(helper, player, APPRENTICE, "spring");
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 0, "available " + SkillService.availablePoints(player, APPRENTICE));
        assertKey(helper, SkillService.buy(player, APPRENTICE, "swift"), "message.btm.skill.mastery");

        player.setLastHurtMob(helper.spawn(EntityType.PIG, 1, 2, 1));
        List<String> owned = SkillService.progress(player, APPRENTICE).nodes();
        assertKey(helper, SkillService.buy(player, APPRENTICE, "quick_shot"), "message.btm.skill.in_combat");
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().equals(owned), "bought in combat: " + SkillService.progress(player, APPRENTICE));
        player.setLastHurtMob(null);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void xpLevelsPaid(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(FROST));
        player.setExperienceLevels(2);
        assertKey(helper, SkillService.buy(player, FROST, "spring_step"), "message.btm.skill.levels");
        player.setExperienceLevels(10);
        assertBuys(helper, player, FROST, "spring_step");
        helper.assertTrue(player.experienceLevel == 7 && SkillService.progress(player, FROST).spentLevels().equals(Map.of("spring_step", 3)),
                "level " + player.experienceLevel + ", " + SkillService.progress(player, FROST));
        assertKey(helper, SkillService.buy(player, FROST, "frost_armor"), "message.btm.skill.mastery");
        SkillProgress p = SkillService.progress(player, FROST);
        long xp = SkillMath.xpForLevel(SkillTrees.get(FROST).orElseThrow().mastery().orElseThrow(), 2);
        SkillService.set(player, FROST, new SkillProgress(p.nodes(), p.free(), p.spentLevels(), xp, p.bonusPoints(), p.uses(), p.kills()));
        PowerService.changed(player);
        assertBuys(helper, player, FROST, "frost_armor");
        helper.assertTrue(player.experienceLevel == 2, "level " + player.experienceLevel);

        helper.assertTrue(SkillService.reset(player, FROST, false) == null, "reset refused");
        SkillProgress reset = SkillService.progress(player, FROST);
        helper.assertTrue(player.experienceLevel == 10 && reset.nodes().isEmpty() && reset.spentLevels().isEmpty() && reset.masteryXp() == xp,
                "level " + player.experienceLevel + ", " + reset);
        helper.assertTrue(SkillService.reset(player, FROST, false) == null, "second reset refused");
        helper.assertTrue(player.experienceLevel == 10, "level after second reset " + player.experienceLevel);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resetRefundsPoints(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        SkillService.set(player, APPRENTICE, bonus(3));
        PowerService.changed(player);
        assertBuys(helper, player, APPRENTICE, "power_shot");
        assertBuys(helper, player, APPRENTICE, "focus");
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 1, "available " + SkillService.availablePoints(player, APPRENTICE));
        helper.assertTrue(SkillService.reset(player, APPRENTICE, false) == null, "reset refused");
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 3 && SkillService.progress(player, APPRENTICE).nodes().isEmpty(),
                "after reset: " + SkillService.progress(player, APPRENTICE));

        assertBuys(helper, player, APPRENTICE, "power_shot");
        player.setLastHurtMob(helper.spawn(EntityType.PIG, 1, 2, 1));
        assertKey(helper, SkillService.reset(player, APPRENTICE, false), "message.btm.skill.in_combat");
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().equals(List.of("power_shot")), "reset in combat: " + SkillService.progress(player, APPRENTICE));
        player.setLastHurtMob(null);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void buyPayloadChecksServerSide(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        BtmNetwork.buySkill(player, new BuySkillPayload(APPRENTICE, "power_shot"));
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().isEmpty(), "bought without points");
        assertKey(helper, player.messages.getLast(), "message.btm.skill.point");

        SkillService.set(player, APPRENTICE, bonus(5));
        PowerService.changed(player);
        player.spectator = true;
        int shown = player.messages.size();
        BtmNetwork.buySkill(player, new BuySkillPayload(APPRENTICE, "power_shot"));
        BtmNetwork.resetSkillTree(player, new ResetSkillTreePayload(APPRENTICE));
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().isEmpty() && player.messages.size() == shown,
                "spectator: " + SkillService.progress(player, APPRENTICE) + ", " + player.messages);
        player.spectator = false;

        // A locked power's tree is not reset by a payload, so its levels are not handed out.
        SkillProgress frost = new SkillProgress(List.of("spring_step"), Set.of(), Map.of("spring_step", 3), 0, 0, Map.of(), Map.of());
        SkillService.set(player, FROST, frost);
        BtmNetwork.resetSkillTree(player, new ResetSkillTreePayload(FROST));
        helper.assertTrue(SkillService.progress(player, FROST).equals(frost) && player.experienceLevel == 0,
                "locked reset: " + SkillService.progress(player, FROST) + ", level " + player.experienceLevel);
        assertKey(helper, player.messages.getLast(), "message.btm.skill.unavailable");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nodeNamesFromEffect(GameTestHelper helper) {
        Power apprentice = powers(helper).get(APPRENTICE);
        SkillTree tree = SkillTrees.get(APPRENTICE).orElseThrow();
        Component upgrade = SkillTrees.name(apprentice, tree.node("power_shot").orElseThrow());
        assertKey(helper, upgrade, "skill.btm.auto.upgrade");
        Object[] args = ((TranslatableContents) upgrade.getContents()).getArgs();
        assertKey(helper, (Component) args[0], "ability_type.btm.energy_blast");
        assertKey(helper, (Component) args[1], "skill.btm.setting.damage");
        assertKey(helper, SkillTrees.name(apprentice, tree.node("spring").orElseThrow()), "skill.btm.auto.unlock");
        assertKey(helper, SkillTrees.name(apprentice, tree.node("swift").orElseThrow()), "ability_type.btm.speed");
        SkillTree.Node named = SkillTrees.get(FROST).orElseThrow().node("spring_step").orElseThrow();
        assertKey(helper, SkillTrees.name(powers(helper).get(FROST), named), "skill.testpack.frost_step.spring_step");
        helper.succeed();
    }

    // ---- Mastery XP: uses, hits (once per target per activation), kills within 5 s of a hit, and time equipped.

    @GameTest(template = "empty")
    public static void useAndHitGiveXp(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, key(APPRENTICE));
        Pig pig = pigAbove(helper, player, 4);
        helper.assertTrue(ActiveAbilities.use(player, 0), "use refused");
        assertXp(helper, player, APPRENTICE, 5);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "pig not hurt"))
                .thenExecute(() -> assertXp(helper, player, APPRENTICE, 7))
                .thenIdle(40)
                .thenExecute(() -> {
                    assertXp(helper, player, APPRENTICE, 7);
                    pig.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void killGivesXpAndLevels(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, key(APPRENTICE));
        Pig pig = pigAbove(helper, player, 4);
        pig.setHealth(1);
        helper.assertTrue(ActiveAbilities.use(player, 0), "use refused");
        helper.succeedWhen(() -> {
            helper.assertTrue(!pig.isAlive(), "pig alive");
            assertXp(helper, player, APPRENTICE, 17);
            helper.assertTrue(SkillService.masteryLevel(player, APPRENTICE) == 1 && SkillService.availablePoints(player, APPRENTICE) == 1,
                    "level " + SkillService.masteryLevel(player, APPRENTICE) + ", points " + SkillService.availablePoints(player, APPRENTICE));
            helper.assertTrue(player.messages.stream().anyMatch(m -> m.getContents() instanceof TranslatableContents t && t.getKey().equals("message.btm.mastery_up_one")),
                    "messages " + player.messages);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void killCreditExpires(GameTestHelper helper) {
        MockPlayer player = placed(helper);
        PowerService.unlock(player, key(APPRENTICE));
        PowerCredit.Credit credit = PowerCredit.of(player, APPRENTICE, blast(player));
        Pig a = pigAbove(helper, player, 4), b = pigAbove(helper, player, 8); // in the open: no other death inside the window
        PowerCredit.run(credit, () -> PowerCredit.hit(a));
        assertXp(helper, player, APPRENTICE, 2);
        helper.runAfterDelay(101, () -> {
            a.kill();
            assertXp(helper, player, APPRENTICE, 2);
            PowerCredit.run(credit, () -> PowerCredit.hit(b));
            b.kill();
            assertXp(helper, player, APPRENTICE, 14);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void maxLevelStopsXp(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        SkillService.addXp(player, APPRENTICE, 1000);
        assertXp(helper, player, APPRENTICE, 70);
        helper.assertTrue(SkillService.masteryLevel(player, APPRENTICE) == 3, "level " + SkillService.masteryLevel(player, APPRENTICE));
        SkillService.addXp(player, APPRENTICE, 5);
        assertXp(helper, player, APPRENTICE, 70);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void meleeGivesNoXp(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE)); // equips it: Strength boosts the swing
        Pig pig = helper.spawn(EntityType.PIG, 1, 2, 1);
        pig.setHealth(0.1f); // a fresh player's weak swing still kills it, so PowerCredit.onDeath sees the player
        player.attack(pig);
        helper.assertTrue(PowerCredit.current() == null, "credit leaked: " + PowerCredit.current());
        helper.assertTrue(!pig.isAlive(), "melee did not kill");
        assertXp(helper, player, APPRENTICE, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void timeXpPerMinute(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(FROST));
        for (int i = 0; i < 59; i++) SkillService.everySecond(player);
        assertXp(helper, player, FROST, 0);
        SkillService.everySecond(player);
        assertXp(helper, player, FROST, 5);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creditContextRestores(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        PowerCredit.Credit credit = PowerCredit.of(player, APPRENTICE, blast(player));
        PowerCredit.Credit[] seen = new PowerCredit.Credit[1];
        PowerCredit.run(credit, () -> Scheduler.later(2, () -> seen[0] = PowerCredit.current()));
        helper.assertTrue(PowerCredit.current() == null, "outside: " + PowerCredit.current());
        boolean thrown = false;
        try {
            PowerCredit.run(credit, () -> {
                throw new IllegalStateException("ability broke");
            });
        } catch (IllegalStateException e) {
            thrown = true;
        }
        helper.assertTrue(thrown && PowerCredit.current() == null, "after a throw: " + PowerCredit.current());
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(seen[0] == credit, "scheduled task saw " + seen[0]);
            helper.succeed();
        });
    }

    // ---- Advancement triggers: btm:ability_used and btm:ability_kill, on use/kill counters per (power, ability type).

    private static final ResourceLocation ENERGY_BLAST = ResourceLocation.parse("btm:energy_blast");

    @GameTest(template = "empty")
    public static void useTriggerAtCount(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, key(APPRENTICE));
        AdvancementHolder blasts = advancement(player, ResourceLocation.parse("testpack:skill/three_blasts"));
        helper.assertTrue(blasts != null, "three_blasts not loaded");
        for (int i = 1; i <= 3; i++) {
            player.getData(PowerAttachments.COOLDOWNS).clear();
            helper.assertTrue(ActiveAbilities.use(player, 0), "use " + i + " refused");
            boolean done = player.getAdvancements().getOrStartProgress(blasts).isDone();
            helper.assertTrue(done == (i == 3), "after " + i + " uses, done = " + done);
        }
        int uses = SkillService.count(player, Optional.of(APPRENTICE), Optional.of(ENERGY_BLAST), false);
        helper.assertTrue(uses == 3, "uses " + uses);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void killTrigger(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, key(APPRENTICE));
        AdvancementHolder slayer = advancement(player, ResourceLocation.parse("testpack:skill/pig_slayer"));
        helper.assertTrue(slayer != null, "pig_slayer not loaded");
        Pig pig = pigAbove(helper, player, 4);
        pig.setHealth(1);
        helper.assertTrue(ActiveAbilities.use(player, 0), "use refused");
        helper.succeedWhen(() -> {
            helper.assertTrue(!pig.isAlive(), "pig alive");
            helper.assertTrue(player.getAdvancements().getOrStartProgress(slayer).isDone(), "pig_slayer not done");
            int kills = SkillService.count(player, Optional.of(APPRENTICE), Optional.of(ENERGY_BLAST), true);
            helper.assertTrue(kills == 1, "kills " + kills);
        });
    }

    // ---- Commands.

    @GameTest(template = "empty")
    public static void skillCommands(GameTestHelper helper) throws CommandSyntaxException {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        player.setExperienceLevels(5);
        command(player, helper, "btm skill points @s testpack:apprentice add 2", 1);
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 2, "after add: " + SkillService.availablePoints(player, APPRENTICE));
        command(player, helper, "btm skill points @s testpack:apprentice set 5", 1);
        helper.assertTrue(SkillService.availablePoints(player, APPRENTICE) == 5, "after set: " + SkillService.availablePoints(player, APPRENTICE));

        command(player, helper, "btm skill unlock @s testpack:apprentice spring", 1);
        PowerService.changed(player);
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().contains("spring"), "unlock: " + SkillService.progress(player, APPRENTICE));
        command(player, helper, "btm skill points @s testpack:apprentice set 0", 1);
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().contains("spring") && SkillService.availablePoints(player, APPRENTICE) == 0,
                "after set 0: " + SkillService.progress(player, APPRENTICE));

        command(player, helper, "btm mastery set @s testpack:apprentice 2", 1);
        helper.assertTrue(SkillService.masteryLevel(player, APPRENTICE) == 2, "mastery level " + SkillService.masteryLevel(player, APPRENTICE));
        assertXp(helper, player, APPRENTICE, 30);
        command(player, helper, "btm mastery add @s testpack:apprentice 5", 1);
        assertXp(helper, player, APPRENTICE, 35);
        command(player, helper, "btm skill info @s testpack:apprentice", 1);

        command(player, helper, "btm skill reset @s testpack:apprentice", 1);
        helper.assertTrue(SkillService.progress(player, APPRENTICE).nodes().isEmpty() && player.experienceLevel == 5,
                "reset: level " + player.experienceLevel + ", " + SkillService.progress(player, APPRENTICE));
        command(player, helper, "btm skill reset @s testpack:apprentice", 0);

        assertCommandFails(player, helper, "btm skill unlock @s testpack:apprentice nope", "commands.btm.skill.unknown_node");
        assertCommandFails(player, helper, "btm skill points @s testpack:frost_step add 1", "commands.btm.skill.no_points");
        assertCommandFails(player, helper, "btm skill info @s testpack:blink", "commands.btm.skill.no_tree");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hugePointsKeepNodes(GameTestHelper helper) throws CommandSyntaxException {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        buy(player, "power_shot");
        command(player, helper, "btm skill points @s testpack:apprentice set 2147483647", 1);
        command(player, helper, "btm skill points @s testpack:apprentice add 2147483647", 0);
        SkillService.reconcile(player);
        SkillProgress p = SkillService.progress(player, APPRENTICE);
        helper.assertTrue(p.nodes().contains("power_shot") && p.bonusPoints() == SkillProgress.MAX_BONUS, "after huge set: " + p);
        helper.succeed();
    }

    // ---- Sync payload.

    @GameTest(template = "empty")
    public static void syncCarriesSkillData(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, key(APPRENTICE));
        SkillService.set(player, APPRENTICE, new SkillProgress(List.of("power_shot"), Set.of(), Map.of(), 12, 5, Map.of(), Map.of()));
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        PowerService.changed(player);
        player.channel.flushOutbound();
        PowerSyncPayload payload = player.channel.outboundMessages().stream()
                .filter(m -> m instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof PowerSyncPayload)
                .map(m -> (PowerSyncPayload) ((ClientboundCustomPayloadPacket) m).payload()).reduce((a, b) -> b).orElseThrow();

        PowerView apprentice = payload.unlocked().stream().filter(v -> v.id().equals(APPRENTICE)).findFirst().orElseThrow();
        List<AbilityView> abilities = apprentice.sets().get(0).abilities();
        helper.assertTrue(args(abilities.get(0).description()).contains("6"), "blast " + abilities.get(0).description());
        helper.assertTrue(!abilities.get(0).locked() && !abilities.get(1).locked() && abilities.get(2).locked(), "locked " + abilities);
        helper.assertTrue(apprentice.mastery().equals(Optional.of(new MasteryView(1, 3, 2, 20))), "mastery " + apprentice.mastery());
        TreeView tree = apprentice.tree().orElseThrow();
        helper.assertTrue(tree.points() == 5 && !tree.xpLevels(), "tree " + tree);
        helper.assertTrue(node(tree, "power_shot").owned() && !node(tree, "focus").owned(), "owned " + tree.nodes());
        List<Object> focus = args(node(tree, "focus").effect());
        helper.assertTrue(focus.contains("6") && focus.contains("9"), "focus effect " + node(tree, "focus").effect());
        assertKey(helper, node(tree, "quick_shot").effect(), "skill.btm.effect.upgrade_seconds");
        helper.assertTrue(args(node(tree, "quick_shot").effect()).containsAll(List.of("2", "1.7")), "quick_shot effect " + node(tree, "quick_shot").effect());
        NodeView spring = node(tree, "spring");
        helper.assertTrue(spring.condition().isPresent() && !spring.conditionMet(), "spring " + spring);

        CodexView pyromancer = payload.codex().stream().filter(c -> c.id().equals(ResourceLocation.parse("btm:pyromancer"))).findFirst().orElseThrow();
        helper.assertTrue(!pyromancer.unlocked(), "pyromancer unlocked");
        assertKey(helper, pyromancer.hint(), "advancements.btm.ember.kindled.description");
        helper.assertTrue(payload.codex().stream().anyMatch(c -> c.id().equals(APPRENTICE) && c.unlocked()), "apprentice not in codex");
        helper.assertTrue(payload.found() == payload.codex().stream().filter(CodexView::unlocked).count() && payload.total() == payload.codex().size(),
                "found " + payload.found() + "/" + payload.total());
        helper.assertTrue(payload.universes().stream().anyMatch(u -> u.name().getContents() instanceof TranslatableContents t
                && t.getKey().equals("universe.btm.base") && u.total() == 3), "universes " + payload.universes());

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        PowerSyncPayload.STREAM_CODEC.encode(buf, payload);
        PowerSyncPayload decoded = PowerSyncPayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(decoded.equals(payload), "round trip: " + payload + " -> " + decoded);
        helper.succeed();
    }

    private static NodeView node(TreeView tree, String id) {
        return tree.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
    }

    private static List<Object> args(Component text) {
        return List.of(((TranslatableContents) text.getContents()).getArgs());
    }

    private static void assertCommandFails(ServerPlayer player, GameTestHelper helper, String command, String key) {
        try {
            command(player, helper, command, 0);
            helper.fail(command + " succeeded");
        } catch (CommandSyntaxException e) {
            assertKey(helper, e.getRawMessage() instanceof Component c ? c : null, key);
        }
    }

    private static Ability blast(ServerPlayer player) {
        return SkillService.effective(player, APPRENTICE).power().sets().get(0).abilities().get(0);
    }

    private static void assertXp(GameTestHelper helper, ServerPlayer player, ResourceLocation power, long expected) {
        long xp = SkillService.progress(player, power).masteryXp();
        helper.assertTrue(xp == expected, power + " mastery xp " + xp + ", expected " + expected);
    }

    private static void assertBuys(GameTestHelper helper, ServerPlayer player, ResourceLocation power, String node) {
        Component refusal = SkillService.buy(player, power, node);
        helper.assertTrue(refusal == null, node + " refused: " + refusal);
    }

    private static SkillProgress bonus(int points) {
        return new SkillProgress(List.of(), Set.of(), Map.of(), 0, points, Map.of(), Map.of());
    }

    /** Owns exactly these apprentice nodes, with 10 bonus points so reconcile keeps them. */
    private static void buy(ServerPlayer player, String... nodes) {
        SkillService.set(player, APPRENTICE, new SkillProgress(List.of(nodes), Set.of(), Map.of(), 0, 10, Map.of(), Map.of()));
        PowerService.changed(player);
    }

    private static ResourceKey<Power> key(ResourceLocation id) {
        return ResourceKey.create(BtmRegistries.POWER, id);
    }

    private static SkillProgress owning(List<String> nodes, long masteryXp) {
        return new SkillProgress(nodes, Set.of(), Map.of(), masteryXp, 0, Map.of(), Map.of());
    }

    private static Registry<Power> powers(GameTestHelper helper) {
        return helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.POWER);
    }

    private static DataResult<SkillTree> parse(String json) {
        return SkillTree.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    /** A one-node tree (node "overkill") with this effect fails {@link SkillTrees#check} with a message containing {@code message}. */
    private static void assertCheckFails(GameTestHelper helper, Power power, String effect, String message) {
        DataResult<SkillTree> result = parse("{\"nodes\":[{\"id\":\"overkill\",\"x\":0,\"y\":0,\"effect\":{" + effect + "}}]}")
                .flatMap(tree -> SkillTrees.check(tree, power));
        helper.assertTrue(result.error().map(e -> e.message().contains(message)).orElse(false), "expected \"" + message + "\", got " + result);
    }
}
