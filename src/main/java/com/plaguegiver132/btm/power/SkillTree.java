package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.ability.Settings;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

/**
 * A power's skill tree, from data/&lt;ns&gt;/btm/skill_tree/&lt;path&gt;.json; its id is the power's. The codec checks the tree
 * on its own; {@link SkillTrees#check} checks it against its power.
 */
public record SkillTree(Currency currency, Optional<Mastery> mastery, List<PointsFrom> pointsFrom, List<Node> nodes) {
    public static final int MAX_NODES = 64;

    public static final Codec<SkillTree> CODEC = RecordCodecBuilder.<SkillTree>create(i -> i.group(
            Currency.CODEC.optionalFieldOf("currency", Currency.SKILL_POINTS).forGetter(SkillTree::currency),
            Mastery.CODEC.optionalFieldOf("mastery").forGetter(SkillTree::mastery),
            PointsFrom.CODEC.listOf().optionalFieldOf("points_from", List.of()).forGetter(SkillTree::pointsFrom),
            Node.CODEC.listOf().fieldOf("nodes").forGetter(SkillTree::nodes)
    ).apply(i, SkillTree::new)).validate(SkillTree::validate);

    public SkillTree {
        pointsFrom = List.copyOf(pointsFrom);
        nodes = List.copyOf(nodes);
    }

    public Optional<Node> node(String id) {
        return nodes.stream().filter(n -> n.id().equals(id)).findFirst();
    }

    private static DataResult<SkillTree> validate(SkillTree tree) {
        if (tree.nodes.isEmpty() || tree.nodes.size() > MAX_NODES)
            return DataResult.error(() -> "a skill tree has 1 to " + MAX_NODES + " nodes, got " + tree.nodes.size());
        Map<String, Node> byId = new HashMap<>();
        for (Node n : tree.nodes) {
            if (byId.put(n.id(), n) != null) return DataResult.error(() -> "duplicate node id \"" + n.id() + "\"");
        }
        for (Node n : tree.nodes) {
            for (String r : n.requires()) {
                if (!byId.containsKey(r)) return DataResult.error(() -> "node \"" + n.id() + "\" requires \"" + r + "\", which is not in the tree");
            }
        }
        Set<String> done = new HashSet<>();
        for (Node n : tree.nodes) {
            Optional<String> loop = cycle(n.id(), byId, new LinkedHashSet<>(), done);
            if (loop.isPresent()) return DataResult.error(() -> "nodes form a requires cycle: " + loop.get());
        }
        for (Node n : tree.nodes) {
            if (n.mastery() == 0) continue;
            if (tree.mastery.isEmpty())
                return DataResult.error(() -> "node \"" + n.id() + "\" needs mastery " + n.mastery() + ", but the tree has no \"mastery\"");
            int max = tree.mastery.get().maxLevel();
            if (n.mastery() > max)
                return DataResult.error(() -> "node \"" + n.id() + "\" needs mastery " + n.mastery() + ", above the tree's max_level " + max);
        }
        return DataResult.success(tree);
    }

    /** A requires cycle reachable from {@code id}, as "a -> b -> a". */
    private static Optional<String> cycle(String id, Map<String, Node> byId, LinkedHashSet<String> path, Set<String> done) {
        if (done.contains(id)) return Optional.empty();
        if (!path.add(id)) {
            List<String> on = new ArrayList<>(path);
            return Optional.of(String.join(" -> ", on.subList(on.indexOf(id), on.size())) + " -> " + id);
        }
        for (String r : byId.get(id).requires()) {
            Optional<String> loop = cycle(r, byId, path, done);
            if (loop.isPresent()) return loop;
        }
        path.remove(id);
        done.add(id);
        return Optional.empty();
    }

    public enum Currency implements StringRepresentable {
        SKILL_POINTS, XP_LEVELS;

