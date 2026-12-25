package com.plaguegiver132.btm.check;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapLike;

import net.minecraft.resources.DelegatingOps;
import net.neoforged.neoforge.common.conditions.ConditionalOps;

/**
 * JsonOps that note which fields a codec asks each object for, so the fields nobody read can be listed afterwards. Works for
 * any codec, also other mods' ability types and triggers.
 */
public final class FieldRecorder extends DelegatingOps<JsonElement> {
    /** {@code path} is like {@code nodes[2].requries}; {@code meant} is a field the codec asked for that is close and absent. */
    public record Unknown(String path, Optional<String> meant) {}

    // By identity, because equal objects in two places can be read by different codecs. Holds only the objects a codec opened.
    private final Map<JsonObject, Set<String>> asked = new IdentityHashMap<>();
    /** Converted to another format as a whole (NBT): what is read from the copy can't be seen. */
    private final Set<JsonElement> converted = Collections.newSetFromMap(new IdentityHashMap<>());

    public FieldRecorder() {
        super(JsonOps.INSTANCE);
    }

    @Override
    public DataResult<MapLike<JsonElement>> getMap(JsonElement input) {
        return super.getMap(input).map(map -> {
            Set<String> fields = opened((JsonObject) input);
            return new MapLike<>() {
                @Override
                public JsonElement get(JsonElement key) {
                    return get(key.getAsString());
                }

                @Override
                public JsonElement get(String key) {
                    fields.add(key);
                    return map.get(key);
                }

                @Override
                public Stream<Pair<JsonElement, JsonElement>> entries() {
                    readAll(input);
                    return map.entries();
                }

                @Override
                public String toString() {
                    return map.toString();
                }
            };
        });
    }

    @Override
    public DataResult<Stream<Pair<JsonElement, JsonElement>>> getMapValues(JsonElement input) {
        readAll(input);
        return super.getMapValues(input);
    }

    @Override
    public DataResult<Consumer<BiConsumer<JsonElement, JsonElement>>> getMapEntries(JsonElement input) {
        readAll(input);
        return super.getMapEntries(input);
    }

    @Override
    public <U> U convertTo(DynamicOps<U> outOps, JsonElement input) {
        converted.add(input);
        return super.convertTo(outOps, input);
    }

    private Set<String> opened(JsonObject object) {
        return asked.computeIfAbsent(object, o -> new LinkedHashSet<>());
    }

    private void readAll(JsonElement input) {
        if (input instanceof JsonObject object) opened(object).addAll(object.keySet());
    }

    /** The fields of {@code json}, decoded with these ops before, that no codec asked for. Objects no codec opened are skipped. */
    public List<Unknown> unknown(JsonElement json) {
        List<Unknown> found = new ArrayList<>();
        walk(json, "", found);
        return found;
    }

    private void walk(JsonElement json, String path, List<Unknown> found) {
        if (converted.contains(json)) return;
        if (json instanceof JsonArray array) {
            for (int i = 0; i < array.size(); i++) walk(array.get(i), path + "[" + i + "]", found);
        } else if (json instanceof JsonObject object && asked.containsKey(object)) {
            Set<String> fields = asked.get(object);
            object.entrySet().forEach(e -> {
                String key = e.getKey(), at = path.isEmpty() ? key : path + "." + key;
                if (fields.contains(key)) walk(e.getValue(), at, found);
                else if (!key.startsWith("_") && !key.equals(ConditionalOps.DEFAULT_CONDITIONS_KEY))
                    found.add(new Unknown(at, closest(key, fields.stream().filter(f -> !object.has(f)).toList())));
            });
        }
    }

    /** The option {@code word} is most likely a misspelling of: up to 3 letters off, fewer for short words. */
    static Optional<String> closest(String word, Collection<String> options) {
        String best = null;
        int distance = Math.min(3, word.length() / 2) + 1;
        for (String option : options) {
            int d = StringUtils.getLevenshteinDistance(word.toLowerCase(Locale.ROOT), option);
            if (d < distance) {
                best = option;
                distance = d;
            }
        }
        return Optional.ofNullable(best);
    }
}
