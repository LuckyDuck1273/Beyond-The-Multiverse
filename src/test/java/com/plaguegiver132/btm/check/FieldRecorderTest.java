package com.plaguegiver132.btm.check;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.check.FieldRecorder.Unknown;
import com.plaguegiver132.btm.power.SkillTree;

import net.minecraft.resources.ResourceLocation;

class FieldRecorderTest {
    private static List<Unknown> unknown(Codec<?> codec, String json) {
        FieldRecorder fields = new FieldRecorder();
        JsonElement parsed = JsonParser.parseString(json);
        codec.parse(fields, parsed);
        return fields.unknown(parsed);
    }

    private static Unknown meant(String path, String field) {
        return new Unknown(path, Optional.of(field));
    }

    @Test
    void nestedFieldsHavePathAndSuggestion() {
        String node = "\"id\":\"a\",\"x\":0,\"y\":0,\"effect\":{\"type\":\"unlock\",\"ability\":0}";
        assertEquals(List.of(meant("nodes[1].requries", "requires"), meant("mastery.xp.kil", "kill"), new Unknown("zzzzzzzz", Optional.empty())),
                unknown(SkillTree.CODEC, "{\"nodes\":[{" + node + "},{" + node.replace("\"a\"", "\"b\"") + ",\"requries\":[]}],"
                        + "\"mastery\":{\"xp\":{\"kil\":1}},\"zzzzzzzz\":{\"never\":\"opened\"}}"));
    }

    @Test
    void commentsConditionsAndNullsAreNotReported() {
        assertEquals(List.of(), unknown(SkillTree.CODEC, "{\"_comment\":\"hi\",\"neoforge:conditions\":[],\"mastery\":null,\"nodes\":[]}"));
    }

    @Test
    void freeFormMapsAndUnopenedObjectsAreSkipped() {
        assertEquals(List.of(), unknown(Codec.unboundedMap(Codec.STRING, Codec.INT), "{\"any\":1,\"name\":2}"));
        assertEquals(List.of(), unknown(Codec.PASSTHROUGH, "{\"any\":{\"name\":2}}"));
    }

    /** An object read twice counts both readers' fields: a pair, or an either whose first half failed. */
    @Test
    void severalReadersOfOneObjectAddUp() {
        Codec<Integer> a = Codec.INT.fieldOf("a").codec(), b = Codec.INT.fieldOf("b").codec();
        assertEquals(List.of(new Unknown("cccc", Optional.empty())), unknown(Codec.pair(a, b), "{\"a\":1,\"b\":2,\"cccc\":3}"));
        assertEquals(List.of(), unknown(Codec.either(a, b), "{\"b\":2}"));
    }

    /** Equal objects in two places, read by two codecs. */
    @Test
    void objectsAreToldApartByIdentity() {
        Codec<Map<String, Integer>> free = Codec.unboundedMap(Codec.STRING, Codec.INT);
        Codec<Integer> strict = RecordCodecBuilder.create(i -> i.group(free.fieldOf("free").forGetter(x -> Map.of()),
                Codec.INT.optionalFieldOf("known", 0).codec().fieldOf("strict").forGetter(x -> 0)).apply(i, (f, s) -> s));
        assertEquals(List.of(meant("strict.knwon", "known")), unknown(strict, "{\"free\":{\"knwon\":1},\"strict\":{\"knwon\":1}}"));
    }

    @Test
    void messagesAreReadable() {
        assertEquals("missing field \"name\"; missing field \"type\"", PackChecker.readable(
                "No key name in MapLike[{\"a\":{\"b\":\"}\\\"\"}}]; Input does not contain a key [type]: MapLike[{}]"));
        assertEquals("Not a string: {...}", PackChecker.readable("Not a string: {\"a\":[1,2]}"));
        assertEquals("unknown btm:ability_type \"btm:firebal\"", PackChecker.readable("Unknown registry key in ResourceKey[minecraft:root / btm:ability_type]: btm:firebal"));
        assertEquals("unexpected text at line 2 column 3 path $", PackChecker.readable("Use JsonReader.setLenient(true) to accept malformed JSON at line 2 column 3 path $"));
        for (boolean error : new boolean[] {true, false})
            assertEquals(200, new PackChecker.Problem(error, ResourceLocation.parse("a:b"), "x".repeat(500)).message().length());
    }
}
