package com.plaguegiver132.btm.power;

import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.Config;
import com.plaguegiver132.btm.network.OpenDevicePayload;
import com.plaguegiver132.btm.network.PowerCooldownPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload;
import com.plaguegiver132.btm.network.ScreenEffectPayload;
import com.plaguegiver132.btm.power.ability.DamageResistanceAbility;
import com.plaguegiver132.btm.power.ability.NightVisionAbility;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.travel.TravelService;
import com.plaguegiver132.btm.power.ability.EmberSoulAbility;
import com.plaguegiver132.btm.power.ability.EnergyBlastAbility;
import com.plaguegiver132.btm.power.ability.FireballAbility;
import com.plaguegiver132.btm.power.ability.FlameDashAbility;
import com.plaguegiver132.btm.power.ability.InfernoRingAbility;
import com.plaguegiver132.btm.power.ability.MeteorAbility;
import com.plaguegiver132.btm.power.ability.FlightAbility;
import com.plaguegiver132.btm.power.ability.LeapAbility;
import com.plaguegiver132.btm.power.ability.SpeedAbility;
import com.plaguegiver132.btm.power.ability.ChainLightningAbility;
import com.plaguegiver132.btm.power.ability.LightningBoltAbility;
import com.plaguegiver132.btm.power.ability.StaticChargeAbility;
import com.plaguegiver132.btm.power.ability.StormShieldAbility;
import com.plaguegiver132.btm.power.ability.ThunderLeapAbility;
import com.plaguegiver132.btm.power.ability.AbyssalSightAbility;
import com.plaguegiver132.btm.power.ability.GravityWellAbility;
import com.plaguegiver132.btm.power.ability.ShadowCloakAbility;
import com.plaguegiver132.btm.power.ability.VoidLanceAbility;
import com.plaguegiver132.btm.power.ability.VoidStepAbility;
import com.plaguegiver132.btm.network.ThreatsPayload;
import com.plaguegiver132.btm.universe.BtmRegistries;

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
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class PowerGameTests {
    private static final ResourceKey<Power> BRAWLER = test("brawler");
    private static final ResourceKey<Power> NIGHT_EYES = test("night_eyes");
    private static final ResourceKey<Power> BLINK = test("blink");
    private static final ResourceKey<Power> FLAME_FLIGHT = test("flame_flight");
    private static final ResourceLocation SLEEP_IN_BED = ResourceLocation.parse("minecraft:adventure/sleep_in_bed"); // unlocks the test Brawler
    private static final ResourceLocation MINE_DIAMOND = ResourceLocation.parse("minecraft:story/mine_diamond");
    private static final ResourceKey<Power> PYROMANCER = key("pyromancer");
    private static final ResourceKey<Power> STORMCALLER = key("stormcaller");
    private static final ResourceKey<Power> VOIDWALKER = key("voidwalker");

    @GameTest(template = "empty")
    public static void builtInPowersLoad(GameTestHelper helper) {
        Registry<Power> powers = helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.POWER);
        Power pyro = powers.get(PYROMANCER);
        helper.assertTrue(pyro != null && pyro.sets().size() == 1 && pyro.sets().get(0).abilities().size() == 5, "pyromancer: " + pyro);
        List<Ability> a = pyro.sets().get(0).abilities();
        helper.assertTrue(a.get(0) instanceof FireballAbility f && f.damage() == 6 && f.radius() == 2.5f && f.cooldown() == 40, "fireball: " + a.get(0));
        helper.assertTrue(a.get(1) instanceof FlameDashAbility d && d.distance() == 8 && d.cooldown() == 100, "flame dash: " + a.get(1));
        helper.assertTrue(a.get(2) instanceof InfernoRingAbility r && r.radius() == 6 && r.damage() == 5 && r.cooldown() == 240, "inferno ring: " + a.get(2));
        helper.assertTrue(a.get(3) instanceof MeteorAbility m && m.range() == 30 && m.radius() == 4 && m.damage() == 10 && m.cooldown() == 400, "meteor: " + a.get(3));
        helper.assertTrue(a.get(4) instanceof EmberSoulAbility e && e.burn() == 3, "ember soul: " + a.get(4));
        for (int i = 0; i < 5; i++) helper.assertTrue(a.get(i).active() == (i < 4), "ability " + i + " active " + a.get(i).active());
        helper.assertTrue(pyro.sets().get(0).icon(0).equals(ResourceLocation.parse("btm:textures/ability/fireball.png")), "icon " + pyro.sets().get(0).icon(0));

        Power storm = powers.get(STORMCALLER);
        helper.assertTrue(storm != null && storm.sets().size() == 1 && storm.sets().get(0).abilities().size() == 5, "stormcaller: " + storm);
        helper.assertTrue(storm.unlock().equals(Optional.of(ResourceLocation.parse("minecraft:adventure/kill_a_mob"))), "stormcaller unlock " + storm.unlock());
        List<Ability> s = storm.sets().get(0).abilities();
        helper.assertTrue(s.get(0) instanceof LightningBoltAbility b && b.range() == 32 && b.damage() == 7 && b.radius() == 1.5f && b.cooldown() == 60, "bolt: " + s.get(0));
        helper.assertTrue(s.get(1) instanceof ChainLightningAbility c && c.range() == 12 && c.hops() == 4 && c.hopRange() == 6 && c.damage() == 5 && c.cooldown() == 120, "chain: " + s.get(1));
        helper.assertTrue(s.get(2) instanceof ThunderLeapAbility l && l.radius() == 4 && l.damage() == 6 && l.cooldown() == 160, "leap: " + s.get(2));
        helper.assertTrue(s.get(3) instanceof StormShieldAbility sh && sh.duration() == 120 && sh.hearts() == 6 && sh.zap() == 3 && sh.cooldown() == 300, "shield: " + s.get(3));
        helper.assertTrue(s.get(4) instanceof StaticChargeAbility sc && sc.speed() == 0.2f && sc.hits() == 6 && sc.damage() == 4, "static: " + s.get(4));
        for (int i = 0; i < 5; i++) helper.assertTrue(s.get(i).active() == (i < 4), "storm ability " + i + " active " + s.get(i).active());
        helper.assertTrue(storm.sets().get(0).icon(4).equals(ResourceLocation.parse("btm:textures/ability/static_charge.png")), "icon " + storm.sets().get(0).icon(4));

        Power voidw = powers.get(VOIDWALKER);
        helper.assertTrue(voidw != null && voidw.sets().size() == 1 && voidw.sets().get(0).abilities().size() == 5, "voidwalker: " + voidw);
        helper.assertTrue(voidw.unlock().equals(Optional.of(ResourceLocation.parse("minecraft:story/enter_the_nether"))), "voidwalker unlock " + voidw.unlock());
        List<Ability> v = voidw.sets().get(0).abilities();
        helper.assertTrue(v.get(0) instanceof VoidStepAbility st && st.distance() == 12 && st.cooldown() == 60, "void step: " + v.get(0));
        helper.assertTrue(v.get(1) instanceof VoidLanceAbility la && la.length() == 24 && la.damage() == 8 && la.cooldown() == 100, "void lance: " + v.get(1));
        helper.assertTrue(v.get(2) instanceof GravityWellAbility g && g.range() == 20 && g.duration() == 60 && g.radius() == 3 && g.damage() == 6 && g.cooldown() == 280, "gravity well: " + v.get(2));
        helper.assertTrue(v.get(3) instanceof ShadowCloakAbility sc && sc.duration() == 100 && sc.speed() == 0.3f && sc.cooldown() == 360, "shadow cloak: " + v.get(3));
        helper.assertTrue(v.get(4) instanceof AbyssalSightAbility as && as.radius() == 16, "abyssal sight: " + v.get(4));
        for (int i = 0; i < 5; i++) helper.assertTrue(v.get(i).active() == (i < 4), "void ability " + i + " active " + v.get(i).active());
        helper.assertTrue(voidw.sets().get(0).icon(2).equals(ResourceLocation.parse("btm:textures/ability/gravity_well.png")), "icon " + voidw.sets().get(0).icon(2));

        // Every btm power's unlock advancement exists, and the old built-in powers are gone.
        for (Map.Entry<ResourceKey<Power>, Power> e : powers.entrySet()) {
            if (!e.getKey().location().getNamespace().equals("btm")) continue;
            ResourceLocation unlock = e.getValue().unlock().orElseThrow();
            helper.assertTrue(helper.getLevel().getServer().getAdvancements().get(unlock) != null,
                    e.getKey().location() + " unlock advancement " + unlock + " does not exist");
        }
        for (String old : List.of("brawler", "swift_stride", "night_eyes", "blink", "flame_flight"))
            helper.assertTrue(!powers.containsKey(ResourceLocation.fromNamespaceAndPath("btm", old)), "old power btm:" + old + " still loads");
        helper.succeed();
    }

    // The test pack's copies of the old powers drive the loadout tests; check the two-set one decodes as written.
    @GameTest(template = "empty")
    public static void testPowersLoad(GameTestHelper helper) {
        Power flame = helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.POWER).get(FLAME_FLIGHT);
        helper.assertTrue(flame != null && flame.sets().size() == 2 && flame.sets().get(0).abilities().size() == 2, "flame_flight: " + flame);
        List<Ability> flight = flame.sets().get(0).abilities();
        helper.assertTrue(flight.get(0) instanceof FlightAbility f && f.type() == BtmAbilities.FLIGHT.get() && f.speed() == 1.5f,
                "first ability: " + flight.get(0));
        helper.assertTrue(flight.get(1) instanceof EnergyBlastAbility b && b.type() == BtmAbilities.ENERGY_BLAST.get()
                && b.damage() == 6f && b.cooldown() == 40, "second ability: " + flight.get(1));
        helper.assertTrue(flame.sets().get(1).name().equals(Optional.of("power.testpack.flame_flight.set.inferno"))
                && flame.sets().get(1).abilities().get(0) instanceof EnergyBlastAbility b && b.damage() == 10f, "second set: " + flame.sets().get(1));
        helper.assertTrue(flame.sets().get(0).icon(1).equals(ResourceLocation.parse("btm:textures/ability/energy_blast.png")),
                "default ability icon " + flame.sets().get(0).icon(1));
        helper.succeed();
    }

    // The example pack is copied into the GameTest world, so a third-party power loads like a built-in one.
    @GameTest(template = "empty")
    public static void thirdPartyPowerLoads(GameTestHelper helper) {
        Power step = helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.POWER).get(ResourceLocation.parse("testpack:frost_step"));
        helper.assertTrue(step != null && step.sets().size() == 1 && step.sets().get(0).abilities().size() == 3, "frost_step: " + step);
        List<Ability> abilities = step.sets().get(0).abilities();
        helper.assertTrue(abilities.get(0) instanceof SpeedAbility s && s.amount() == 0.2f, "first ability: " + abilities.get(0));
        helper.assertTrue(abilities.get(1) instanceof LeapAbility l && l.power() == 1.0f && l.cooldown() == 40, "second ability: " + abilities.get(1));
        helper.assertTrue(abilities.get(2) instanceof DamageResistanceAbility r && r.amount() == 0.1f, "third ability: " + abilities.get(2));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void emptyAbilitiesFail(GameTestHelper helper) {
        DataResult<Power> result = Power.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"name\":\"x\",\"unlock\":\"minecraft:story/root\",\"abilities\":[]}"));
        helper.assertTrue(result.error().map(e -> e.message().contains("power has no abilities")).orElse(false), "got " + result);
        helper.succeed();
    }

    private static final String ABILITY = "{\"type\":\"btm:strength\"}";

    private static DataResult<Power> parsePower(String abilitiesFields) {
        return Power.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"name\":\"x\",\"unlock\":\"minecraft:story/root\"," + abilitiesFields + "}"));
    }

    private static String abilities(int n) {
        return "[" + String.join(",", java.util.Collections.nCopies(n, ABILITY)) + "]";
    }

    private static void assertFails(GameTestHelper helper, DataResult<Power> result, String message) {
        helper.assertTrue(result.error().map(e -> e.message().contains(message)).orElse(false), "expected \"" + message + "\", got " + result);
    }

    @GameTest(template = "empty")
    public static void tooManyAbilitiesFail(GameTestHelper helper) {
        helper.assertTrue(parsePower("\"abilities\":" + abilities(5)).result().isPresent(), "5 abilities refused");
        assertFails(helper, parsePower("\"abilities\":" + abilities(6)), "at most 5 abilities");
        assertFails(helper, parsePower("\"ability_sets\":[{\"abilities\":" + abilities(1) + "},{\"abilities\":" + abilities(6) + "}]"), "at most 5 abilities");
        assertFails(helper, parsePower("\"ability_sets\":[{\"abilities\":[]}]"), "power has no abilities");
        assertFails(helper, parsePower("\"ability_sets\":[]"), "power has no ability sets");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void abilitiesOrSetsNotBoth(GameTestHelper helper) {
        assertFails(helper, parsePower("\"abilities\":" + abilities(1) + ",\"ability_sets\":[{\"abilities\":" + abilities(1) + "}]"), "exactly one of");
        assertFails(helper, parsePower("\"description\":\"d\""), "exactly one of");
        Power power = parsePower("\"ability_sets\":[{\"name\":\"a\",\"abilities\":[{\"type\":\"btm:strength\",\"icon\":\"x:y.png\"}]},{\"abilities\":" + abilities(2) + "}]")
                .getOrThrow();
        helper.assertTrue(power.sets().size() == 2 && power.sets().get(0).name().equals(Optional.of("a")) && power.sets().get(1).name().isEmpty()
                && power.sets().get(1).abilities().size() == 2, "sets: " + power);
        helper.assertTrue(power.sets().get(0).icon(0).equals(ResourceLocation.parse("x:y.png"))
                && power.sets().get(1).icon(0).equals(ResourceLocation.parse("btm:textures/ability/strength.png")), "icons: " + power);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void advancementUnlocksPower(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        awardAll(player, SLEEP_IN_BED);
        PlayerPowers powers = PowerService.get(player);
        helper.assertTrue(powers.unlocked().contains(BRAWLER.location()), "not unlocked: " + powers);
        helper.assertTrue(powers.slots().get(0).equals(Optional.of(BRAWLER.location())), "not in slot 0: " + powers);
        helper.assertTrue(player.messages.stream().anyMatch(m -> m.getContents() instanceof TranslatableContents t
                && t.getKey().equals("message.btm.power_unlocked")), "no unlock message: " + player.messages);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipRules(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        assertKey(helper, PowerService.equip(player, 0, Optional.of(BRAWLER)), "message.btm.power_unavailable");
        helper.assertTrue(PowerService.get(player).slots().stream().allMatch(Optional::isEmpty), "locked power equipped");

        PowerService.unlock(player, BRAWLER);
        PlayerPowers before = PowerService.get(player);
        assertKey(helper, PowerService.equip(player, -1, Optional.of(BRAWLER)), "message.btm.power_unavailable");
        assertKey(helper, PowerService.equip(player, 3, Optional.of(BRAWLER)), "message.btm.power_unavailable");
        helper.assertTrue(PowerService.get(player).equals(before), "changed by refused equip");

        helper.assertTrue(PowerService.equip(player, 2, Optional.of(BRAWLER)) == null, "move refused");
        helper.assertTrue(PowerService.get(player).slots().equals(List.of(Optional.empty(), Optional.empty(), Optional.of(BRAWLER.location()))),
                "after move: " + PowerService.get(player));

        Pig pig = helper.spawn(EntityType.PIG, 1, 2, 1);
        player.setLastHurtMob(pig);
        PlayerPowers moved = PowerService.get(player);
        assertKey(helper, PowerService.equip(player, 0, Optional.of(BRAWLER)), "message.btm.power_in_combat");
        helper.assertTrue(PowerService.get(player).equals(moved), "changed in combat");
        player.setLastHurtMob(null);

        helper.assertTrue(PowerService.equip(player, 2, Optional.empty()) == null, "unequip refused");
        helper.assertTrue(PowerService.get(player).slots().stream().allMatch(Optional::isEmpty), "not emptied: " + PowerService.get(player));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void powersSurviveRespawn(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, BRAWLER);
        PowerService.unlock(player, BLINK);
        PowerService.equip(player, 2, Optional.of(BRAWLER));
        PlayerPowers before = PowerService.get(player);

        Tag tag = PlayerPowers.CODEC.encodeStart(NbtOps.INSTANCE, before).getOrThrow();
        PlayerPowers decoded = PlayerPowers.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        helper.assertTrue(decoded.equals(before), "codec round trip: " + before + " -> " + decoded);

        ServerPlayer respawned = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        helper.assertTrue(respawned != player && PowerService.get(respawned).equals(before), "after respawn: " + PowerService.get(respawned));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void slotsShrink(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, BRAWLER);
        PowerService.unlock(player, BLINK);
        PowerService.equip(player, 2, Optional.of(BLINK));
        PowerService.unlock(player, NIGHT_EYES); // auto-equips into slot 1
        helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "night eyes not applied: " + PowerService.get(player));
        int slots = Config.POWER_SLOTS.get();
        Config.POWER_SLOTS.set(1);
        try {
            PlayerPowers powers = PowerService.get(player);
            helper.assertTrue(powers.slots().equals(List.of(Optional.of(BRAWLER.location()))), "slots: " + powers);
            helper.assertTrue(powers.unlocked().equals(Set.of(BRAWLER.location(), BLINK.location(), NIGHT_EYES.location())), "unlocked: " + powers);
            PowerService.changed(player);
            helper.assertTrue(!player.hasEffect(MobEffects.NIGHT_VISION), "passive in a cut slot still on");
            helper.assertTrue(player.getData(PowerAttachments.POWERS).slots().equals(List.of(Optional.of(BRAWLER.location()))),
                    "saved slots: " + player.getData(PowerAttachments.POWERS));
        } finally {
            Config.POWER_SLOTS.set(slots);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void loginReconcile(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        awardAll(player, MINE_DIAMOND);
        // Forget the unlock the earn event gave, as if the pack arrived after the advancement.
        player.setData(PowerAttachments.POWERS, new PlayerPowers(Set.of(), List.of()));
        PowerService.onLogin(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(PowerService.get(player).unlocked().contains(NIGHT_EYES.location()), "not reconciled: " + PowerService.get(player));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void revokeRemovesAndResetsAdvancement(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        helper.assertTrue(PowerService.unlock(player, NIGHT_EYES), "grant failed");
        awardAll(player, MINE_DIAMOND);
        helper.assertTrue(PowerService.revoke(player, NIGHT_EYES), "revoke failed");
        PlayerPowers powers = PowerService.get(player);
        helper.assertTrue(!powers.unlocked().contains(NIGHT_EYES.location())
                && powers.slots().stream().allMatch(Optional::isEmpty), "still there: " + powers);
        helper.assertTrue(!player.getAdvancements().getOrStartProgress(advancement(player, MINE_DIAMOND)).isDone(), "advancement still done");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void revokeRemovesModifiers(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, BRAWLER);
        PowerService.revoke(player, BRAWLER);
        assertNoBtmModifiers(helper, player);
        helper.succeed();
    }

    /** An unrelated change leaves an unchanged passive alone: night vision is not removed and re-added. */
    @GameTest(template = "empty")
    public static void refreshKeepsUnchangedPassives(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, NIGHT_EYES);
        MobEffectInstance before = player.getEffect(MobEffects.NIGHT_VISION);
        PowerService.unlock(player, BRAWLER);
        helper.assertTrue(player.getEffect(MobEffects.NIGHT_VISION) == before, "night vision was re-added");
        helper.succeed();
    }

    /** A power gone while offline leaves no applied passive to undo; login still clears its night vision and flight. */
    @GameTest(template = "empty")
    public static void loginClearsOrphanedPassives(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, true, false, true));
        player.getAbilities().setFlyingSpeed(0.075f);
        player.getAbilities().flying = true;
        PowerService.onLogin(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(!player.hasEffect(MobEffects.NIGHT_VISION), "orphaned night vision left");
        helper.assertTrue(player.getAbilities().getFlyingSpeed() == 0.05f, "flying speed " + player.getAbilities().getFlyingSpeed());
        helper.assertTrue(!player.getAbilities().flying, "still flying");

        // Night vision from elsewhere and a game mode's own flight are not ours to clear.
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 600));
        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().flying = true;
        PowerService.onLogin(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "potion night vision removed");
        helper.assertTrue(player.getAbilities().flying, "creative flight stopped");
        helper.succeed();
    }

    // ---- Active abilities. The player stands above the 1x1x1 template and aims straight up, into the air the runner
    // clears above each test, so nothing reaches a neighbouring test.

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void energyBlastHitsAndCools(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, FLAME_FLIGHT);
        Pig pig = pigAbove(helper, player, 4);
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        helper.assertTrue(ActiveAbilities.use(player, 1), "first use refused");
        helper.assertTrue(!blasts(helper, player).isEmpty(), "no blast");
        helper.assertTrue(!ActiveAbilities.use(player, 1), "fired while cooling down");
        player.channel.flushOutbound();
        helper.assertTrue(player.channel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundCustomPayloadPacket p
                && p.payload().equals(new PowerCooldownPayload(FLAME_FLIGHT.location(), 0, 1, 40))), "no cooldown payload");
        helper.runAfterDelay(10, () -> helper.assertTrue(pig.getHealth() == pig.getMaxHealth() - 6, "pig health " + pig.getHealth()));
        helper.runAfterDelay(41, () -> {
            pig.discard();
            helper.assertTrue(ActiveAbilities.use(player, 1), "still cooling after 41 ticks");
            helper.succeed();
        });
    }

    // On the camera's centre ray the orb is hidden behind the shooter's head in third person: it must leave from the hand.
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void blastLeavesFromTheHand(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, FLAME_FLIGHT);
        helper.assertTrue(ActiveAbilities.use(player, 1), "use refused");
        EnergyBlastEntity blast = blasts(helper, player).get(0);
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        helper.runAfterDelay(2, () -> {
            Vec3 off = blast.getBoundingBox().getCenter().subtract(eye);
            double fromRay = off.subtract(look.scale(off.dot(look))).length();
            helper.assertTrue(off.dot(look) > 2 && fromRay > 0.3, "blast " + off.dot(look) + " along, " + fromRay + " off the camera ray");
            helper.assertTrue(Math.abs(blast.getDeltaMovement().length() - 1.5) < 1e-6 && blast.getDeltaMovement().normalize().dot(look) > 0.98,
                    "velocity " + blast.getDeltaMovement());
            blast.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void blastStopsAtBlocks(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, FLAME_FLIGHT);
        BlockPos wall = BlockPos.containing(player.getEyePosition().add(0, 2, 0));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        Pig pig = pigAbove(helper, player, 4);
        helper.assertTrue(ActiveAbilities.use(player, 1), "use refused");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(blasts(helper, player).isEmpty(), "blast still alive");
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "pig hurt through the wall");
            helper.assertTrue(helper.getLevel().getBlockState(wall).is(Blocks.STONE), "wall broken");
            helper.getLevel().removeBlock(wall, false);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void shortTeleportMovesForward(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, BLINK);
        Vec3 start = player.position();
        helper.assertTrue(ActiveAbilities.use(player, 0), "teleport refused in open air");
        double moved = player.position().subtract(start).dot(player.getLookAngle());
        helper.assertTrue(Math.abs(moved - 8) <= 0.5 && player.position().subtract(start).horizontalDistance() < 1e-6, "moved " + player.position().subtract(start));

        MockPlayer blocked = aimedUp(helper);
        PowerService.unlock(blocked, BLINK);
        // The block holding the point 0.5 above the eyes.
        BlockPos wall = BlockPos.containing(blocked.getX(), Math.floor(blocked.getEyeY() + 0.5), blocked.getZ());
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        Vec3 before = blocked.position();
        helper.assertTrue(!ActiveAbilities.use(blocked, 0), "teleported into a wall");
        helper.assertTrue(blocked.position().equals(before), "moved while refused");
        helper.getLevel().removeBlock(wall, false);
        helper.assertTrue(ActiveAbilities.use(blocked, 0), "refusal started the cooldown");
        helper.succeed();
    }

    /** Looking down at a floor: lands on it, ahead, not inside it. Stays within 5 blocks of the template. */
    @GameTest(template = "empty")
    public static void shortTeleportLandsOnFloor(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, BLINK);
        BlockPos below = BlockPos.containing(player.getX(), player.getY() - 1, player.getZ());
        for (int dz = -1; dz <= 6; dz++) helper.getLevel().setBlockAndUpdate(below.south(dz), Blocks.STONE.defaultBlockState());
        player.setYRot(0); // facing +Z
        player.setXRot(20);
        Vec3 start = player.position();
        helper.assertTrue(ActiveAbilities.use(player, 0), "teleport refused looking at the floor");
        Vec3 moved = player.position().subtract(start);
        helper.assertTrue(moved.z > 3 && Math.abs(moved.y) < 0.01, "moved " + moved);
        helper.assertTrue(helper.getLevel().noCollision(player), "inside blocks at " + player.position());
        for (int dz = -1; dz <= 6; dz++) helper.getLevel().removeBlock(below.south(dz), false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void leapLaunches(GameTestHelper helper) {
        MockPlayer player = placed(helper);
        PowerService.unlock(player, test("swift_stride"));
        player.setXRot(0);
        helper.assertTrue(ActiveAbilities.use(player, 1), "leap refused");
        helper.assertTrue(player.getDeltaMovement().y >= 0.6, "delta " + player.getDeltaMovement());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void useRules(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        helper.assertTrue(!ActiveAbilities.use(player, 0), "fired an empty slot");
        PowerService.unlock(player, FLAME_FLIGHT);
        helper.assertTrue(!ActiveAbilities.use(player, 5), "fired slot 5");
        helper.assertTrue(!ActiveAbilities.use(player, -1), "fired slot -1");
        helper.assertTrue(!ActiveAbilities.use(player, 0), "a passive ability slot fired");
        helper.assertTrue(!ActiveAbilities.use(player, 2), "fired past the set's last ability");
        player.spectator = true;
        helper.assertTrue(!ActiveAbilities.use(player, 1), "spectator fired");
        player.spectator = false;
        player.setHealth(0);
        helper.assertTrue(!ActiveAbilities.use(player, 1), "dead player fired");
        helper.assertTrue(blasts(helper, player).isEmpty(), "a blast spawned");

        MockPlayer brawler = aimedUp(helper);
        PowerService.unlock(brawler, BRAWLER);
        helper.assertTrue(!ActiveAbilities.use(brawler, 0), "a passives-only slot fired");
        helper.succeed();
    }

    // ---- The Pyromancer. Each area test runs in a batch of its own, so its fire reaches no other test's mobs or players.

    @GameTest(template = "empty", batch = "pyro_fireball", timeoutTicks = 60)
    public static void fireballBurstsInArea(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, PYROMANCER);
        Pig hit = pigAbove(helper, player, 5), near = pigAbove(helper, player, 5), far = pigAbove(helper, player, 5);
        near.moveTo(near.getX() + 1.5, near.getY(), near.getZ());
        far.moveTo(far.getX() + 6, far.getY(), far.getZ());
        helper.assertTrue(ActiveAbilities.use(player, 0), "fireball refused");
        helper.assertTrue(!ActiveAbilities.use(player, 0), "fired while cooling down");
        helper.assertTrue(!helper.getLevel().getEntitiesOfClass(FireballEntity.class, player.getBoundingBox().inflate(10), f -> f.getOwner() == player).isEmpty(), "no fireball");
        helper.succeedWhen(() -> {
            helper.assertTrue(Math.abs(hit.getHealth() - 4) < 1e-3 && hit.isOnFire(), "hit pig " + hit.getHealth() + " on fire " + hit.isOnFire());
            helper.assertTrue(near.getHealth() > 4 && near.getHealth() < 10 && near.isOnFire(), "near pig " + near.getHealth());
            helper.assertTrue(far.getHealth() == far.getMaxHealth() && !far.isOnFire(), "far pig hurt");
            helper.assertTrue(player.getHealth() == player.getMaxHealth() && !player.isOnFire(), "caster hurt");
            List.of(hit, near, far).forEach(Entity::discard);
        });
    }

    @GameTest(template = "empty", batch = "pyro_fireball_wall", timeoutTicks = 60)
    public static void fireballStopsAtBlocksAndBreaksNone(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, PYROMANCER);
        BlockPos wall = BlockPos.containing(player.getEyePosition().add(0, 2, 0));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        Pig pig = pigAbove(helper, player, 3.6); // just above the stone, inside the burst radius but shielded by it
        helper.assertTrue(ActiveAbilities.use(player, 0), "fireball refused");
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(FireballEntity.class, player.getBoundingBox().inflate(10), f -> f.getOwner() == player).isEmpty(), "fireball still alive");
            helper.assertTrue(helper.getLevel().getBlockState(wall).is(Blocks.STONE), "stone broken");
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth() && !pig.isOnFire(), "pig hurt through the stone");
            for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-2, -2, -2), wall.offset(2, 2, 2)))
                helper.assertTrue(!helper.getLevel().getBlockState(pos).is(Blocks.FIRE), "fire placed at " + pos);
            helper.getLevel().removeBlock(wall, false);
            pig.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "pyro_dash", timeoutTicks = 60)
    public static void flameDashStopsAtWallsAndBurns(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, PYROMANCER);
        player.setXRot(0);
        player.setYRot(0); // facing +Z
        Vec3 start = player.position();
        List<BlockPos> wall = new java.util.ArrayList<>();
        for (int dy = 0; dy < 3; dy++) wall.add(BlockPos.containing(start.x, start.y + dy, start.z + 4));
        wall.forEach(p -> helper.getLevel().setBlockAndUpdate(p, Blocks.STONE.defaultBlockState()));
        Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(start.x, start.y, start.z + 2);
        helper.getLevel().addFreshEntity(pig);
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        helper.assertTrue(ActiveAbilities.use(player, 1), "dash refused");
        Vec3 moved = player.position().subtract(start);
        helper.assertTrue(moved.z > 1.5 && player.getBoundingBox().maxZ <= start.z + 3.5 + 1e-6, "moved " + moved);
        helper.assertTrue(helper.getLevel().noCollision(player), "inside blocks at " + player.position());
        player.channel.flushOutbound();
        helper.assertTrue(player.channel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundCustomPayloadPacket p
                && p.payload() instanceof ScreenEffectPayload e && !e.shake()), "no FOV kick sent");
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.isOnFire(), "pig on the trail not burning");
            wall.forEach(p -> helper.assertTrue(helper.getLevel().getBlockState(p).is(Blocks.STONE), "wall broken"));
            wall.forEach(p -> helper.getLevel().removeBlock(p, false));
            pig.discard();
        });
    }

    @GameTest(template = "empty", batch = "pyro_ring", timeoutTicks = 60)
    public static void infernoRingHitsEachOnce(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, PYROMANCER);
        Vec3 c = player.position();
        Pig near = floatingPig(helper, c.add(3, 0, 0)), edge = floatingPig(helper, c.add(0, 0, -5)), out = floatingPig(helper, c.add(0, 0, 8));
        double nearY = near.getY();
        helper.assertTrue(ActiveAbilities.use(player, 2), "ring refused");
        helper.runAfterDelay(13, () -> {
            for (Pig pig : List.of(near, edge))
                helper.assertTrue(Math.abs(pig.getHealth() - 5) < 1e-3 && pig.isOnFire(), "pig " + pig.position().subtract(c) + " health " + pig.getHealth());
            helper.assertTrue(near.getDeltaMovement().y > 0.1 || near.getY() > nearY + 0.3, "not launched: " + near.getDeltaMovement());
            helper.assertTrue(out.getHealth() == out.getMaxHealth() && !out.isOnFire(), "pig outside the ring hurt");
            helper.assertTrue(player.getHealth() == player.getMaxHealth() && !player.isOnFire(), "caster hurt");
            List.of(near, edge, out).forEach(Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "pyro_meteor", timeoutTicks = 120)
    public static void meteorFallsOnTarget(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, PYROMANCER);
        helper.assertTrue(!ActiveAbilities.use(player, 3), "meteor fired at the sky");
        BlockPos floor = BlockPos.containing(player.getX(), player.getY() - 1, player.getZ()); // over the test's barrier roof
        List<BlockPos> stone = new java.util.ArrayList<>();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) stone.add(floor.offset(dx, 0, dz));
        stone.forEach(p -> helper.getLevel().setBlockAndUpdate(p, Blocks.STONE.defaultBlockState()));
        Vec3 ground = Vec3.atBottomCenterOf(floor.above());
        Pig centre = floatingPig(helper, ground), side = floatingPig(helper, ground.add(0, 0, 2)), out = floatingPig(helper, ground.add(0, 0, 6.5));
        player.setXRot(90);
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        helper.assertTrue(ActiveAbilities.use(player, 3), "meteor refused");
        helper.succeedWhen(() -> {
            helper.assertTrue(centre.isDeadOrDying(), "pig at the centre alive with " + centre.getHealth());
            helper.assertTrue(side.getHealth() < side.getMaxHealth() && side.isOnFire(), "pig 2 blocks off: " + side.getHealth());
            helper.assertTrue(out.getHealth() == out.getMaxHealth(), "pig outside hurt");
            stone.forEach(p -> helper.assertTrue(helper.getLevel().getBlockState(p).is(Blocks.STONE), "block broken at " + p));
            player.channel.flushOutbound();
            helper.assertTrue(player.channel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundCustomPayloadPacket p
                    && p.payload() instanceof ScreenEffectPayload e && e.shake()), "no camera shake sent");
            stone.forEach(p -> helper.getLevel().removeBlock(p, false));
            List.of(centre, side, out).forEach(Entity::discard);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void emberSoulPassive(GameTestHelper helper) {
        MockPlayer player = survival(placed(helper));
        PowerService.unlock(player, PYROMANCER);
        MobEffectInstance fire = player.getEffect(MobEffects.FIRE_RESISTANCE);
        helper.assertTrue(fire != null && fire.isInfiniteDuration(), "no endless fire resistance");
        Pig attacker = helper.spawn(EntityType.PIG, 1, 2, 1);
        attacker.setNoAi(true);
        // ServerPlayer ignores damage for its first 60 ticks (spawn protection), so hit it after that.
        helper.runAfterDelay(65, () -> {
            player.hurt(player.damageSources().indirectMagic(attacker, attacker), 1); // ability damage: direct == owner, but not melee
            helper.assertTrue(!attacker.isOnFire(), "ability damage set its caster alight");
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().mobAttack(attacker), 2);
            helper.assertTrue(attacker.isOnFire(), "melee attacker not set alight");
            player.setLastHurtByMob(null); // out of the fight, so the power may be unequipped
            PowerService.equip(player, 0, Optional.empty());
            helper.assertTrue(!player.hasEffect(MobEffects.FIRE_RESISTANCE), "fire resistance left after unequip");
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600));
            PowerService.unlock(player, NIGHT_EYES); // any refresh: a potion's fire resistance is not ours to remove
            helper.assertTrue(player.hasEffect(MobEffects.FIRE_RESISTANCE), "potion fire resistance removed");
            attacker.discard();
            helper.succeed();
        });
    }

    // ---- The Stormcaller. Area tests in their own batches, like the Pyromancer's.

    @GameTest(template = "empty", batch = "storm_bolt", timeoutTicks = 40)
    public static void lightningBoltStrikesTarget(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, STORMCALLER);
        helper.assertTrue(!ActiveAbilities.use(player, 0), "bolt fired at the sky");
        player.setXRot(0);
        player.setYRot(0); // facing +Z
        Vec3 c = player.position();
        Pig hit = floatingPig(helper, c.add(0, 1.2, 6)), out = floatingPig(helper, c.add(3, 1.2, 6)); // in the crosshair's path
        helper.assertTrue(ActiveAbilities.use(player, 0), "bolt refused");
        helper.assertTrue(!ActiveAbilities.use(player, 0), "fired while cooling down");
        helper.assertTrue(Math.abs(hit.getHealth() - 3) < 1e-3 && !hit.isOnFire(), "struck pig " + hit.getHealth() + " on fire " + hit.isOnFire());
        helper.assertTrue(out.getHealth() == out.getMaxHealth(), "pig 3 blocks off hurt");
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "caster hurt");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(Entity.class, hit.getBoundingBox().inflate(40), e -> e instanceof net.minecraft.world.entity.LightningBolt).isEmpty(), "vanilla lightning spawned");
        helper.runAfterDelay(5, () -> {
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(hit.position()).offset(-2, -2, -2), BlockPos.containing(hit.position()).offset(2, 2, 2)))
                helper.assertTrue(!helper.getLevel().getBlockState(pos).is(Blocks.FIRE), "fire placed at " + pos);
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(Pig.class, hit.getBoundingBox().inflate(1)).contains(hit), "pig converted");
            List.of(hit, out).forEach(Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "storm_chain", timeoutTicks = 40)
    public static void chainLightningHopsFive(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, STORMCALLER);
        player.setXRot(0);
        player.setYRot(0);
        helper.assertTrue(!ActiveAbilities.use(player, 1), "chain fired with nothing in the cone");
        Vec3 c = player.position();
        List<Pig> line = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) line.add(floatingPig(helper, c.add(i * 4, 0, 5))); // 4 apart: each the next one's nearest
        Pig behind = floatingPig(helper, c.add(0, 0, -4));
        helper.assertTrue(ActiveAbilities.use(player, 1), "chain refused");
        helper.runAfterDelay(12, () -> {
            for (int i = 0; i < 5; i++) helper.assertTrue(Math.abs(line.get(i).getHealth() - 5) < 1e-3, "hop " + i + " health " + line.get(i).getHealth());
            helper.assertTrue(line.get(5).getHealth() == line.get(5).getMaxHealth(), "sixth pig hit: more than 4 hops");
            helper.assertTrue(behind.getHealth() == behind.getMaxHealth(), "pig behind the caster hit");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "caster hurt");
            line.forEach(Entity::discard);
            behind.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "storm_leap", timeoutTicks = 120)
    public static void thunderLeapLaunchesAndSlams(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, STORMCALLER);
        player.setXRot(0);
        player.setYRot(0);
        Vec3 c = player.position();
        Pig near = floatingPig(helper, c.add(2, 0, 0)), out = floatingPig(helper, c.add(-7, 0, 0));
        // The mock player has no connection ticking it, so run the player tick (and its tick events) here. ServerPlayer
        // ignores damage for its first 60 ticks (spawn protection), so test the fall damage after that.
        int[] ticks = {0};
        helper.onEachTick(() -> {
            player.doTick();
            int t = ++ticks[0];
            if (t == 65) {
                player.setOnGround(false);
                helper.assertTrue(ActiveAbilities.use(player, 2), "leap refused");
                helper.assertTrue(player.getDeltaMovement().y > 0.5 && player.getDeltaMovement().z > 0.5, "not launched: " + player.getDeltaMovement());
                helper.assertTrue(ThunderLeapAbility.leaping(player), "not leaping");
                player.hurt(player.damageSources().fall(), 10);
                helper.assertTrue(player.getHealth() == player.getMaxHealth(), "fall damage while leaping: " + player.getHealth());
                // The mock player never moves by itself: land it where it left.
                player.setDeltaMovement(Vec3.ZERO);
                player.teleportTo(c.x, c.y, c.z);
                player.setOnGround(true);
            } else if (t == 72) {
                helper.assertTrue(!ThunderLeapAbility.leaping(player), "still leaping after landing");
                helper.assertTrue(near.getHealth() < near.getMaxHealth() - 3, "pig 2 blocks off: " + near.getHealth());
                helper.assertTrue(near.getDeltaMovement().x > 0.1 || near.getX() > c.x + 2.2, "pig not knocked back: " + near.getDeltaMovement());
                helper.assertTrue(out.getHealth() == out.getMaxHealth(), "pig outside hurt");
                helper.assertTrue(player.getHealth() == player.getMaxHealth(), "caster hurt");
                List.of(near, out).forEach(Entity::discard);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "storm_shield", timeoutTicks = 220)
    public static void stormShieldAbsorbsAndZaps(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper); // open air: pigs in the template's floor suffocate
        PowerService.unlock(player, STORMCALLER);
        Pig attacker = floatingPig(helper, player.position().add(1.5, 0, 0));
        int[] ticks = {0};
        helper.onEachTick(() -> {
            player.doTick(); // see thunderLeapLaunchesAndSlams
            int t = ++ticks[0];
            if (t == 65) {
                helper.assertTrue(ActiveAbilities.use(player, 3), "shield refused");
                MobEffectInstance absorption = player.getEffect(MobEffects.ABSORPTION);
                helper.assertTrue(absorption != null && absorption.getAmplifier() == 2, "absorption " + absorption);
                helper.assertTrue(StormShieldAbility.shielded(player), "not shielded");
                float before = attacker.getHealth();
                player.hurt(player.damageSources().mobAttack(attacker), 2);
                helper.assertTrue(Math.abs(attacker.getHealth() - before + 3) < 1e-3, "attacker not zapped: " + before + " -> " + attacker.getHealth());
                helper.assertTrue(player.getHealth() == player.getMaxHealth(), "absorption didn't take the hit");
            } else if (t == 190) {
                helper.assertTrue(!player.hasEffect(MobEffects.ABSORPTION), "absorption left after the shield");
                helper.assertTrue(!StormShieldAbility.shielded(player), "still shielded");
                attacker.discard();
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "storm_static")
    public static void staticChargeSpeedAndDischarge(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper); // open air: pigs in the template's floor suffocate
        double base = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        PowerService.unlock(player, STORMCALLER);
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - base * 1.2) < 1e-6, "speed " + player.getAttributeValue(Attributes.MOVEMENT_SPEED));
        Pig pig = floatingPig(helper, player.position().add(1.5, 0, 0));
        for (int i = 0; i < 6; i++) {
            pig.invulnerableTime = 0;
            pig.hurt(player.damageSources().playerAttack(player), 0.5f);
        }
        helper.assertTrue(Math.abs(pig.getHealth() - 3) < 1e-3, "after 6 hits " + pig.getHealth()); // 5 x 0.5, then 0.5 + 4
        pig.invulnerableTime = 0;
        pig.hurt(player.damageSources().playerAttack(player), 0.5f);
        helper.assertTrue(Math.abs(pig.getHealth() - 2.5) < 1e-3, "charge not reset: " + pig.getHealth());
        PowerService.equip(player, 0, Optional.empty());
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - base) < 1e-6, "speed after unequip " + player.getAttributeValue(Attributes.MOVEMENT_SPEED));
        pig.discard();
        helper.succeed();
    }

    // ---- The Voidwalker. Area tests in their own batches, like the others.

    @GameTest(template = "empty", batch = "void_step")
    public static void voidStepStopsAtWalls(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, VOIDWALKER);
        Vec3 start = player.position();
        helper.assertTrue(ActiveAbilities.use(player, 0), "void step refused in open air");
        helper.assertTrue(Math.abs(player.position().y - start.y - 12) <= 0.5 && player.position().subtract(start).horizontalDistance() < 1e-6, "moved " + player.position().subtract(start));
        helper.assertTrue(!ActiveAbilities.use(player, 0), "stepped while cooling down");

        MockPlayer blocked = aimedUp(helper);
        PowerService.unlock(blocked, VOIDWALKER);
        BlockPos ceiling = BlockPos.containing(blocked.getX(), Math.floor(blocked.getEyeY() + 5), blocked.getZ());
        helper.getLevel().setBlockAndUpdate(ceiling, Blocks.STONE.defaultBlockState());
        Vec3 before = blocked.position();
        helper.assertTrue(ActiveAbilities.use(blocked, 0), "void step refused under a high ceiling");
        helper.assertTrue(blocked.getBoundingBox().maxY <= ceiling.getY() + 1e-6 && blocked.position().y > before.y + 2, "went through the ceiling: " + blocked.position().subtract(before));
        helper.assertTrue(helper.getLevel().noCollision(blocked), "inside blocks at " + blocked.position());
        helper.assertTrue(helper.getLevel().getBlockState(ceiling).is(Blocks.STONE), "ceiling broken");
        helper.getLevel().removeBlock(ceiling, false);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "void_lance", timeoutTicks = 40)
    public static void voidLancePiercesAndStopsAtBlocks(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, VOIDWALKER);
        Pig first = pigAbove(helper, player, 4), second = pigAbove(helper, player, 10), beyond = pigAbove(helper, player, 17), aside = pigAbove(helper, player, 6);
        aside.moveTo(aside.getX() + 2.5, aside.getY(), aside.getZ());
        BlockPos wall = BlockPos.containing(player.getEyePosition().add(0, 13, 0));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        helper.assertTrue(ActiveAbilities.use(player, 1), "lance refused");
        helper.assertTrue(!ActiveAbilities.use(player, 1), "fired while cooling down");
        for (Pig pig : List.of(first, second)) helper.assertTrue(Math.abs(pig.getHealth() - 2) < 1e-3, "pierced pig health " + pig.getHealth());
        helper.assertTrue(beyond.getHealth() == beyond.getMaxHealth(), "pig behind the stone hit");
        helper.assertTrue(aside.getHealth() == aside.getMaxHealth(), "pig beside the beam hit");
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "caster hurt");
        helper.assertTrue(helper.getLevel().getBlockState(wall).is(Blocks.STONE), "stone broken");
        helper.getLevel().removeBlock(wall, false);
        List.of(first, second, beyond, aside).forEach(Entity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "void_well", timeoutTicks = 120)
    public static void gravityWellPullsThenCollapses(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, VOIDWALKER);
        BlockPos ceiling = BlockPos.containing(player.getEyePosition().add(0, 8, 0));
        helper.getLevel().setBlockAndUpdate(ceiling, Blocks.STONE.defaultBlockState());
        Vec3 centre = GravityWellAbility.centre(player, 20);
        helper.assertTrue(centre.y < ceiling.getY() && centre.y > ceiling.getY() - 1.5, "centre " + centre + " under ceiling " + ceiling);
        Pig pulled = floatingPig(helper, centre.add(5, -0.45, 0)), out = floatingPig(helper, centre.add(0, -0.45, 11));
        pulled.setNoAi(false); // a no-AI mob never moves by its velocity
        double startDistance = pulled.getBoundingBox().getCenter().distanceTo(centre);
        helper.assertTrue(ActiveAbilities.use(player, 2), "well refused");
        helper.runAfterDelay(30, () -> {
            double d = pulled.getBoundingBox().getCenter().distanceTo(centre);
            helper.assertTrue(d < startDistance - 1.5, "not pulled in: " + startDistance + " -> " + d);
            helper.assertTrue(pulled.getHealth() == pulled.getMaxHealth(), "hurt before the collapse");
        });
        helper.runAfterDelay(66, () -> {
            helper.assertTrue(pulled.getHealth() < pulled.getMaxHealth() - 3, "collapse missed the pulled pig: " + pulled.getHealth());
            helper.assertTrue(out.getHealth() == out.getMaxHealth() && out.position().distanceTo(centre.add(0, -0.45, 11)) < 0.01, "pig outside the pull touched");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "caster hurt");
            helper.assertTrue(helper.getLevel().getBlockState(ceiling).is(Blocks.STONE), "ceiling broken");
            helper.getLevel().removeBlock(ceiling, false);
            List.of(pulled, out).forEach(Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "void_cloak", timeoutTicks = 140)
    public static void shadowCloakHidesAndEnds(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        MockPlayer striker = aimedUp(helper);
        double base = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        PowerService.unlock(player, VOIDWALKER);
        PowerService.unlock(striker, VOIDWALKER);
        Pig hunter = floatingPig(helper, player.position().add(3, 0, 0)), target = floatingPig(helper, striker.position().add(0, 0, 1.5));
        hunter.setTarget(player);
        int[] ticks = {0};
        helper.onEachTick(() -> {
            player.doTick(); // see thunderLeapLaunchesAndSlams
            striker.doTick();
            int t = ++ticks[0];
            if (t == 1) {
                helper.assertTrue(ActiveAbilities.use(player, 3), "cloak refused");
                MobEffectInstance invis = player.getEffect(MobEffects.INVISIBILITY);
                helper.assertTrue(invis != null && !invis.isVisible(), "no particle-free invisibility: " + invis);
                helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - base * 1.3) < 1e-6, "speed " + player.getAttributeValue(Attributes.MOVEMENT_SPEED));
                helper.assertTrue(hunter.getTarget() == null, "hunter still on the cloaked player");
                // Attacking ends the cloak early.
                helper.assertTrue(ActiveAbilities.use(striker, 3), "striker's cloak refused");
                target.hurt(striker.damageSources().playerAttack(striker), 1);
                helper.assertTrue(!ShadowCloakAbility.cloaked(striker) && !striker.hasEffect(MobEffects.INVISIBILITY), "cloak survived an attack");
                helper.assertTrue(Math.abs(striker.getAttributeValue(Attributes.MOVEMENT_SPEED) - base) < 1e-6, "striker speed " + striker.getAttributeValue(Attributes.MOVEMENT_SPEED));
            } else if (t == 50) {
                helper.assertTrue(ShadowCloakAbility.cloaked(player), "cloak ended early");
            } else if (t == 106) {
                helper.assertTrue(!ShadowCloakAbility.cloaked(player) && !player.hasEffect(MobEffects.INVISIBILITY), "cloak outlived its duration");
                helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - base) < 1e-6, "speed after the cloak " + player.getAttributeValue(Attributes.MOVEMENT_SPEED));
                List.of(hunter, target).forEach(Entity::discard);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "void_sight")
    public static void abyssalSightPassive(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, VOIDWALKER);
        MobEffectInstance sight = player.getEffect(MobEffects.NIGHT_VISION);
        helper.assertTrue(sight != null && sight.isInfiniteDuration(), "no endless night vision: " + sight);
        PowerService.unlock(player, BRAWLER); // any refresh keeps it
        helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "night vision dropped on refresh");
        Pig hunter = floatingPig(helper, player.position().add(4, 0, 0)), idle = floatingPig(helper, player.position().add(-4, 0, 0)), far = floatingPig(helper, player.position().add(0, 0, 20));
        hunter.setTarget(player);
        far.setTarget(player);
        AbyssalSightAbility ability = (AbyssalSightAbility) PowerService.powers(player).get(VOIDWALKER).sets().get(0).abilities().get(4);
        helper.assertTrue(ability.hunters(player).equals(List.of(hunter)), "hunters " + ability.hunters(player));
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        ability.sync(player);
        player.channel.flushOutbound();
        helper.assertTrue(player.channel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundCustomPayloadPacket p
                && p.payload() instanceof ThreatsPayload t && t.ids().equals(List.of(hunter.getId()))), "hunter ids not sent");
        PowerService.equip(player, 0, Optional.empty());
        helper.assertTrue(!player.hasEffect(MobEffects.NIGHT_VISION), "night vision left after unequip");
        player.channel.flushOutbound();
        helper.assertTrue(player.channel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundCustomPayloadPacket p
                && p.payload() instanceof ThreatsPayload t && t.ids().isEmpty()), "outline not cleared on unequip");
        List.of(hunter, idle, far).forEach(Entity::discard);
        helper.succeed();
    }

    /** A no-AI, no-gravity pig with its feet at {@code feet}. */
    private static Pig floatingPig(GameTestHelper helper, Vec3 feet) {
        Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(feet.x, feet.y, feet.z);
        helper.getLevel().addFreshEntity(pig);
        return pig;
    }

    /** A mock player standing 3 above the template, its chunks force-loaded, looking straight up. */
    static MockPlayer aimedUp(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 3, 0.5));
        player.teleportTo(pos.x, pos.y, pos.z);
        player.setXRot(-90);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) helper.getLevel().setChunkForced(player.chunkPosition().x + dx, player.chunkPosition().z + dz, true);
        }
        return player;
    }

    /** A no-AI, no-gravity pig centred {@code distance} blocks above the player's eyes. */
    static Pig pigAbove(GameTestHelper helper, ServerPlayer player, double distance) {
        Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(player.getX(), player.getEyeY() + distance - pig.getBbHeight() / 2, player.getZ());
        helper.getLevel().addFreshEntity(pig);
        return pig;
    }

    private static List<EnergyBlastEntity> blasts(GameTestHelper helper, ServerPlayer player) {
        // Only this player's: neighbouring tests fire blasts too.
        return helper.getLevel().getEntitiesOfClass(EnergyBlastEntity.class, player.getBoundingBox().inflate(40), b -> b.getOwner() == player);
    }

    @GameTest(template = "empty")
    public static void powerCommands(GameTestHelper helper) throws CommandSyntaxException {
        MockPlayer player = mockPlayer(helper);
        command(player, helper, "btm power grant @s testpack:blink", 1);
        helper.assertTrue(PowerService.get(player).unlocked().contains(BLINK.location()), "grant: " + PowerService.get(player));
        command(player, helper, "btm power revoke @s testpack:blink", 1);
        helper.assertTrue(PowerService.get(player).unlocked().isEmpty(), "revoke: " + PowerService.get(player));
        command(player, helper, "btm power list @s", 0);
        try {
            command(player, helper, "btm power grant @s btm:nope", 0);
            helper.fail("unknown power accepted");
        } catch (CommandSyntaxException e) {
            helper.assertTrue(e.getRawMessage() instanceof Component c && c.getContents() instanceof TranslatableContents t
                    && t.getKey().equals("commands.btm.power.unknown"), "unknown power: " + e.getRawMessage());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void universeCountsPowers(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        assertEmberCount(helper, player, 0);
        PowerService.unlock(player, PYROMANCER);
        assertEmberCount(helper, player, 1);
        // The base universe lists all three signature powers.
        int[] base = PowerService.universeCount(player, helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.UNIVERSE).get(ResourceLocation.parse("btm:base")));
        helper.assertTrue(base[0] == 1 && base[1] == 3, "base count " + base[0] + "/" + base[1]);

        OpenDevicePayload payload = new OpenDevicePayload(TravelService.visibleFor(player));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        OpenDevicePayload.STREAM_CODEC.encode(buf, payload);
        OpenDevicePayload decoded = OpenDevicePayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(decoded.equals(payload), "round trip: " + payload + " -> " + decoded);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void passivesApplyAndRemove(GameTestHelper helper) {
        MockPlayer player = survival(placed(helper));
        double base = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        PowerService.unlock(player, BRAWLER);
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == base + 3, "attack " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        // ServerPlayer ignores damage for its first 60 ticks (spawn protection), so hit it after that.
        helper.runAfterDelay(65, () -> {
            assertDamage(helper, player, 8.5f);
            PowerService.equip(player, 0, Optional.empty());
            helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == base, "attack after unequip " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
            assertDamage(helper, player, 10f);
            assertNoBtmModifiers(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void flightStopsOnUnequip(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        PowerService.unlock(player, FLAME_FLIGHT);
        helper.assertTrue(player.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) > 0, "no creative flight");
        helper.assertTrue(Math.abs(player.getAbilities().getFlyingSpeed() - 0.075f) < 1e-6, "flying speed " + player.getAbilities().getFlyingSpeed());
        player.getAbilities().flying = true;
        PowerService.unlock(player, BLINK); // a refresh while flying keeps the player flying
        helper.assertTrue(player.getAbilities().flying, "a refresh stopped flight");
        PowerService.equip(player, 0, Optional.empty());
        helper.assertTrue(player.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) == 0, "creative flight left");
        helper.assertTrue(player.getAbilities().getFlyingSpeed() == 0.05f, "flying speed " + player.getAbilities().getFlyingSpeed());
        helper.assertTrue(!player.getAbilities().flying, "still flying");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nightVisionRefreshes(GameTestHelper helper) {
        MockPlayer player = placed(helper);
        PowerService.unlock(player, NIGHT_EYES);
        helper.assertTrue(infiniteNightVision(player), "no infinite night vision");
        player.removeAllEffects();
        int[] ticks = {0};
        // The mock player has no connection ticking it, so run the player tick (and its tick events) here.
        helper.onEachTick(() -> {
            player.doTick();
            if (++ticks[0] < 21) return;
            helper.assertTrue(infiniteNightVision(player), "night vision not re-applied");
            PowerService.equip(player, 0, Optional.empty());
            helper.assertTrue(!player.hasEffect(MobEffects.NIGHT_VISION), "night vision left");
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 600));
            new NightVisionAbility().remove(player, ResourceLocation.fromNamespaceAndPath("btm", "power/0/0"));
            helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "potion night vision removed");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void passivesReturnAfterRespawn(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, BRAWLER);
        PowerService.unlock(player, NIGHT_EYES);
        ServerPlayer respawned = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        helper.assertTrue(respawned.getAttributeValue(Attributes.ATTACK_DAMAGE) == respawned.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) + 3,
                "attack after respawn " + respawned.getAttributeValue(Attributes.ATTACK_DAMAGE));
        helper.assertTrue(infiniteNightVision(respawned), "no night vision after respawn");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void syncSentOnChange(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        PowerService.unlock(player, BRAWLER);
        player.channel.flushOutbound();
        List<PowerSyncPayload> syncs = player.channel.outboundMessages().stream()
                .filter(m -> m instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof PowerSyncPayload)
                .map(m -> (PowerSyncPayload) ((ClientboundCustomPayloadPacket) m).payload()).toList();
        helper.assertTrue(!syncs.isEmpty(), "no sync sent");
        PowerSyncPayload payload = syncs.get(syncs.size() - 1);
        helper.assertTrue(payload.unlocked().size() == 1 && payload.unlocked().get(0).id().equals(BRAWLER.location())
                && payload.unlocked().get(0).sets().size() == 1 && payload.unlocked().get(0).sets().get(0).abilities().size() == 2
                && payload.unlocked().get(0).sets().get(0).abilities().stream().noneMatch(PowerSyncPayload.AbilityView::active), "payload " + payload);
        helper.assertTrue(payload.slots() == 3 && payload.equipped().get(0).equals(Optional.of(BRAWLER.location()))
                && payload.selected() == 0 && payload.sets().equals(List.of(0, 0, 0)), "slots " + payload);
        int total = helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.POWER).size();
        helper.assertTrue(payload.found() == 1 && payload.total() == total, "found " + payload.found() + "/" + payload.total());

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        PowerSyncPayload.STREAM_CODEC.encode(buf, payload);
        PowerSyncPayload decoded = PowerSyncPayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(decoded.equals(payload), "round trip: " + payload + " -> " + decoded);
        helper.succeed();
    }

    // ---- Loadouts: up to 3 equipped powers, one selected, each with its selected ability set.

    @GameTest(template = "empty")
    public static void switchPowerCyclesAndSkipsEmpty(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        helper.assertTrue(!PowerService.switchPower(player), "switched with nothing equipped");
        PowerService.unlock(player, BRAWLER); // slot 0, selected
        PowerService.unlock(player, BLINK);   // slot 1
        PowerService.unlock(player, NIGHT_EYES); // slot 2
        PowerService.equip(player, 1, Optional.empty());
        helper.assertTrue(PowerService.get(player).selected() == 0, "first unlock not selected: " + PowerService.get(player));
        helper.assertTrue(PowerService.switchPower(player) && PowerService.get(player).selected() == 2, "skip empty: " + PowerService.get(player));
        helper.assertTrue(player.messages.get(player.messages.size() - 1).getContents() instanceof TranslatableContents t
                && t.getKey().equals("power.testpack.night_eyes"), "action bar: " + player.messages);
        helper.assertTrue(PowerService.switchPower(player) && PowerService.get(player).selected() == 0, "wrap: " + PowerService.get(player));
        // Unequipping the selected power moves the selection to a filled slot.
        PowerService.equip(player, 0, Optional.empty());
        helper.assertTrue(PowerService.get(player).selected() == 2, "after unequip: " + PowerService.get(player));
        // Switching is allowed in a fight.
        player.setLastHurtMob(helper.spawn(EntityType.PIG, 1, 2, 1));
        PowerService.equip(player, 0, Optional.of(BRAWLER));
        helper.assertTrue(PowerService.get(player).slots().get(0).isEmpty(), "equipped in a fight");
        PowerService.unlock(player, FLAME_FLIGHT); // slot 0
        helper.assertTrue(PowerService.switchPower(player) && PowerService.get(player).selected() == 0, "switch in a fight: " + PowerService.get(player));
        player.setLastHurtMob(null);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void switchSetCycles(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, BLINK);        // slot 0, one set
        PowerService.unlock(player, FLAME_FLIGHT); // slot 1, two sets
        helper.assertTrue(!PowerService.switchSet(player), "switched a one-set power");
        PowerService.switchPower(player);
        helper.assertTrue(PowerService.switchSet(player) && PowerService.get(player).selectedSet() == 1, "set 2: " + PowerService.get(player));
        helper.assertTrue(player.messages.get(player.messages.size() - 1).getContents() instanceof TranslatableContents t
                && t.getKey().equals("message.btm.power_selected"), "action bar: " + player.messages);
        // Switching power away and back keeps the power's set.
        PowerService.switchPower(player);
        PowerService.switchPower(player);
        helper.assertTrue(PowerService.get(player).selectedSet() == 1, "set forgotten: " + PowerService.get(player));
        helper.assertTrue(PowerService.switchSet(player) && PowerService.get(player).selectedSet() == 0, "wrap: " + PowerService.get(player));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void movingSelectedPowerKeepsSelectionAndSet(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        PowerService.unlock(player, BLINK);        // slot 0
        PowerService.unlock(player, FLAME_FLIGHT); // slot 1
        PowerService.switchPower(player);          // select flame flight
        PowerService.switchSet(player);            // its set 2
        helper.assertTrue(PowerService.equip(player, 2, Optional.of(FLAME_FLIGHT)) == null, "move refused");
        PlayerPowers powers = PowerService.get(player);
        helper.assertTrue(powers.selected() == 2 && powers.selectedPower().equals(Optional.of(FLAME_FLIGHT.location())), "selection lost: " + powers);
        helper.assertTrue(powers.selectedSet() == 1, "set reset: " + powers);
        // Moving a power onto the slot it already holds changes nothing.
        helper.assertTrue(PowerService.equip(player, 2, Optional.of(FLAME_FLIGHT)) == null && PowerService.get(player).equals(powers),
                "re-equip changed: " + PowerService.get(player));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void abilityKeyFiresSelectedPowerOnly(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, BLINK);        // slot 0, selected
        PowerService.unlock(player, FLAME_FLIGHT); // slot 1
        helper.assertTrue(!ActiveAbilities.use(player, 1), "blink has no second ability");
        helper.assertTrue(blasts(helper, player).isEmpty(), "a non-selected power fired");
        Vec3 start = player.position();
        helper.assertTrue(ActiveAbilities.use(player, 0) && player.position().distanceTo(start) > 7, "blink did not fire");
        PowerService.switchPower(player);
        helper.assertTrue(ActiveAbilities.use(player, 1) && blasts(helper, player).size() == 1, "flame flight's blast did not fire");
        blasts(helper, player).forEach(Entity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cooldownSurvivesSwitching(GameTestHelper helper) {
        MockPlayer player = aimedUp(helper);
        PowerService.unlock(player, FLAME_FLIGHT); // slot 0, selected
        PowerService.unlock(player, BLINK);        // slot 1
        helper.assertTrue(ActiveAbilities.use(player, 1), "blast refused");
        PowerService.switchPower(player);
        PowerService.switchPower(player);
        helper.assertTrue(!ActiveAbilities.use(player, 1), "cooldown reset by switching power");
        // The Inferno set's blast has its own cooldown; switching sets back keeps the first one running.
        PowerService.switchSet(player);
        helper.assertTrue(ActiveAbilities.use(player, 0), "inferno blast refused");
        PowerService.switchSet(player);
        helper.assertTrue(!ActiveAbilities.use(player, 1), "cooldown reset by switching set");
        blasts(helper, player).forEach(Entity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void passivesStayOnWhenNotSelected(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        double base = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        PowerService.unlock(player, FLAME_FLIGHT); // slot 0, selected
        PowerService.unlock(player, BRAWLER);      // slot 1
        player.getAbilities().flying = true;
        PowerService.switchSet(player); // flight is in set 1, Inferno is selected now
        helper.assertTrue(player.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) > 0 && player.getAbilities().flying, "flight off after a set switch");
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == base + 3, "brawler off while not selected");
        PowerService.switchPower(player);
        helper.assertTrue(player.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) > 0 && player.getAbilities().flying, "flight off after a power switch");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oldSaveTrimsToThreeSlots(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        Set<ResourceLocation> all = Set.of(BRAWLER.location(), BLINK.location(), NIGHT_EYES.location(), FLAME_FLIGHT.location());
        PlayerPowers old = new PlayerPowers(all, List.of(Optional.of(BRAWLER.location()), Optional.empty(), Optional.of(BLINK.location()),
                Optional.of(NIGHT_EYES.location()), Optional.of(FLAME_FLIGHT.location()), Optional.empty()));
        // An old save has no "selected" or "sets": decode it from NBT without them, then point the selection at a cut slot.
        net.minecraft.nbt.CompoundTag tag = (net.minecraft.nbt.CompoundTag) PlayerPowers.CODEC.encodeStart(NbtOps.INSTANCE, old).getOrThrow();
        tag.remove("selected");
        tag.remove("sets");
        PlayerPowers decoded = PlayerPowers.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        player.setData(PowerAttachments.POWERS, new PlayerPowers(decoded.unlocked(), decoded.slots(), 4, List.of(0, 0, 9, 0, 1, 0)));
        PowerService.changed(player);
        PlayerPowers powers = PowerService.get(player);
        helper.assertTrue(powers.slots().equals(List.of(Optional.of(BRAWLER.location()), Optional.empty(), Optional.of(BLINK.location())))
                && powers.selected() == 0 && powers.sets().equals(List.of(0, 0, 0)), "normalised: " + powers);
        helper.assertTrue(player.getData(PowerAttachments.POWERS).equals(powers), "not saved: " + player.getData(PowerAttachments.POWERS));
        helper.succeed();
    }

    /** The gametest server's default game mode is creative, which may fly and takes no damage. */
    static MockPlayer survival(MockPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    /** A mock player standing inside the test structure, so the level ticks it. */
    static MockPlayer placed(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.teleportTo(pos.x, pos.y, pos.z);
        return player;
    }

    private static void assertDamage(GameTestHelper helper, ServerPlayer player, float expected) {
        player.setHealth(20);
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().generic(), 10);
        float taken = 20 - player.getHealth();
        helper.assertTrue(Math.abs(taken - expected) < 1e-3, "took " + taken + ", expected " + expected);
    }

    static void assertNoBtmModifiers(GameTestHelper helper, ServerPlayer player) {
        BuiltInRegistries.ATTRIBUTE.holders().forEach(attribute -> {
            var instance = player.getAttributes().hasAttribute(attribute) ? player.getAttribute(attribute) : null;
            if (instance == null) return;
            instance.getModifiers().forEach(m -> helper.assertTrue(!m.id().getNamespace().equals("btm"), "modifier left: " + m.id()));
        });
    }

    private static boolean infiniteNightVision(ServerPlayer player) {
        MobEffectInstance effect = player.getEffect(MobEffects.NIGHT_VISION);
        return effect != null && effect.isInfiniteDuration();
    }

    // An advancement with no display block: NeoForge's AdvancementEarnEvent never fires for those.
    @GameTest(template = "empty")
    public static void hiddenAdvancementUnlocksPower(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        awardAll(player, ResourceLocation.parse("testpack:hidden_gift"));
        helper.assertTrue(PowerService.get(player).unlocked().contains(ResourceLocation.parse("testpack:hidden_gift")), "not unlocked: " + PowerService.get(player));
        helper.succeed();
    }

    // minecraft:end/root unlocks Blink and is also the End planet's lock, so it must stay earned.
    @GameTest(template = "empty")
    public static void revokeKeepsPlanetLockAdvancement(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        ResourceLocation endRoot = ResourceLocation.parse("minecraft:end/root");
        awardAll(player, endRoot);
        helper.assertTrue(PowerService.revoke(player, BLINK), "revoke failed");
        helper.assertTrue(!PowerService.get(player).unlocked().contains(BLINK.location()), "still unlocked");
        helper.assertTrue(player.getAdvancements().getOrStartProgress(advancement(player, endRoot)).isDone(), "planet lock advancement revoked");
        helper.succeed();
    }

    static void command(ServerPlayer player, GameTestHelper helper, String command, int expected) throws CommandSyntaxException {
        int result = player.server.getCommands().getDispatcher().execute(command, player.createCommandSourceStack().withPermission(2).withSuppressedOutput());
        helper.assertTrue(result == expected, command + " returned " + result);
    }

    // Not through visibleFor: the GameTest server drops datapack dimensions, so the Ember universe has no planets there.
    private static void assertEmberCount(GameTestHelper helper, ServerPlayer player, int found) {
        var ember = helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.UNIVERSE).get(ResourceLocation.parse("btm:ember"));
        int[] count = PowerService.universeCount(player, ember);
        helper.assertTrue(count[0] == found && count[1] == 1, "ember count " + count[0] + "/" + count[1]);
    }

    /** One of the test pack's powers (copies of the first built-in powers, kept for the loadout tests). */
    private static ResourceKey<Power> test(String name) {
        return ResourceKey.create(BtmRegistries.POWER, ResourceLocation.fromNamespaceAndPath("testpack", name));
    }

    private static ResourceKey<Power> key(String name) {
        return ResourceKey.create(BtmRegistries.POWER, ResourceLocation.fromNamespaceAndPath("btm", name));
    }

    static AdvancementHolder advancement(ServerPlayer player, ResourceLocation id) {
        return player.server.getAdvancements().get(id);
    }

    static void awardAll(ServerPlayer player, ResourceLocation id) {
        AdvancementHolder holder = advancement(player, id);
        for (String criterion : holder.value().criteria().keySet()) player.getAdvancements().award(holder, criterion);
    }

    static void assertKey(GameTestHelper helper, Component message, String key) {
        helper.assertTrue(message != null && message.getContents() instanceof TranslatableContents t && t.getKey().equals(key),
                "expected " + key + ", got " + message);
    }
}
