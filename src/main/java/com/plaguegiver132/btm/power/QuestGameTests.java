package com.plaguegiver132.btm.power;

import static com.plaguegiver132.btm.power.PowerGameTests.assertKey;
import static com.plaguegiver132.btm.power.PowerGameTests.command;
import static com.plaguegiver132.btm.power.PowerGameTests.survival;
import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.network.PowerSyncPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.CodexView;
import com.plaguegiver132.btm.network.PowerSyncPayload.QuestView;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.universe.BtmRegistries;

import io.netty.buffer.Unpooled;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Power Cores and quests, on the example pack's Frost Heart: no {@code unlock}, a two-step quest and a core strays drop. */
@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class QuestGameTests {
    private static final ResourceLocation HEART = ResourceLocation.parse("testpack:frost_heart");
    private static final ResourceKey<Power> HEART_KEY = ResourceKey.create(BtmRegistries.POWER, HEART);

    // ---- Power Cores.

    @GameTest(template = "empty")
    public static void coreUnlocksAndIsUsedUp(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        useCore(player, core(HEART));
        helper.assertTrue(owns(player), "not unlocked: " + PowerService.get(player));
        helper.assertTrue(player.getMainHandItem().isEmpty(), "core left: " + player.getMainHandItem());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void uselessCoreIsKept(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        PowerService.unlock(player, HEART_KEY);
        useCore(player, core(HEART));
        assertKey(helper, player.messages.getLast(), "message.btm.core.owned");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "owned power's core used up");
        useCore(player, core(ResourceLocation.parse("testpack:nope")));
        assertKey(helper, player.messages.getLast(), "message.btm.core.unknown");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "unknown power's core used up");
        useCore(player, BeyondTheMultiverse.POWER_CORE.toStack());
        assertKey(helper, player.messages.getLast(), "message.btm.core.unknown");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "empty core used up");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void straysDropCore(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        Entity stray = EntityType.STRAY.create(helper.getLevel());
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(EntityType.STRAY.getDefaultLootTable());
        LootParams.Builder params = new LootParams.Builder(helper.getLevel()).withParameter(LootContextParams.THIS_ENTITY, stray)
                .withParameter(LootContextParams.ORIGIN, stray.position()).withParameter(LootContextParams.DAMAGE_SOURCE, player.damageSources().generic());
        helper.assertTrue(cores(table, params).isEmpty(), "core without a player kill");
        List<ItemStack> cores = cores(table, params.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player));
        helper.assertTrue(!cores.isEmpty() && cores.size() < 100, "cores in 1000 kills: " + cores.size());
        helper.assertTrue(cores.stream().allMatch(c -> HEART.equals(c.get(BeyondTheMultiverse.POWER_COMPONENT))), "components: " + cores.getFirst().getComponents());
        helper.succeed();
    }

    /** The README's recipe. */
    @GameTest(template = "empty")
    public static void recipeGivesCore(GameTestHelper helper) {
        Recipe<?> recipe = Recipe.CODEC.parse(ops(helper), JsonParser.parseString("""
                {
                  "type": "minecraft:crafting_shaped",
                  "category": "misc",
                  "pattern": ["III", "ISI", "III"],
                  "key": { "I": { "item": "minecraft:blue_ice" }, "S": { "item": "minecraft:nether_star" } },
                  "result": { "id": "btm:power_core", "count": 1, "components": { "btm:power": "testpack:frost_heart" } }
                }""")).getOrThrow();
        ItemStack result = recipe.getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(BeyondTheMultiverse.POWER_CORE) && HEART.equals(result.get(BeyondTheMultiverse.POWER_COMPONENT)), "result " + result);
        helper.succeed();
    }

    // ---- Quests.

    @GameTest(template = "empty")
    public static void questStepsCountInOrder(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        killStrays(player, 3);
        assertProgress(helper, player, 0, 0);
        arrive(player);
        assertProgress(helper, player, 1, 0);
        assertKey(helper, player.messages.getLast(), "message.btm.quest.next");
        CriteriaTriggers.LOCATION.trigger(player);
        assertProgress(helper, player, 1, 0);
        killStrays(player, 9); // all in this tick
        assertProgress(helper, player, 1, 9);
        assertKey(helper, player.messages.getLast(), "message.btm.quest.progress");
        helper.assertTrue(player.getData(PowerAttachments.SYNC_DUE) && !owns(player), "after 9: " + PowerService.get(player));
        killStrays(player, 1);
        helper.assertTrue(owns(player) && !player.getData(PowerAttachments.QUESTS).containsKey(HEART), "after 10: " + player.getData(PowerAttachments.QUESTS));

        // The power is owned: nothing listens any more.
        int shown = player.messages.size();
        arrive(player);
        killStrays(player, 1);
        helper.assertTrue(player.messages.size() == shown && player.getData(PowerAttachments.QUESTS).isEmpty(), "still listening: " + player.messages);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void renewingNeverDoubleCounts(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        arrive(player);
        for (int i = 0; i < 5; i++) PowerService.changed(player);
        killStrays(player, 1);
        assertProgress(helper, player, 1, 1);
        for (int i = 0; i < 5; i++) PowerService.changed(player);
        killStrays(player, 2);
        assertProgress(helper, player, 1, 3);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void questSurvivesRespawnAndSave(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        arrive(player);
        killStrays(player, 4);
        Map<ResourceLocation, QuestProgress> all = player.getData(PowerAttachments.QUESTS);
        Codec<Map<ResourceLocation, QuestProgress>> codec = Codec.unboundedMap(ResourceLocation.CODEC, QuestProgress.CODEC);
        Tag tag = codec.encodeStart(NbtOps.INSTANCE, all).getOrThrow();
        helper.assertTrue(codec.parse(NbtOps.INSTANCE, tag).getOrThrow().equals(all), "round trip: " + tag);

        ServerPlayer respawned = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        assertProgress(helper, respawned, 1, 4);
        killStrays(respawned, 1);
        assertProgress(helper, respawned, 1, 5);
        PowerService.changed(respawned);
        killStrays(respawned, 1);
        assertProgress(helper, respawned, 1, 6);
        helper.succeed();
    }

    /** Own batch: a reload resets the advancements of every other test's players. */
    @GameTest(template = "empty", batch = "reload")
    public static void questSurvivesReload(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        arrive(player);
        killStrays(player, 2);
        MinecraftServer server = helper.getLevel().getServer();
        server.getPlayerList().reloadResources();
        assertProgress(helper, player, 1, 2);
        killStrays(player, 1);
        assertProgress(helper, player, 1, 3);

        Quest before = Quests.get(HEART).orElseThrow();
        server.reloadResources(server.getPackRepository().getSelectedIds()).join(); // what /reload runs
        helper.assertTrue(Quests.get(HEART).orElseThrow() != before, "quests not reloaded");
        killStrays(player, 1);
        assertProgress(helper, player, 1, 4);
        helper.succeed();
    }

    /** Saved progress that no longer fits an edited quest. */
    @GameTest(template = "empty")
    public static void editedQuestIsClamped(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        QuestService.set(player, HEART, new QuestProgress(0, 5));
        PowerService.changed(player);
        assertProgress(helper, player, 1, 0);
        QuestService.set(player, HEART, new QuestProgress(1, 10));
        PowerService.changed(player);
        helper.assertTrue(owns(player), "count at the needed count did not finish the quest");
        PowerService.revoke(player, HEART_KEY);
        QuestService.set(player, HEART, new QuestProgress(99, 0));
        PowerService.changed(player);
        helper.assertTrue(owns(player) && player.getData(PowerAttachments.QUESTS).isEmpty(), "step past the end: " + player.getData(PowerAttachments.QUESTS));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void revokeRestartsQuest(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        arrive(player);
        killStrays(player, 10);
        helper.assertTrue(PowerService.revoke(player, HEART_KEY), "revoke failed");
        assertProgress(helper, player, 0, 0);
        killStrays(player, 1);
        assertProgress(helper, player, 0, 0);
        arrive(player);
        assertProgress(helper, player, 1, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void coreMidQuestDropsProgress(GameTestHelper helper) {
        MockPlayer player = survival(mockPlayer(helper));
        arrive(player);
        killStrays(player, 4);
        useCore(player, core(HEART));
        helper.assertTrue(owns(player) && player.getData(PowerAttachments.QUESTS).isEmpty(), "progress kept: " + player.getData(PowerAttachments.QUESTS));
        PowerService.revoke(player, HEART_KEY);
        assertProgress(helper, player, 0, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void questErrorsNameFileAndStep(GameTestHelper helper) {
        String ok = "{\"text\":\"a\",\"criterion\":{\"trigger\":\"minecraft:tick\"}}";
        assertBroken(helper, "{\"steps\":[" + ok + ",{\"text\":\"b\",\"criterion\":{\"trigger\":\"minecraft:nope\"}}]}", "step 2");
        assertBroken(helper, "{\"steps\":[{\"text\":\"b\",\"count\":0,\"criterion\":{\"trigger\":\"minecraft:tick\"}}]}", "step 1: count must be between 1 and 10000");
        assertBroken(helper, "{\"steps\":[" + ok + "," + ok + ",{\"text\":\"b\"}]}", "step 3");
        assertBroken(helper, "{\"steps\":[]}", "1 to 32 steps");
        assertBroken(helper, "{\"steps\":[" + String.join(",", java.util.Collections.nCopies(33, ok)) + "]}", "1 to 32 steps");

        Quests.Loaded valid = load(helper, HEART, "{\"steps\":[" + ok + "]}");
        helper.assertTrue(valid.errors().isEmpty() && valid.quests().get(HEART).steps().getFirst().count() == 1, "valid: " + valid);
        Quests.Loaded missing = load(helper, ResourceLocation.parse("testpack:ghost_power"), "{\"steps\":[]}");
        helper.assertTrue(missing.quests().isEmpty() && missing.errors().isEmpty() && missing.warnings().size() == 1
                && missing.warnings().getFirst().contains("ghost_power"), "missing power: " + missing);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void powerWithoutUnlock(GameTestHelper helper) {
        Power power = powers(helper).get(HEART);
        helper.assertTrue(power != null && power.unlock().isEmpty(), "frost_heart: " + power);
        MockPlayer player = mockPlayer(helper);
        PowerService.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(PowerService.get(player).unlocked().isEmpty(), "unlocked at login: " + PowerService.get(player));
        helper.assertTrue(PowerService.unlock(player, HEART_KEY) && PowerService.revoke(player, HEART_KEY), "unlock and revoke");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void codexShowsQuest(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        arrive(player);
        killStrays(player, 3);
        PowerSyncPayload payload = sync(player);
        CodexView heart = payload.codex().stream().filter(v -> v.id().equals(HEART)).findFirst().orElseThrow();
        assertKey(helper, heart.hint(), "power.testpack.frost_heart.hint");
        helper.assertTrue(heart.quest().equals(Optional.of(new QuestView(List.of(Component.translatable("quest.testpack.frost_heart.arrive"),
                Component.translatable("quest.testpack.frost_heart.strays")), 2, 3, 10))), "quest " + heart.quest());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        PowerSyncPayload.STREAM_CODEC.encode(buf, payload);
        PowerSyncPayload decoded = PowerSyncPayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(decoded.equals(payload), "round trip: " + payload + " -> " + decoded);

        PowerService.unlock(player, HEART_KEY);
        helper.assertTrue(sync(player).codex().stream().filter(v -> v.id().equals(HEART)).allMatch(v -> v.quest().isEmpty()), "quest shown for an unlocked power");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void questCommands(GameTestHelper helper) throws CommandSyntaxException {
        MockPlayer player = mockPlayer(helper);
        command(player, helper, "btm quest reset @s testpack:frost_heart", 0);
        command(player, helper, "btm quest skip @s testpack:frost_heart", 1);
        assertProgress(helper, player, 1, 0);
        killStrays(player, 2);
        command(player, helper, "btm quest reset @s testpack:frost_heart", 1);
        assertProgress(helper, player, 0, 0);
        killStrays(player, 1);
        assertProgress(helper, player, 0, 0);
        command(player, helper, "btm quest skip @s testpack:frost_heart", 1);
        command(player, helper, "btm quest skip @s testpack:frost_heart", 1);
        helper.assertTrue(owns(player), "skipping every step did not unlock");
        command(player, helper, "btm quest skip @s testpack:frost_heart", 0);
        command(player, helper, "btm quest skip @s testpack:blink", 0); // no quest
        helper.succeed();
    }

    /** Finishes step 1; the test server has no Frost World to stand in. */
    private static void arrive(ServerPlayer player) {
        QuestService.skip(player, HEART_KEY);
    }

    private static void killStrays(ServerPlayer player, int count) {
        Entity stray = EntityType.STRAY.create(player.serverLevel());
        for (int i = 0; i < count; i++) CriteriaTriggers.PLAYER_KILLED_ENTITY.trigger(player, stray, player.damageSources().playerAttack(player));
    }

    private static ItemStack core(ResourceLocation power) {
        ItemStack stack = BeyondTheMultiverse.POWER_CORE.toStack();
        stack.set(BeyondTheMultiverse.POWER_COMPONENT, power);
        return stack;
    }

    private static void useCore(ServerPlayer player, ItemStack core) {
        player.setItemInHand(InteractionHand.MAIN_HAND, core);
        player.gameMode.useItem(player, player.level(), core, InteractionHand.MAIN_HAND);
    }

    /** The Power Cores in 1000 seeded rolls. */
    private static List<ItemStack> cores(LootTable table, LootParams.Builder builder) {
        LootParams params = builder.create(LootContextParamSets.ENTITY);
        return java.util.stream.LongStream.rangeClosed(1, 1000).boxed().flatMap(seed -> table.getRandomItems(params, seed).stream())
                .filter(stack -> stack.is(BeyondTheMultiverse.POWER_CORE)).toList();
    }

    private static boolean owns(ServerPlayer player) {
        return PowerService.get(player).unlocked().contains(HEART);
    }

    private static void assertProgress(GameTestHelper helper, ServerPlayer player, int step, int count) {
        QuestProgress progress = QuestService.progress(player, HEART);
        helper.assertTrue(progress.equals(new QuestProgress(step, count)) && !owns(player), "expected step " + step + " count " + count + ", got " + progress);
    }

    private static PowerSyncPayload sync(MockPlayer player) {
        player.channel.flushOutbound();
        player.channel.outboundMessages().clear();
        PowerService.sync(player);
        player.channel.flushOutbound();
        return player.channel.outboundMessages().stream()
                .filter(m -> m instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof PowerSyncPayload)
                .map(m -> (PowerSyncPayload) ((ClientboundCustomPayloadPacket) m).payload()).reduce((a, b) -> b).orElseThrow();
    }

    private static Registry<Power> powers(GameTestHelper helper) {
        return helper.getLevel().registryAccess().registryOrThrow(BtmRegistries.POWER);
    }

    private static DynamicOps<JsonElement> ops(GameTestHelper helper) {
        return helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
    }

    private static Quests.Loaded load(GameTestHelper helper, ResourceLocation id, String json) {
        return Quests.load(Map.of(id, JsonParser.parseString(json)), powers(helper)::containsKey, ops(helper));
    }

    private static void assertBroken(GameTestHelper helper, String json, String message) {
        Quests.Loaded loaded = load(helper, HEART, json);
        helper.assertTrue(loaded.quests().isEmpty() && loaded.errors().size() == 1 && loaded.errors().getFirst().contains(HEART.toString())
                && loaded.errors().getFirst().contains(message), "expected \"" + message + "\", got " + loaded);
    }
}
