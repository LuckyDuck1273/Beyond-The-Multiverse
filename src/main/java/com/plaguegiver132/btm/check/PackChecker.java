package com.plaguegiver132.btm.check;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import com.plaguegiver132.btm.power.Power;
import com.plaguegiver132.btm.power.Quest;
import com.plaguegiver132.btm.power.Quests;
import com.plaguegiver132.btm.power.SkillTree;
import com.plaguegiver132.btm.power.SkillTrees;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.universe.Planet;
import com.plaguegiver132.btm.universe.Universe;
import com.plaguegiver132.btm.universe.UniverseIndex;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Checks the files in data/&lt;ns&gt;/btm/ as they are on disk now, not the loaded registries, and changes nothing. */
public final class PackChecker {
    private static final List<String> FOLDERS = List.of("universe", "planet", "power", "quest", "skill_tree");
    private static final int MAX_MESSAGE = 200;

    /** {@code file} is a path inside data/, such as {@code mypack:btm/power/my_power.json}. */
    public record Problem(boolean error, ResourceLocation file, String message) {
        public Problem {
            if (message.length() > MAX_MESSAGE) message = message.substring(0, MAX_MESSAGE - 3) + "...";
        }

        public String text() {
            return "data/" + file.getNamespace() + "/" + file.getPath() + ": " + message;
        }
    }

