package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.Settings;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Loads the skill trees in data/&lt;ns&gt;/btm/skill_tree/ (reloadable data, checked against the btm:power registry) and holds them. */
public final class SkillTrees {
    private static volatile Map<ResourceLocation, SkillTree> trees = Map.of();

    private SkillTrees() {}

    public record Loaded(Map<ResourceLocation, SkillTree> trees, List<String> warnings, List<String> errors) {}

    public static Optional<SkillTree> get(ResourceLocation power) {
        return Optional.ofNullable(trees.get(power));
    }

    public static Map<ResourceLocation, SkillTree> all() {
        return trees;
    }

    /** A broken tree throws, which stops the world loading and fails /reload (the old trees stay). */
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        RegistryAccess registries = event.getRegistryAccess();
        event.addListener(new SimpleJsonResourceReloadListener(new Gson(), "btm/skill_tree") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
                Loaded loaded = load(files, registries.registryOrThrow(BtmRegistries.POWER)::get, JsonOps.INSTANCE);
                loaded.warnings().forEach(BeyondTheMultiverse.LOGGER::warn);
                if (!loaded.errors().isEmpty()) throw new IllegalStateException("Broken skill tree files:\n" + String.join("\n", loaded.errors()));
                trees = loaded.trees();
            }
        });
    }

    /** Decodes and checks every file; a file whose power does not exist is skipped with a warning. */
    public static Loaded load(Map<ResourceLocation, JsonElement> files, Function<ResourceLocation, Power> powers, DynamicOps<JsonElement> ops) {
        Map<ResourceLocation, SkillTree> loaded = new HashMap<>();
        List<String> warnings = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        files.forEach((id, json) -> {
            Power power = powers.apply(id);
            if (power == null) {
                warnings.add("Skill tree " + id + " is for power " + id + ", which does not exist; the tree is ignored");
                return;
            }
            DataResult<SkillTree> result = SkillTree.CODEC.parse(ops, json).flatMap(tree -> check(tree, power));
            if (result.error().isPresent()) {
                List<String> nodes = nodeErrors(json, ops);
                if (nodes.isEmpty()) errors.add("Skill tree " + id + ": " + result.error().get().message());
                else nodes.forEach(e -> errors.add("Skill tree " + id + " " + e));
                return;
            }
            SkillTree tree = result.getOrThrow();
            if (tree.currency() == SkillTree.Currency.XP_LEVELS
                    && (tree.mastery().flatMap(SkillTree.Mastery::pointsPerLevelField).isPresent() || !tree.pointsFrom().isEmpty())) {
                warnings.add("Skill tree " + id + " is paid in xp_levels, so its points_per_level and points_from are ignored");
            }
            loaded.put(id, tree);
        });
        return new Loaded(Map.copyOf(loaded), warnings, errors);
    }

    /** Each "nodes" entry that fails to decode on its own, as "node &lt;id or #index&gt;: message". */
    private static List<String> nodeErrors(JsonElement json, DynamicOps<JsonElement> ops) {
        List<String> errors = new ArrayList<>();
        if (!(json instanceof JsonObject file && file.get("nodes") instanceof JsonArray nodes)) return errors;
        for (int i = 0; i < nodes.size(); i++) {
            JsonElement node = nodes.get(i);
            Optional<String> error = SkillTree.Node.CODEC.parse(ops, node).error().map(DataResult.Error::message);
            if (error.isEmpty()) continue;
            String name = node instanceof JsonObject o && o.get("id") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "#" + i;
            errors.add("node " + name + ": " + error.get());
        }
        return errors;
    }

    /**
     * Checks a tree against its power: set and ability indexes exist, upgraded settings are numbers, every upgrade node
     * bought at once still decodes, and passive nodes hold passive abilities.
     */
    public static DataResult<SkillTree> check(SkillTree tree, Power power) {
        List<String> errors = new ArrayList<>();
        for (SkillTree.Node node : tree.nodes()) {
            Optional<String> error = switch (node.effect()) {
                case SkillTree.Upgrade u -> badIndex(power, u.set(), u.ability()).or(() -> {
                    Ability ability = ability(power, u.set(), u.ability());
                    return encode(ability).flatMap(json -> Upgrades.apply(json, List.of(u))).error()
                            .map(e -> where(u.set(), u.ability(), ability) + ": " + e.message());
                });
                case SkillTree.Unlock u -> badIndex(power, u.set(), u.ability());
                case SkillTree.Passive p -> p.ability().active()
                        ? Optional.of("a passive node needs a passive ability, but " + type(p.ability()) + " is active")
                        : Optional.empty();
            };
            error.ifPresent(e -> errors.add("node \"" + node.id() + "\": " + e));
        }
        if (errors.isEmpty()) {
            Map<List<Integer>, List<SkillTree.Node>> byAbility = tree.nodes().stream().filter(n -> n.effect() instanceof SkillTree.Upgrade)
                    .collect(Collectors.groupingBy(n -> {
                        SkillTree.Upgrade u = (SkillTree.Upgrade) n.effect();
                        return List.of(u.set(), u.ability());
                    }, LinkedHashMap::new, Collectors.toList()));
            byAbility.forEach((at, nodes) -> {
                Ability ability = ability(power, at.get(0), at.get(1));
                upgraded(ability, nodes.stream().map(n -> (SkillTree.Upgrade) n.effect()).toList()).ifError(e -> errors.add(
                        "nodes " + nodes.stream().map(SkillTree.Node::id).collect(Collectors.joining(", "))
                                + " all bought make " + where(at.get(0), at.get(1), ability) + " invalid: " + e.message()));
            });
        }
        return errors.isEmpty() ? DataResult.success(tree) : DataResult.error(() -> String.join("; ", errors));
    }

    /**
     * The power with the owned nodes of its tree: owned upgrades applied per ability in node order (an ability with none
     * keeps its instance), abilities with an unlock node locked until one of them is owned, owned passive nodes in node order.
     */
    public static EffectivePower effective(ResourceLocation id, Power power, Optional<SkillTree> tree, Collection<String> owned) {
        if (tree.isEmpty()) return EffectivePower.of(power);
        Map<EffectivePower.AbilityRef, List<SkillTree.Node>> upgrades = new LinkedHashMap<>();
        Set<EffectivePower.AbilityRef> locked = new HashSet<>(), unlocked = new HashSet<>();
        List<EffectivePower.NodePassive> passives = new ArrayList<>();
        for (SkillTree.Node node : tree.get().nodes()) {
            boolean has = owned.contains(node.id());
            switch (node.effect()) {
                case SkillTree.Upgrade u -> {
                    if (has) upgrades.computeIfAbsent(new EffectivePower.AbilityRef(u.set(), u.ability()), k -> new ArrayList<>()).add(node);
                }
                case SkillTree.Unlock u -> (has ? unlocked : locked).add(new EffectivePower.AbilityRef(u.set(), u.ability()));
                case SkillTree.Passive p -> {
                    if (has) passives.add(new EffectivePower.NodePassive(node.id(), p.ability()));
                }
            }
        }
        locked.removeAll(unlocked);
        List<List<Ability>> sets = power.sets().stream().map(s -> new ArrayList<>(s.abilities())).collect(Collectors.toList());
        upgrades.forEach((at, nodes) -> {
            Ability file = sets.get(at.set()).get(at.ability());
            // The load check bought every upgrade at once; a subset can still leave a range, so that ability stays as filed.
            upgraded(file, nodes.stream().map(n -> (SkillTree.Upgrade) n.effect()).toList()).ifSuccess(a -> sets.get(at.set()).set(at.ability(), a))
                    .ifError(e -> BeyondTheMultiverse.LOGGER.error("Power {} set {} ability {} ({}): nodes {} make it invalid, so they do nothing: {}",
                            id, at.set(), at.ability(), type(file), nodes.stream().map(SkillTree.Node::id).collect(Collectors.joining(", ")), e.message()));
        });
        List<AbilitySet> effective = new ArrayList<>();
        for (int s = 0; s < sets.size(); s++) {
            AbilitySet set = power.sets().get(s);
            effective.add(new AbilitySet(set.name(), sets.get(s), set.icons()));
        }
        return new EffectivePower(new Power(power.name(), power.description(), power.icon(), power.unlock(), power.hint(), effective), locked, passives);
    }

    /** The ability with these upgrades applied to its settings. */
    public static DataResult<Ability> upgraded(Ability ability, List<SkillTree.Upgrade> upgrades) {
        return encode(ability).flatMap(json -> Upgrades.apply(json, upgrades)).flatMap(json -> Ability.CODEC.parse(JsonOps.INSTANCE, json));
    }

    /** The node's name key, else one made from its effect: "&lt;ability&gt; &lt;setting&gt;", "Unlock &lt;ability&gt;" or the passive's type name. */
    public static Component name(Power power, SkillTree.Node node) {
        return node.name().<Component>map(Component::translatable).orElseGet(() -> switch (node.effect()) {
            case SkillTree.Upgrade u -> Component.translatable("skill.btm.auto.upgrade", typeName(ability(power, u.set(), u.ability())), settingName(u.setting()));
            case SkillTree.Unlock u -> Component.translatable("skill.btm.auto.unlock", typeName(ability(power, u.set(), u.ability())));
            case SkillTree.Passive p -> typeName(p.ability());
        });
    }

    /** Settings in ticks, shown in seconds. */
    private static final Set<String> TICK_SETTINGS = Set.of("cooldown", "duration", "delay", "trail", "expand");

    /**
     * The node's description key, else what it does: "&lt;ability&gt; &lt;setting&gt; &lt;before&gt; → &lt;after&gt;" for an upgrade (before:
     * with the other owned upgrades of that ability, after: with this node too), "Unlocks &lt;ability&gt;" or "Always on: &lt;passive&gt;".
     */
    public static Component effectText(Power power, SkillTree.Node node, Collection<String> owned) {
        if (node.description().isPresent()) return Component.translatable(node.description().get());
        return switch (node.effect()) {
            case SkillTree.Upgrade u -> {
                Ability ability = ability(power, u.set(), u.ability());
                List<SkillTree.Upgrade> others = otherUpgrades(node, owned, u);
                List<SkillTree.Upgrade> with = new ArrayList<>(others);
                with.add(u);
                boolean ticks = TICK_SETTINGS.contains(u.setting());
                yield Component.translatable(ticks ? "skill.btm.effect.upgrade_seconds" : "skill.btm.effect.upgrade", typeName(ability), settingName(u.setting()),
                        value(ability, others, u.setting(), ticks), value(ability, with, u.setting(), ticks));
            }
            case SkillTree.Unlock u -> Component.translatable("skill.btm.effect.unlock", ability(power, u.set(), u.ability()).describe());
            case SkillTree.Passive p -> Component.translatable("skill.btm.effect.passive", p.ability().describe());
        };
    }

    /** The other owned upgrades of {@code of}'s ability, in node order, from the loaded tree holding {@code node}. */
    private static List<SkillTree.Upgrade> otherUpgrades(SkillTree.Node node, Collection<String> owned, SkillTree.Upgrade of) {
        // By identity: two trees may hold equal nodes.
        return trees.values().stream().filter(t -> t.nodes().stream().anyMatch(n -> n == node)).findFirst().map(t -> t.nodes().stream()
                .filter(n -> !n.id().equals(node.id()) && owned.contains(n.id())
                        && n.effect() instanceof SkillTree.Upgrade u && u.set() == of.set() && u.ability() == of.ability())
                .map(n -> (SkillTree.Upgrade) n.effect()).toList()).orElse(List.of());
    }

    /** The setting's value after these upgrades (the load check made sure it is a number), ticks as seconds. */
    private static String value(Ability ability, List<SkillTree.Upgrade> upgrades, String setting, boolean ticks) {
        double v = encode(ability).flatMap(json -> Upgrades.apply(json, upgrades)).getOrThrow().get(setting).getAsDouble();
        return Settings.num((float) (ticks ? v / 20 : v));
    }

    /** The node's icon, else the upgraded or unlocked ability's, else the passive type's. */
    static ResourceLocation icon(Power power, SkillTree.Node node) {
        return node.icon().orElseGet(() -> switch (node.effect()) {
            case SkillTree.Upgrade u -> power.sets().get(u.set()).icon(u.ability());
            case SkillTree.Unlock u -> power.sets().get(u.set()).icon(u.ability());
            case SkillTree.Passive p -> type(p.ability()).withPath(path -> "textures/ability/" + path + ".png");
        });
    }

    private static Component settingName(String setting) {
        return Component.translatableWithFallback("skill.btm.setting." + setting, setting.replace('_', ' '));
    }

    private static Component typeName(Ability ability) {
        ResourceLocation type = type(ability);
        return Component.translatableWithFallback("ability_type." + type.getNamespace() + "." + type.getPath(), type.getPath().replace('_', ' '));
    }

    /** Warns about condition and points_from advancements that do not exist. */
    public static void warnMissingAdvancements(MinecraftServer server) {
        ServerAdvancementManager advancements = server.getAdvancements();
        trees.forEach((id, tree) -> missingAdvancements(id, tree, a -> advancements.get(a) != null).forEach(BeyondTheMultiverse.LOGGER::warn));
    }

    /** One warning per condition or points_from advancement that does not exist. */
    public static List<String> missingAdvancements(ResourceLocation id, SkillTree tree, Predicate<ResourceLocation> exists) {
        List<String> warnings = new ArrayList<>();
        for (SkillTree.Node node : tree.nodes()) {
            node.condition().filter(exists.negate()).ifPresent(a -> warnings.add(
                    "Skill tree " + id + " node " + node.id() + " needs advancement " + a + ", which does not exist; the node can never be bought"));
        }
        for (SkillTree.PointsFrom from : tree.pointsFrom()) {
            if (!exists.test(from.advancement())) warnings.add(
                    "Skill tree " + id + " gives points for advancement " + from.advancement() + ", which does not exist; those points can never be earned");
        }
        return warnings;
    }

    private static Optional<String> badIndex(Power power, int set, int ability) {
        if (set < 0 || set >= power.sets().size())
            return Optional.of("set " + set + " does not exist (the power has " + power.sets().size() + ")");
        int count = power.sets().get(set).abilities().size();
        if (ability < 0 || ability >= count)
            return Optional.of("ability " + ability + " does not exist in set " + set + " (it has " + count + ")");
        return Optional.empty();
    }

    private static Ability ability(Power power, int set, int ability) {
        return power.sets().get(set).abilities().get(ability);
    }

    private static DataResult<JsonObject> encode(Ability ability) {
        return Ability.CODEC.encodeStart(JsonOps.INSTANCE, ability).map(JsonElement::getAsJsonObject);
    }

    private static String where(int set, int index, Ability ability) {
        return "set " + set + " ability " + index + " (" + type(ability) + ")";
    }

    private static ResourceLocation type(Ability ability) {
        return BtmAbilities.REGISTRY.getKey(ability.type());
    }
}