        public static final Codec<Currency> CODEC = StringRepresentable.fromEnum(Currency::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** XP per ability use, per target hit, per kill, and per full minute equipped. */
    public record Xp(int use, int hit, int kill, int time) {
        public static final Xp DEFAULT = new Xp(1, 2, 10, 0);
        static final Codec<Xp> CODEC = RecordCodecBuilder.create(i -> i.group(
                Settings.intSetting("use", 0, 1000, DEFAULT.use).forGetter(Xp::use),
                Settings.intSetting("hit", 0, 1000, DEFAULT.hit).forGetter(Xp::hit),
                Settings.intSetting("kill", 0, 1000, DEFAULT.kill).forGetter(Xp::kill),
                Settings.intSetting("time", 0, 1000, DEFAULT.time).forGetter(Xp::time)
        ).apply(i, Xp::new));
    }

    /** The power's own level and XP bar; {@code pointsPerLevelField} is empty when the file leaves it out. */
    public record Mastery(int maxLevel, int baseXp, float growth, Xp xp, Optional<Integer> pointsPerLevelField) {
        static final Codec<Mastery> CODEC = RecordCodecBuilder.create(i -> i.group(
                Settings.intSetting("max_level", 1, 100, 20).forGetter(Mastery::maxLevel),
                Settings.intSetting("base_xp", 1, 100000, 50).forGetter(Mastery::baseXp),
                Settings.floatSetting("growth", 1f, 3f, 1.25f).forGetter(Mastery::growth),
                Xp.CODEC.optionalFieldOf("xp", Xp.DEFAULT).forGetter(Mastery::xp),
                Settings.intRange("points_per_level", 0, 10).optionalFieldOf("points_per_level").forGetter(Mastery::pointsPerLevelField)
        ).apply(i, Mastery::new));

        public int pointsPerLevel() {
            return pointsPerLevelField.orElse(1);
        }
    }

    /** Skill points given while the player has the advancement. */
    public record PointsFrom(ResourceLocation advancement, int points) {
        static final Codec<PointsFrom> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("advancement").forGetter(PointsFrom::advancement),
                Settings.intRange("points", 1, 100).fieldOf("points").forGetter(PointsFrom::points)
        ).apply(i, PointsFrom::new));
    }

    public record Node(String id, Optional<String> name, Optional<String> description, Optional<ResourceLocation> icon, int x, int y,
                       List<String> requires, int cost, Optional<ResourceLocation> condition, int mastery, Effect effect) {
        static final Codec<Node> CODEC = RecordCodecBuilder.<Node>create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Node::id),
                Codec.STRING.optionalFieldOf("name").forGetter(Node::name),
                Codec.STRING.optionalFieldOf("description").forGetter(Node::description),
                ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(Node::icon),
                Codec.INT.fieldOf("x").forGetter(Node::x),
                Codec.INT.fieldOf("y").forGetter(Node::y),
                Codec.STRING.listOf().optionalFieldOf("requires", List.of()).forGetter(Node::requires),
                Settings.intSetting("cost", 0, 100, 1).forGetter(Node::cost),
                ResourceLocation.CODEC.optionalFieldOf("condition").forGetter(Node::condition),
                Settings.intSetting("mastery", 0, 100, 0).forGetter(Node::mastery),
                Effect.CODEC.fieldOf("effect").forGetter(Node::effect)
        ).apply(i, Node::new)).validate(Node::validate);

        public Node {
            requires = List.copyOf(requires);
        }

        private static DataResult<Node> validate(Node n) {
            if (!n.id.matches("[a-z0-9_]+")) return DataResult.error(() -> "node id \"" + n.id + "\" may only use a-z, 0-9 and _");
            if (n.effect instanceof Upgrade u && u.add().isPresent() == u.multiply().isPresent())
                return DataResult.error(() -> "node \"" + n.id + "\": an upgrade needs exactly one of \"add\" or \"multiply\"");
            return DataResult.success(n);
        }
    }

    /** {@code "type"}: upgrade, unlock or passive. */
    public sealed interface Effect permits Upgrade, Unlock, Passive {
        Codec<Effect> CODEC = Codec.STRING.validate(t -> t.equals("upgrade") || t.equals("unlock") || t.equals("passive")
                        ? DataResult.success(t)
                        : DataResult.error(() -> "unknown effect type \"" + t + "\" (use upgrade, unlock or passive)"))
                .dispatch("type", e -> switch (e) {
                    case Upgrade u -> "upgrade";
                    case Unlock u -> "unlock";
                    case Passive p -> "passive";
                }, t -> switch (t) {
                    case "upgrade" -> Upgrade.CODEC;
                    case "unlock" -> Unlock.CODEC;
                    default -> Passive.CODEC;
                });
    }

    /** Adds to or multiplies one numeric setting of ability {@code ability} in set {@code set}; exactly one of add/multiply. */
    public record Upgrade(int set, int ability, String setting, Optional<Double> add, Optional<Double> multiply) implements Effect {
        static final MapCodec<Upgrade> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("set", 0).forGetter(Upgrade::set),
                Codec.INT.fieldOf("ability").forGetter(Upgrade::ability),
                Codec.STRING.fieldOf("setting").forGetter(Upgrade::setting),
                Codec.DOUBLE.optionalFieldOf("add").forGetter(Upgrade::add),
                Codec.DOUBLE.optionalFieldOf("multiply").forGetter(Upgrade::multiply)
        ).apply(i, Upgrade::new));
    }

    /** The ability stays locked until this node is bought. */
    public record Unlock(int set, int ability) implements Effect {
        static final MapCodec<Unlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("set", 0).forGetter(Unlock::set),
                Codec.INT.fieldOf("ability").forGetter(Unlock::ability)
        ).apply(i, Unlock::new));
    }

    /** An extra always-on ability while the power is equipped. */
    public record Passive(Ability ability) implements Effect {
        static final MapCodec<Passive> CODEC = Ability.CODEC.fieldOf("ability").xmap(Passive::new, Passive::ability);
    }
}
