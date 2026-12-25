package com.plaguegiver132.btm.check;

import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.check.PackChecker.Problem;
import com.plaguegiver132.btm.network.CheckAssetsPayload;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.advancements.Criterion;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** {@code /btm check}, on the example packs and on broken files laid over the server's own. */
@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class PackCheckerGameTests {
    private static final String POWER = "{\"name\":\"My Power\",\"abilities\":[{\"type\":\"btm:leap\"}]}";
    private static final String NODE = "\"id\":\"a\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"unlock\",\"ability\":0}";
    private static final String TICK = "{\"steps\":[{\"text\":\"Wait\",\"criterion\":{\"trigger\":\"minecraft:tick\"}}]}";

    // ---- No false alarms.

    @GameTest(template = "empty")
    public static void shippedPacksAreClean(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        PackChecker.Result result = PackChecker.check(server, server.getResourceManager(), Optional.empty());
        Set<String> namespaces = Set.of("btm", "minecraft", "mypack", "testpack");
        helper.assertTrue(result.files() >= 30 && result.assets().stream().allMatch(a -> namespaces.contains(a.file().getNamespace())), "files: " + result);
        // This server never creates datapack dimensions.
        List<Problem> other = result.problems().stream().filter(p -> p.error() || !p.message().endsWith("is not loaded yet; restart the world to load it")).toList();
        helper.assertTrue(other.isEmpty(), "problems: " + other);
        helper.assertTrue(result.problems().stream().anyMatch(p -> p.text().equals(
                "data/mypack/btm/planet/my_planet.json: dimension mypack:my_planet is not loaded yet; restart the world to load it")), "restart: " + result.problems());
        helper.succeed();
    }

    /** Every advancement of vanilla, NeoForge and the packs is right, so a field reported here is one the recorder missed. */
    @GameTest(template = "empty")
    public static void vanillaCriteriaHaveNoUnknownFields(GameTestHelper helper) throws IOException {
        List<String> found = new ArrayList<>();
        int criteria = 0;
        for (Map.Entry<ResourceLocation, Resource> file : helper.getLevel().getServer().getResourceManager()
                .listResources("advancement", f -> f.getPath().endsWith(".json")).entrySet()) {
            try (Reader reader = file.getValue().openAsReader()) {
                for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("criteria").entrySet()) {
                    FieldRecorder fields = new FieldRecorder();
                    Criterion.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(fields), e.getValue())
                            .ifError(error -> found.add(file.getKey() + " " + e.getKey() + ": " + error.message()));
                    fields.unknown(e.getValue()).forEach(u -> found.add(file.getKey() + " " + e.getKey() + ": " + u));
                    criteria++;
                }
            }
        }
        helper.assertTrue(found.isEmpty() && criteria > 1000, criteria + " criteria, " + found.size() + " problems: " + found.stream().limit(20).toList());
        helper.succeed();
    }

    // ---- One test per check.

    @GameTest(template = "empty")
    public static void invalidJson(GameTestHelper helper) {
        assertProblems(helper, Map.of("btm/power/p.json", "{\"name\": ", "btm/quest/p.json", "{\"steps\":\n [x]}"),
                "✖btm/power/p.json: not valid JSON: ", "✖btm/quest/p.json: not valid JSON: unexpected text at line 2 ");
        helper.succeed();
    }

    /** 50000 brackets overflow the stack in a codec's error message; the check has to survive that. */
    @GameTest(template = "empty")
    public static void deeplyNestedJson(GameTestHelper helper) {
        String deep = "[".repeat(50_000) + "]".repeat(50_000);
        assertProblems(helper, Map.of("btm/power/p.json", "{\"name\":" + deep + "}", "btm/quest/p.json", "{\"steps\":" + deep + "}",
                        "btm/skill_tree/p.json", "{\"nodes\":" + deep + "}"),
                "✖btm/power/p.json: nested too deeply", "✖btm/quest/p.json: nested too deeply", "✖btm/skill_tree/p.json: nested too deeply");
        helper.succeed();
    }

    /** As in the game a missing tag is empty, not an error; an entry added while the world is open only needs a restart. */
    @GameTest(template = "empty")
    public static void tagsAndEntriesNotLoadedYet(GameTestHelper helper) {
        String quest = "{\"steps\":[{\"text\":\"a\",\"criterion\":{\"trigger\":\"minecraft:location\",\"conditions\":{\"player\":{\"location\":{\"biomes\":\"%s\"}}}}}]}";
        Map<String, String> files = Map.of("btm/power/p.json", POWER, "worldgen/biome/made.json", "{}", "tags/worldgen/biome/cold.json", "{\"values\":[]}");
        assertProblems(helper, with(files, "btm/quest/p.json", quest.formatted("#broken:cold")));
        assertProblems(helper, with(files, "btm/quest/p.json", quest.formatted("#broken:hot")),
                "⚠btm/quest/p.json: tag #broken:hot (worldgen/biome) does not exist, so it matches nothing");
        assertProblems(helper, with(files, "btm/quest/p.json", quest.formatted("broken:made")),
                "⚠btm/quest/p.json: worldgen/biome broken:made is not loaded yet; restart the world to load it");
        assertProblems(helper, with(files, "btm/quest/p.json", quest.formatted("broken:nope")), "✖btm/quest/p.json: Quest broken:p step 1: ");
        helper.assertTrue(helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getTagNames().noneMatch(t -> t.location().getNamespace().equals("broken")),
                "the check added a tag to the live registry");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undecodableFiles(GameTestHelper helper) {
        assertProblems(helper, Map.of("btm/power/p.json", "{\"nmae\":\"x\",\"extra_thing\":1,\"abilities\":[{\"type\":\"btm:leap\"}]}"),
                "✖btm/power/p.json: missing field \"name\"", "⚠btm/power/p.json: unknown field \"nmae\", did you mean \"name\"?");
        assertProblems(helper, Map.of("btm/power/p.json", "{\"name\":\"x\",\"abilities\":[{\"type\":\"btm:laep\"}]}"),
                "✖btm/power/p.json: unknown btm:ability_type \"btm:laep\"");
        assertProblems(helper, Map.of("btm/power/p.json", "{\"name\":\"x\",\"abilities\":[{\"type\":\"btm:summon\",\"entity\":\"minecraft:wofl\"}]}"),
                "✖btm/power/p.json: unknown minecraft:entity_type \"minecraft:wofl\"");
        assertProblems(helper, Map.of("btm/planet/p.json", "{\"gravity\":0}"), "✖btm/planet/p.json: gravity must be greater than 0");
        assertProblems(helper, Map.of("btm/universe/u.json", "{\"number\":\"1\",\"name\":\"x\"}"), "✖btm/universe/u.json: missing field \"dimensions\"");
        assertProblems(helper, Map.of("btm/power/p.json", POWER, "btm/quest/p.json", "{\"steps\":[{\"text\":\"a\"}]}",
                        "btm/skill_tree/p.json", "{\"nodes\":[{" + NODE + ",\"cost\":101}]}"),
                "✖btm/quest/p.json: Quest broken:p step 1: missing field \"criterion\"", "✖btm/skill_tree/p.json: Skill tree broken:p node a: cost must be between");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unknownFields(GameTestHelper helper) {
        assertProblems(helper, Map.of("btm/power/p.json", "{\"_note\":\"ok\",\"name\":\"x\",\"wibblewobble\":1,\"abilities\":[{\"type\":\"btm:leap\",\"cooldwon\":3}]}",
                        "btm/skill_tree/p.json", "{\"nodes\":[{" + NODE + ",\"requries\":[]}]}",
                        "btm/quest/p.json", "{\"steps\":[{\"text\":\"a\",\"criterion\":{\"trigger\":\"minecraft:player_killed_entity\",\"conditions\":"
                                + "{\"entity\":{\"type\":\"minecraft:zombie\",\"locatoin\":{}},\"kiling_blow\":{}}}}]}"),
                "⚠btm/power/p.json: unknown field \"wibblewobble\"", "⚠btm/power/p.json: unknown field \"abilities[0].cooldwon\", did you mean \"cooldown\"?",
                "⚠btm/quest/p.json: unknown field \"steps[0].criterion.conditions.entity.locatoin\", did you mean \"location\"?",
                "⚠btm/quest/p.json: unknown field \"steps[0].criterion.conditions.kiling_blow\", did you mean \"killing_blow\"?",
                "⚠btm/skill_tree/p.json: unknown field \"nodes[0].requries\", did you mean \"requires\"?");
        assertProblems(helper, Map.of("btm/power/p.json", "{\"name\":\"x\",\"abilities\":[{\"type\":\"btm:summon\",\"entity\":\"minecraft:wolf\",\"cuont\":2}]}"),
                "⚠btm/power/p.json: unknown field \"abilities[0].cuont\", did you mean \"count\"?");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void misplacedFiles(GameTestHelper helper) {
        PackChecker.Result result = assertProblems(helper, Map.of("btm/powers/a.json", POWER, "btm/powers/b.json", POWER, "btm/stray.json", "{}",
                        "btm/power/p.json.txt", POWER),
                "⚠btm/power/p.json.txt: the name doesn't end in .json", "⚠btm/powers: unknown folder, so the game ignores it, did you mean \"power\"?",
                "⚠btm/stray.json: not in one of the folders universe, planet, power, quest, skill_tree");
        helper.assertTrue(result.files() == 0, "files: " + result.files());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void universeReferences(GameTestHelper helper) {
        String universe = "{\"number\":\"9\",\"name\":\"x\",\"dimensions\":[\"broken:%s\"],\"powers\":[\"broken:%s\"]}";
        assertProblems(helper, Map.of("btm/universe/a.json", universe.formatted("made", "p"), "btm/universe/b.json", universe.formatted("made", "nope"),
                        "btm/universe/c.json", universe.formatted("nowhere", "p"), "dimension/made.json", "{}", "btm/power/p.json", POWER),
                "⚠btm/universe/a.json: dimension broken:made is not loaded yet; restart the world to load it",
                "⚠btm/universe/b.json: Universe broken:b lists power broken:nope, which does not exist",
                "⚠btm/universe/b.json: dimension broken:made is not loaded yet; restart the world to load it",
                "✖btm/universe/b.json: Dimension broken:made is claimed by universes broken:a and broken:b",
                "⚠btm/universe/c.json: Universe broken:c lists dimension broken:nowhere, which does not exist");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void planetReferences(GameTestHelper helper) {
        assertProblems(helper, Map.of("btm/planet/made.json", "{\"lock\":\"broken:nope\"}", "btm/planet/nowhere.json", "{\"lock\":\"broken:new\"}",
                        "dimension/made.json", "{}", "advancement/new.json", "{}"),
                "⚠btm/planet/made.json: Planet broken:made is locked behind advancement broken:nope, which does not exist",
                "⚠btm/planet/made.json: dimension broken:made is not loaded yet; restart the world to load it",
                "⚠btm/planet/nowhere.json: Planet broken:nowhere describes a dimension that does not exist");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void powerQuestAndTreeReferences(GameTestHelper helper) {
        String tree = "{\"points_from\":[{\"advancement\":\"broken:gone\",\"points\":1}],\"nodes\":[{" + NODE + ",\"condition\":\"broken:nope\"}]}";
        assertProblems(helper, Map.of("btm/power/p.json", POWER.replace("{\"name\"", "{\"unlock\":\"broken:nope\",\"name\""), "btm/skill_tree/p.json", tree,
                        "btm/skill_tree/typo.json", tree, "btm/quest/typo.json", TICK),
                "⚠btm/power/p.json: Power broken:p is unlocked by advancement broken:nope, which does not exist",
                "⚠btm/quest/typo.json: Quest broken:typo is for power broken:typo, which does not exist",
                "⚠btm/skill_tree/p.json: Skill tree broken:p node a needs advancement broken:nope, which does not exist",
                "⚠btm/skill_tree/p.json: Skill tree broken:p gives points for advancement broken:gone, which does not exist",
                "⚠btm/skill_tree/typo.json: Skill tree broken:typo is for power broken:typo, which does not exist");
        helper.succeed();
    }

    /** What belongs to a broken power is still checked, and not told that the power is missing. */
    @GameTest(template = "empty")
    public static void brokenPowerIsNotMissing(GameTestHelper helper) {
        assertProblems(helper, Map.of("btm/power/p.json", "{", "btm/quest/p.json", TICK, "btm/skill_tree/p.json", "{\"nodes\":[{" + NODE + ",\"csot\":1}]}",
                        "btm/universe/u.json", "{\"number\":\"9\",\"name\":\"x\",\"dimensions\":[],\"powers\":[\"broken:p\"]}"),
                "✖btm/power/p.json: not valid JSON: ", "⚠btm/skill_tree/p.json: unknown field \"nodes[0].csot\", did you mean \"cost\"?");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void conditions(GameTestHelper helper) {
        String conditional = "{\"neoforge:conditions\":[{\"type\":\"neoforge:%s\"}],\"nmae\":1}";
        assertProblems(helper, Map.of("btm/power/p.json", conditional.formatted("false"), "btm/quest/p.json", TICK),
                "⚠btm/quest/p.json: Quest broken:p is for power broken:p, which does not exist");
        assertProblems(helper, Map.of("btm/planet/p.json", conditional.formatted("true"), "dimension/p.json", "{}"),
                "⚠btm/planet/p.json: unknown field \"nmae\", did you mean \"name\"?", "⚠btm/planet/p.json: dimension broken:p is not loaded yet");
        assertProblems(helper, Map.of("btm/planet/p.json", conditional.formatted("nope")), "✖btm/planet/p.json: ");
        assertProblems(helper, Map.of("btm/planet/p.json", "{\"neoforge:conditions\":null}", "dimension/p.json", "{}"), "⚠btm/planet/p.json: dimension broken:p is not loaded yet");
        helper.succeed();
    }

    /** The client's half, with stand-ins for its language and textures. */
    @GameTest(template = "empty")
    public static void namesAndTextures(GameTestHelper helper) {
        PackChecker.Result result = assertProblems(helper, Map.of(
                "btm/power/p.json", "{\"name\":\"My Power\",\"description\":\"power.a\",\"hint\":\"power.b\",\"icon\":\"broken:icon.png\",\"ability_sets\":[{\"name\":\"set.a\","
                        + "\"abilities\":[{\"type\":\"btm:leap\",\"icon\":\"broken:leap.png\"},{\"type\":\"btm:speed\"}]},{\"name\":\"plain\",\"abilities\":[{\"type\":\"btm:leap\"}]}]}",
                "btm/quest/p.json", TICK.replace("Wait", "quest.a"),
                "btm/skill_tree/p.json", "{\"nodes\":[{" + NODE + ",\"name\":\"node.a\",\"description\":\"node.b\",\"icon\":\"broken:node.png\"}]}",
                "btm/planet/p.json", "{\"name\":\"planet.a\",\"description\":\"planet.b\",\"hologram\":\"broken:cube.png\"}", "dimension/p.json", "{}",
                "btm/universe/u.json", "{\"number\":\"9\",\"name\":\"universe.a\",\"dimensions\":[]}"),
                "⚠btm/planet/p.json: dimension broken:p is not loaded yet");
        Predicate<String> hasText = "power.b"::equals;
        List<String> missing = result.assets().stream().flatMap(a -> a.missing(hasText, t -> t.getPath().equals("leap.png")).stream()).map(PackCheckerGameTests::line).sorted().toList();
        assertLines(helper, missing, "⚠btm/planet/p.json: no text for \"planet.a\"", "⚠btm/planet/p.json: no text for \"planet.b\"",
                "⚠btm/planet/p.json: texture broken:cube.png is not in any resource pack",
                "⚠btm/power/p.json: no text for \"power.a\"", "⚠btm/power/p.json: no text for \"set.a\"", "⚠btm/power/p.json: texture broken:icon.png",
                "⚠btm/quest/p.json: no text for \"quest.a\"", "⚠btm/skill_tree/p.json: no text for \"node.a\"", "⚠btm/skill_tree/p.json: no text for \"node.b\"",
                "⚠btm/skill_tree/p.json: texture broken:node.png", "⚠btm/universe/u.json: no text for \"universe.a\"");

        ByteBuf buf = Unpooled.buffer();
        CheckAssetsPayload payload = new CheckAssetsPayload(result.assets());
        CheckAssetsPayload.STREAM_CODEC.encode(buf, payload);
        helper.assertTrue(CheckAssetsPayload.STREAM_CODEC.decode(buf).equals(payload), "round trip: " + payload);
        helper.succeed();
    }

    // ---- The command.

    /** Files added while the world is open are found; 25 broken ones make 20 lines. */
    @GameTest(template = "empty")
    public static void commandReadsDiskAndCapsLines(GameTestHelper helper) throws IOException, CommandSyntaxException {
        MinecraftServer server = helper.getLevel().getServer();
        List<Path> files = IntStream.range(0, 25).mapToObj(i -> server.getWorldPath(LevelResource.DATAPACK_DIR)
                .resolve("starter_pack/data/mypack/btm/power/broken_" + i + ".json")).toList();
        List<Component> all = new ArrayList<>(), testpack = new ArrayList<>();
        try {
            for (Path file : files) Files.writeString(file, "{");
            helper.assertTrue(run(server.createCommandSourceStack(), "btm check mypack", all) == 27, "problems: " + all); // and two "restart" warnings
            run(server.createCommandSourceStack(), "btm check testpack", testpack);
        } finally {
            for (Path file : files) Files.deleteIfExists(file);
        }
        List<String> lines = all.stream().map(Component::getString).toList();
        helper.assertTrue(lines.size() == 23 && lines.get(0).equals("Checked 30 files: 25 errors, 2 warnings")
                && lines.subList(1, 21).stream().allMatch(l -> l.startsWith("✖ data/mypack/btm/power/broken_"))
                && lines.get(21).equals("...and 7 more, see the log") && lines.get(22).startsWith("Names and textures are only checked"), "chat: " + lines);
        helper.assertTrue(testpack.stream().noneMatch(l -> l.getString().contains("mypack")), "testpack: " + testpack);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void commandAnswersOnlyWhoRanIt(GameTestHelper helper) throws CommandSyntaxException {
        MockPlayer player = mockPlayer(helper), other = mockPlayer(helper);
        List<Component> chat = new ArrayList<>();
        run(player.createCommandSourceStack().withPermission(2), "btm check mypack", chat);
        helper.assertTrue(payloads(player).size() == 1 && payloads(player).getFirst().files().stream().allMatch(a -> a.file().getNamespace().equals("mypack"))
                && payloads(player).getFirst().files().size() == 5, "sent: " + payloads(player));
        helper.assertTrue(payloads(other).isEmpty(), "sent to another player");
        helper.assertTrue(chat.stream().noneMatch(l -> l.getString().startsWith("Names and textures")), "chat: " + chat);
        List<Component> none = new ArrayList<>();
        helper.assertTrue(run(player.createCommandSourceStack().withPermission(2), "btm check mypak", none) == 0 && none.size() == 1
                && none.getFirst().getString().startsWith("No btm files in namespace mypak."), "mypak: " + none);
        helper.assertTrue(payloads(player).size() == 1, "names and textures sent for an empty namespace");
        try {
            run(player.createCommandSourceStack().withPermission(1), "btm check", chat);
            helper.fail("ran with permission level 1");
        } catch (CommandSyntaxException expected) {
            helper.succeed();
        }
    }

    private static int run(CommandSourceStack source, String command, List<Component> chat) throws CommandSyntaxException {
        CommandSource collect = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                chat.add(message);
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        return source.getServer().getCommands().getDispatcher().execute(command, source.withSource(collect));
    }

    private static List<CheckAssetsPayload> payloads(MockPlayer player) {
        player.channel.flushOutbound();
        return player.channel.outboundMessages().stream()
                .filter(m -> m instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof CheckAssetsPayload)
                .map(m -> (CheckAssetsPayload) ((ClientboundCustomPayloadPacket) m).payload()).toList();
    }

    /** Checks namespace "broken" holding only {@code files}: one problem per expected start, "✖" or "⚠" then path and message, in file order. */
    private static PackChecker.Result assertProblems(GameTestHelper helper, Map<String, String> files, String... expected) {
        MinecraftServer server = helper.getLevel().getServer();
        PackChecker.Result result = PackChecker.check(server, new Overlay(server.getResourceManager(), files), Optional.of("broken"));
        // Stable, so the problems of one file stay in the order they were found.
        assertLines(helper, result.problems().stream().sorted(Comparator.comparing(p -> p.file().getPath())).map(PackCheckerGameTests::line).toList(), expected);
        return result;
    }

    private static Map<String, String> with(Map<String, String> files, String path, String text) {
        Map<String, String> all = new TreeMap<>(files);
        all.put(path, text);
        return all;
    }

    private static void assertLines(GameTestHelper helper, List<String> lines, String... expected) {
        helper.assertTrue(lines.size() == expected.length && IntStream.range(0, expected.length).allMatch(i -> lines.get(i).startsWith(expected[i])),
                "expected " + List.of(expected) + ", got " + lines);
    }

    private static String line(Problem p) {
        return (p.error() ? "✖" : "⚠") + p.file().getPath() + ": " + p.message();
    }

    /** The server's data with {@code files} (path to text) added in namespace "broken". */
    private record Overlay(ResourceManager base, Map<String, String> files) implements ResourceManager {
        @Override
        public Optional<Resource> getResource(ResourceLocation id) {
            String text = id.getNamespace().equals("broken") ? files.get(id.getPath()) : null;
            return text == null ? base.getResource(id) : Optional.of(new Resource(base.listPacks().findFirst().orElseThrow(),
                    () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))));
        }

        @Override
        public Map<ResourceLocation, Resource> listResources(String path, Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, Resource> all = new TreeMap<>(base.listResources(path, filter));
            files.keySet().stream().filter(f -> f.startsWith(path + "/")).map(f -> ResourceLocation.fromNamespaceAndPath("broken", f)).filter(filter)
                    .forEach(id -> all.put(id, getResource(id).orElseThrow()));
            return all;
        }

        @Override
        public Set<String> getNamespaces() {
            return base.getNamespaces();
        }

        @Override
        public List<Resource> getResourceStack(ResourceLocation id) {
            return base.getResourceStack(id);
        }

        @Override
        public Map<ResourceLocation, List<Resource>> listResourceStacks(String path, Predicate<ResourceLocation> filter) {
            return base.listResourceStacks(path, filter);
        }

        @Override
        public Stream<PackResources> listPacks() {
            return base.listPacks();
        }
    }
}