    /** The translation keys and textures a file names, which only a client can check. */
    public record Assets(ResourceLocation file, List<String> texts, List<ResourceLocation> textures) {
        public static final StreamCodec<ByteBuf, Assets> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Assets::file,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Assets::texts,
                ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), Assets::textures,
                Assets::new);

        public List<Problem> missing(Predicate<String> hasText, Predicate<ResourceLocation> hasTexture) {
            return Stream.concat(
                    texts.stream().filter(hasText.negate()).map(t -> "no text for \"" + t + "\" in any resource pack's language file"),
                    textures.stream().filter(hasTexture.negate()).map(t -> "texture " + t + " is not in any resource pack")
            ).map(message -> new Problem(false, file, message)).toList();
        }
    }

    public record Result(int files, List<Problem> problems, List<Assets> assets) {}

    private final MinecraftServer server;
    private final ResourceManager resources;
    private final Map<String, Map<ResourceLocation, JsonElement>> json = new HashMap<>();
    /** Files that exist but can't be used, so what refers to them isn't told they are missing. */
    private final Set<ResourceLocation> broken = new HashSet<>();
    private Map<ResourceLocation, Power> powers = Map.of();
    private final List<Problem> problems = new ArrayList<>();
    private final List<Assets> assets = new ArrayList<>();

    private PackChecker(MinecraftServer server, ResourceManager resources) {
        this.server = server;
        this.resources = resources;
    }

    /** Every file is read, because files refer to each other; only what is about {@code namespace}'s files is returned. */
    public static Result check(MinecraftServer server, ResourceManager resources, Optional<String> namespace) {
        PackChecker checker = new PackChecker(server, resources);
        Predicate<ResourceLocation> wanted = file -> namespace.isEmpty() || namespace.get().equals(file.getNamespace());
        int files = (int) checker.read().stream().filter(wanted).count();
        checker.checkRegistries();
        checker.checkQuests();
        checker.checkTrees();
        return new Result(files, checker.problems.stream().filter(p -> wanted.test(p.file())).toList(),
                checker.assets.stream().filter(a -> wanted.test(a.file())).toList());
    }

    /** Parses every JSON file in the five folders and returns them, broken ones included. */
    private List<ResourceLocation> read() {
        List<ResourceLocation> files = new ArrayList<>();
        Set<ResourceLocation> unknown = new HashSet<>();
        resources.listResources("btm", f -> true).forEach((file, resource) -> {
            String[] path = file.getPath().split("/", 3);
            if (path.length < 3) {
                warn(file, "not in one of the folders " + String.join(", ", FOLDERS) + ", so the game ignores it");
            } else if (!FOLDERS.contains(path[1])) {
                ResourceLocation folder = file.withPath("btm/" + path[1]);
                if (unknown.add(folder)) warn(folder, "unknown folder, so the game ignores it" + didYouMean(FieldRecorder.closest(path[1], FOLDERS)));
            } else if (!path[2].endsWith(".json")) {
                warn(file, "the name doesn't end in .json, so the game ignores it");
            } else {
                files.add(file);
                ResourceLocation id = file.withPath(path[2].substring(0, path[2].length() - ".json".length()));
                try (Reader reader = resource.openAsReader()) {
                    // The same two parsers as the game: the one for quests and trees is stricter.
                    json.computeIfAbsent(path[1], k -> new TreeMap<>()).put(id, path[1].equals("quest") || path[1].equals("skill_tree")
                            ? GsonHelper.fromJson(new Gson(), reader, JsonElement.class) : JsonParser.parseReader(reader));
                } catch (IOException e) {
                    error(file, "can't be read: " + e.getMessage());
                } catch (RuntimeException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    error(file, "not valid JSON: " + readable(String.valueOf(cause.getMessage()).lines().findFirst().orElse("")));
                }
            }
        });
        return files;
    }

    private void checkRegistries() {
        powers = decode("power", Power.CODEC);
        powers.forEach((id, power) -> {
            ResourceLocation file = file("power", id);
            UniverseIndexHolder.problems(id, power, this::advancementExists).forEach(m -> warn(file, m));
            assets(file, Stream.concat(Stream.of(Optional.of(power.name()), power.description(), power.hint()), power.sets().stream().map(s -> s.name())),
                    Stream.concat(Stream.of(Optional.of(power.icon()).filter(i -> !i.equals(Power.DEFAULT_ICON))), power.sets().stream().flatMap(s -> s.icons().stream())));
        });

        decode("planet", Planet.CODEC).forEach((id, planet) -> {
            ResourceLocation file = file("planet", id);
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, id);
            UniverseIndexHolder.problems(id, planet, d -> loaded(d) || hasFile(d), this::advancementExists).forEach(m -> warn(file, m));
            if (!loaded(dimension) && hasFile(dimension)) warn(file, "dimension " + id + " is not loaded yet; restart the world to load it");
            assets(file, Stream.of(planet.name(), planet.description()), Stream.of(planet.hologram()));
        });

        Map<ResourceKey<Universe>, Universe> universes = new HashMap<>();
        Set<ResourceKey<Level>> dimensions = new HashSet<>(server.levelKeys());
        decode("universe", Universe.CODEC).forEach((id, universe) -> {
            ResourceLocation file = file("universe", id);
            universes.put(ResourceKey.create(BtmRegistries.UNIVERSE, id), universe);
            UniverseIndexHolder.problems(id, universe, this::powerExists).forEach(m -> warn(file, m));
            universe.dimensions().stream().distinct().filter(d -> !loaded(d) && hasFile(d)).forEach(d -> {
                dimensions.add(d);
                warn(file, "dimension " + d.location() + " is not loaded yet; restart the world to load it");
            });
            assets(file, Stream.of(Optional.of(universe.name())), Stream.empty());
        });
        for (UniverseIndex.Problem p : new UniverseIndex(universes, dimensions).problems()) {
            ResourceLocation file = file("universe", p.universe().location());
            // A broken btm:base is reported already; it isn't missing.
            if (!broken.contains(file)) problems.add(new Problem(p.error(), file, p.message()));
        }
    }

    private void checkQuests() {
        files("quest").forEach((id, json) -> guarded(file("quest", id), file -> {
            FieldRecorder fields = new FieldRecorder();
            Quests.Loaded loaded = Quests.load(Map.of(id, json), this::powerExists, registryOps(fields, file));
            report(file, loaded.warnings(), loaded.errors(), fields, json);
            Quest quest = loaded.quests().get(id);
            if (quest != null) assets(file, quest.steps().stream().map(s -> Optional.of(s.text())), Stream.empty());
        }));
    }

    private void checkTrees() {
        files("skill_tree").forEach((id, json) -> guarded(file("skill_tree", id), file -> {
            FieldRecorder fields = new FieldRecorder();
            if (broken.contains(file("power", id))) { // nothing to check the tree against, so only the file itself
                report(file, List.of(), SkillTree.CODEC.parse(fields, json).error().map(DataResult.Error::message).stream().toList(), fields, json);
                return;
            }
            SkillTrees.Loaded loaded = SkillTrees.load(Map.of(id, json), powers::get, fields);
            report(file, loaded.warnings(), loaded.errors(), fields, json);
            SkillTree tree = loaded.trees().get(id);
            if (tree == null) return;
            SkillTrees.missingAdvancements(id, tree, this::advancementExists).forEach(m -> warn(file, m));
            assets(file, tree.nodes().stream().flatMap(n -> Stream.of(n.name(), n.description())), tree.nodes().stream().map(SkillTree.Node::icon));
        }));
    }

    /** Decodes a folder of registry files the way the game does: a file whose conditions are not met is skipped. */
    private <T> Map<ResourceLocation, T> decode(String folder, Codec<T> codec) {
        Map<ResourceLocation, T> decoded = new TreeMap<>();
        files(folder).forEach((id, json) -> guarded(file(folder, id), file -> {
            JsonElement body = json;
            if (json instanceof JsonObject object && isSet(object.get(ConditionalOps.DEFAULT_CONDITIONS_KEY))) {
                List<ICondition> conditions = ICondition.LIST_CODEC.parse(registryOps(JsonOps.INSTANCE, file), object.get(ConditionalOps.DEFAULT_CONDITIONS_KEY)).getOrThrow();
                if (!conditions.stream().allMatch(c -> c.test(ICondition.IContext.TAGS_INVALID))) return;
                if (isSet(object.get(ConditionalOps.CONDITIONAL_VALUE_KEY))) body = object.get(ConditionalOps.CONDITIONAL_VALUE_KEY);
            }
            FieldRecorder fields = new FieldRecorder();
            DataResult<T> result = codec.parse(registryOps(fields, file), body);
            report(file, List.of(), result.error().map(DataResult.Error::message).stream().toList(), fields, body);
            result.ifSuccess(value -> decoded.put(id, value));
        }));
        return decoded;
    }

    private void report(ResourceLocation file, List<String> warnings, List<String> errors, FieldRecorder fields, JsonElement json) {
        errors.forEach(e -> error(file, readable(e)));
        warnings.forEach(w -> warn(file, w));
        for (FieldRecorder.Unknown u : fields.unknown(json)) {
            // A codec that failed may have stopped before asking for every field, so then only likely misspellings count.
            if (errors.isEmpty() || u.meant().isPresent()) warn(file, "unknown field \"" + u.path() + "\"" + didYouMean(u.meant()));
        }
    }

    /** A codec or condition that throws is a mistake in the file, as it is when the game loads it. */
    private void guarded(ResourceLocation file, Consumer<ResourceLocation> check) {
        try {
            check.accept(file);
        } catch (RuntimeException e) {
            error(file, readable(String.valueOf(e.getMessage())));
        } catch (StackOverflowError e) {
            error(file, "nested too deeply");
        }
    }

    private void error(ResourceLocation file, String message) {
        broken.add(file);
        problems.add(new Problem(true, file, message));
    }

    private void warn(ResourceLocation file, String message) {
        problems.add(new Problem(false, file, message));
    }

    /** Codecs may look the same thing up more than once. */
    private void warnOnce(ResourceLocation file, String message) {
        if (!problems.contains(new Problem(false, file, message))) warn(file, message);
    }

    /** Only what looks like a translation key counts: plain text such as "My Power" is shown as it is. */
    private void assets(ResourceLocation file, Stream<Optional<String>> texts, Stream<Optional<ResourceLocation>> textures) {
        assets.add(new Assets(file, texts.flatMap(Optional::stream).filter(t -> t.contains(".") && t.matches("[a-z0-9_./-]+")).distinct().toList(),
                textures.flatMap(Optional::stream).distinct().toList()));
    }

    private Map<ResourceLocation, JsonElement> files(String folder) {
        return json.getOrDefault(folder, Map.of());
    }

    private static ResourceLocation file(String folder, ResourceLocation id) {
        return id.withPath(path -> "btm/" + folder + "/" + path + ".json");
    }

    /** An explicit null counts as absent, as in the game. */
    private static boolean isSet(JsonElement field) {
        return field != null && !field.isJsonNull();
    }

    /** The loaded registries, except that what is missing from them but would not fail in the game gives a warning on {@code file}. */
    private DynamicOps<JsonElement> registryOps(DynamicOps<JsonElement> ops, ResourceLocation file) {
        return RegistryOps.create(ops, new RegistryOps.RegistryInfoLookup() {
            @Override
            public <T> Optional<RegistryOps.RegistryInfo<T>> lookup(ResourceKey<? extends Registry<? extends T>> registry) {
                return server.registryAccess().<T>lookup(registry).map(loaded ->
                        new RegistryOps.RegistryInfo<>(loaded, new OrOnDisk<>(loaded, file), loaded.registryLifecycle()));
            }
        });
    }

    private final class OrOnDisk<T> implements HolderGetter<T> {
        private final HolderLookup.RegistryLookup<T> loaded;
        private final ResourceLocation file;

        private OrOnDisk(HolderLookup.RegistryLookup<T> loaded, ResourceLocation file) {
            this.loaded = loaded;
            this.file = file;
        }

        @Override
        public Optional<Holder.Reference<T>> get(ResourceKey<T> key) {
            return loaded.get(key).or(() -> {
                String folder = Registries.elementsDirPath(key.registryKey());
                if (!hasFile(folder, key.location())) return Optional.empty();
                warnOnce(file, folder + " " + key.location() + " is not loaded yet; restart the world to load it");
                return Optional.of(Holder.Reference.createStandAlone(loaded, key));
            });
        }

        @Override
        public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
            return loaded.get(tag).or(() -> {
                if (!hasFile(Registries.tagsDirPath(tag.registry()), tag.location()))
                    warnOnce(file, "tag #" + tag.location() + " (" + Registries.elementsDirPath(tag.registry()) + ") does not exist, so it matches nothing");
                // An empty tag of a throwaway registry: asking the live one would add the tag to it, and HolderSet.emptyNamed throws when read.
                return Optional.of(new MappedRegistry<T>(tag.registry(), Lifecycle.stable()).getOrCreateTag(tag));
            });
        }
    }

    private boolean powerExists(ResourceLocation id) {
        return powers.containsKey(id) || broken.contains(file("power", id));
    }

    private boolean loaded(ResourceKey<Level> dimension) {
        return server.levelKeys().contains(dimension);
    }

    private boolean hasFile(ResourceKey<Level> dimension) {
        return hasFile("dimension", dimension.location());
    }

    private boolean hasFile(String folder, ResourceLocation id) {
        return resources.getResource(id.withPath(path -> folder + "/" + path + ".json")).isPresent();
    }

    private boolean advancementExists(ResourceLocation id) {
        return server.getAdvancements().get(id) != null || hasFile("advancement", id);
    }

    private static String didYouMean(Optional<String> meant) {
        return meant.map(m -> ", did you mean \"" + m + "\"?").orElse("");
    }

    /** A codec's or Gson's message in a creator's words, without JSON dumps. */
    static String readable(String message) {
        return withoutObjects(message).replace(" missed input: {...}", "")
                .replaceAll("No key (\\S+) in MapLike\\[\\{\\.\\.\\.}]", "missing field \"$1\"")
                .replaceAll("Input does not contain a key \\[(\\S+)]: MapLike\\[\\{\\.\\.\\.}]", "missing field \"$1\"")
                .replaceAll("Unknown registry key in ResourceKey\\[\\S+ / (\\S+)]: ([a-z0-9_.:/-]+)", "unknown $1 \"$2\"")
                .replace("Use JsonReader.setLenient(true) to accept malformed JSON", "unexpected text");
    }

    /** Replaces each outermost JSON object in {@code message} with {...}. */
    private static String withoutObjects(String message) {
        StringBuilder text = new StringBuilder();
        int depth = 0;
        boolean quoted = false;
        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (depth == 0) {
                text.append(c == '{' ? "{...}" : c);
                if (c == '{') depth = 1;
            } else if (quoted) {
                if (c == '\\') i++;
                else if (c == '"') quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == '{') depth++;
            else if (c == '}') depth--;
        }
        return text.toString();
    }
}
