package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Loads the quests in data/&lt;ns&gt;/btm/quest/ (reloadable data, checked against the btm:power registry) and holds them. */
public final class Quests {
    private static volatile Map<ResourceLocation, Quest> quests = Map.of();

    private Quests() {}

    public record Loaded(Map<ResourceLocation, Quest> quests, List<String> warnings, List<String> errors) {}

    public static Optional<Quest> get(ResourceLocation power) {
        return Optional.ofNullable(quests.get(power));
    }

    public static Map<ResourceLocation, Quest> all() {
        return quests;
    }

    /** A broken quest throws, which stops the world loading and fails /reload (the old quests stay). */
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        RegistryAccess registries = event.getRegistryAccess();
        event.addListener(new SimpleJsonResourceReloadListener(new Gson(), "btm/quest") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
                // The listener's own ops: the event's registries, plus tags that are still loading.
                Loaded loaded = load(files, registries.registryOrThrow(BtmRegistries.POWER)::containsKey, makeConditionalOps());
                loaded.warnings().forEach(BeyondTheMultiverse.LOGGER::warn);
                if (!loaded.errors().isEmpty()) throw new IllegalStateException("Broken quest files:\n" + String.join("\n", loaded.errors()));
                quests = loaded.quests();
            }
        });
    }

    /** Decodes every file; a file whose power does not exist is skipped with a warning. */
    public static Loaded load(Map<ResourceLocation, JsonElement> files, Predicate<ResourceLocation> powers, DynamicOps<JsonElement> ops) {
        Map<ResourceLocation, Quest> loaded = new HashMap<>();
        List<String> warnings = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        files.forEach((id, json) -> {
            if (!powers.test(id)) {
                warnings.add("Quest " + id + " is for power " + id + ", which does not exist; the quest is ignored");
                return;
            }
            DataResult<Quest> result = Quest.CODEC.parse(ops, json);
            if (result.error().isPresent()) {
                List<String> steps = stepErrors(json, ops);
                if (steps.isEmpty()) errors.add("Quest " + id + ": " + result.error().get().message());
                else steps.forEach(e -> errors.add("Quest " + id + " " + e));
                return;
            }
            loaded.put(id, result.getOrThrow());
        });
        return new Loaded(Map.copyOf(loaded), warnings, errors);
    }

    /** Each "steps" entry that fails to decode on its own, as "step &lt;number, from 1&gt;: message". */
    private static List<String> stepErrors(JsonElement json, DynamicOps<JsonElement> ops) {
        List<String> errors = new ArrayList<>();
        if (!(json instanceof JsonObject file && file.get("steps") instanceof JsonArray steps)) return errors;
        for (int i = 0; i < steps.size(); i++) {
            String name = "step " + (i + 1) + ": ";
            Quest.Step.CODEC.parse(ops, steps.get(i)).ifError(e -> errors.add(name + e.message()));
        }
        return errors;
    }
}
