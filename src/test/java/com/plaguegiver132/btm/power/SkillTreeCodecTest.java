package com.plaguegiver132.btm.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

class SkillTreeCodecTest {
    private static final String UPGRADE = "{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":2}";

    private static DataResult<SkillTree> parse(String json) {
        return SkillTree.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static String node(String id, String extra) {
        return "{\"id\":\"" + id + "\",\"x\":0,\"y\":0," + extra + "\"effect\":" + UPGRADE + "}";
    }

    private static String tree(String... nodes) {
        return "{\"nodes\":[" + String.join(",", nodes) + "]}";
    }

    private static void assertFails(DataResult<?> result, String message) {
        assertTrue(result.error().map(e -> e.message().contains(message)).orElse(false), "expected \"" + message + "\", got " + result);
    }

    @Test
    void oneNodeTreeGetsDefaults() {
        SkillTree tree = parse(tree(node("hot_shot", ""))).getOrThrow();
        assertEquals(SkillTree.Currency.SKILL_POINTS, tree.currency());
        assertEquals(Optional.empty(), tree.mastery());
        assertEquals(List.of(), tree.pointsFrom());
        SkillTree.Node node = tree.node("hot_shot").orElseThrow();
        assertEquals(1, node.cost());
        assertEquals(List.of(), node.requires());
        assertEquals(0, node.mastery());
        assertEquals(new SkillTree.Upgrade(0, 0, "damage", Optional.of(2.0), Optional.empty()), node.effect());
        assertEquals(Optional.empty(), tree.node("nope"));
    }

    @Test
    void unlockAndMasteryDecode() {
        SkillTree tree = parse("{\"currency\":\"xp_levels\",\"mastery\":{\"max_level\":5,\"xp\":{\"time\":5}},\"nodes\":["
                + "{\"id\":\"a\",\"x\":-1,\"y\":2,\"mastery\":5,\"effect\":{\"type\":\"unlock\",\"set\":1,\"ability\":2}}]}").getOrThrow();
        assertEquals(SkillTree.Currency.XP_LEVELS, tree.currency());
        SkillTree.Mastery mastery = tree.mastery().orElseThrow();
        assertEquals(new SkillTree.Mastery(5, 50, 1.25f, new SkillTree.Xp(1, 2, 10, 5), Optional.empty()), mastery);
        assertEquals(1, mastery.pointsPerLevel());
        assertEquals(new SkillTree.Unlock(1, 2), tree.nodes().get(0).effect());
    }

    @Test
    void nodeCountIsOneTo64() {
        assertFails(parse(tree()), "1 to 64");
        String[] nodes = IntStream.range(0, 65).mapToObj(i -> node("n" + i, "")).toArray(String[]::new);
        assertFails(parse(tree(nodes)), "1 to 64");
        assertTrue(parse(tree(java.util.Arrays.copyOf(nodes, 64))).result().isPresent(), "64 nodes refused");
    }

    @Test
    void structuralErrorsNameTheNode() {
        assertFails(parse(tree(node("twin", ""), node("twin", ""))), "twin");
        assertFails(parse(tree(node("Hot-Shot", ""))), "Hot-Shot");
        assertFails(parse(tree(node("a", "\"requires\":[\"ghost\"],"))), "ghost");
        assertFails(parse(tree(node("a", "\"requires\":[\"b\"],"), node("b", "\"requires\":[\"a\"],"))), "cycle");
        assertFails(parse(tree(node("a", "\"requires\":[\"a\"],"))), "cycle");
        assertFails(parse(tree(node("a", "\"cost\":101,"))), "cost");
        assertFails(parse(tree(node("a", "\"mastery\":1,"))), "mastery");
        assertFails(parse("{\"mastery\":{},\"nodes\":[" + node("a", "\"mastery\":25,") + "]}"), "25");
        assertFails(parse("{\"mastery\":{\"growth\":3.5},\"nodes\":[" + node("a", "") + "]}"), "growth");
    }

    @Test
    void upgradeNeedsExactlyOneOfAddOrMultiply() {
        String both = "{\"id\":\"a\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\",\"add\":1,\"multiply\":2}}";
        String neither = "{\"id\":\"a\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"upgrade\",\"ability\":0,\"setting\":\"damage\"}}";
        assertFails(parse(tree(both)), "exactly one");
        assertFails(parse(tree(neither)), "exactly one");
    }

    @Test
    void unknownEffectTypeIsNamed() {
        assertFails(parse(tree("{\"id\":\"a\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"boost\",\"ability\":0}}")), "boost");
    }

    // ---- Upgrades.apply: (value + adds) * multiplies, ints rounded back to ints.

    private static JsonObject json(String key, Number value) {
        JsonObject o = new JsonObject();
        o.addProperty(key, value);
        return o;
    }

    private static SkillTree.Upgrade add(String setting, double v) {
        return new SkillTree.Upgrade(0, 0, setting, Optional.of(v), Optional.empty());
    }

    private static SkillTree.Upgrade mul(String setting, double v) {
        return new SkillTree.Upgrade(0, 0, setting, Optional.empty(), Optional.of(v));
    }

    @Test
    void upgradesAddThenMultiply() {
        assertEquals(12.0, Upgrades.apply(json("damage", 6.0f), List.of(mul("damage", 1.5), add("damage", 2))).getOrThrow().get("damage").getAsDouble());
        assertEquals(18.0, Upgrades.apply(json("damage", 1.0f), List.of(add("damage", 2), mul("damage", 1.5), add("damage", 3), mul("damage", 2)))
                .getOrThrow().get("damage").getAsDouble());
    }

    @Test
    void intSettingsStayInts() {
        JsonObject cooldown = Upgrades.apply(json("cooldown", 40), List.of(mul("cooldown", 0.85))).getOrThrow();
        assertEquals(34, cooldown.get("cooldown").getAsInt());
        assertTrue(cooldown.get("cooldown").getAsNumber() instanceof Integer, "not an int: " + cooldown);
        assertEquals(5, Upgrades.apply(json("burn", 3), List.of(mul("burn", 1.5))).getOrThrow().get("burn").getAsInt());
    }

    @Test
    void applyIsPure() {
        JsonObject original = json("damage", 6.0f);
        Upgrades.apply(original, List.of(add("damage", 2)));
        assertEquals(6.0, original.get("damage").getAsDouble());
    }

    @Test
    void missingOrNonNumericSettingIsNamed() {
        assertFails(Upgrades.apply(json("damage", 6.0f), List.of(add("radius", 1))), "radius");
        JsonObject color = new JsonObject();
        color.addProperty("color", "#3FA9FF");
        assertFails(Upgrades.apply(color, List.of(mul("color", 2))), "color");
    }
}
