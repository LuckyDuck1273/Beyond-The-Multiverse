package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.network.PowerSyncPayload.MasteryView;
import com.plaguegiver132.btm.network.PowerSyncPayload.NodeView;
import com.plaguegiver132.btm.network.PowerSyncPayload.TreeView;
import com.plaguegiver132.btm.travel.TravelService;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

/** Server-side skill tree progress: mastery level, skill points (recalculated, never stored), buying and resetting nodes, and reconciling owned nodes. */
public final class SkillService {
    private SkillService() {}

    public static SkillProgress progress(ServerPlayer player, ResourceLocation power) {
        return player.getData(PowerAttachments.SKILLS).getOrDefault(power, SkillProgress.EMPTY);
    }

    public static void set(ServerPlayer player, ResourceLocation power, SkillProgress progress) {
        Map<ResourceLocation, SkillProgress> all = new HashMap<>(player.getData(PowerAttachments.SKILLS));
        all.put(power, progress);
        player.setData(PowerAttachments.SKILLS, Map.copyOf(all));
    }

    /** The power (which must exist) with this player's owned nodes; cached until {@link #invalidate}. */
    public static EffectivePower effective(ServerPlayer player, ResourceLocation power) {
        return player.getData(PowerAttachments.EFFECTIVE).computeIfAbsent(power,
                id -> SkillTrees.effective(id, PowerService.powers(player).get(id), SkillTrees.get(id), progress(player, id).nodes()));
    }

    public static void invalidate(ServerPlayer player) {
        player.getData(PowerAttachments.EFFECTIVE).clear();
    }

    /** 0 when the power's tree has no mastery. */
    public static int masteryLevel(ServerPlayer player, ResourceLocation power) {
        return SkillTrees.get(power).flatMap(SkillTree::mastery).map(m -> SkillMath.level(m, progress(player, power).masteryXp())).orElse(0);
    }

    /** Mastery levels × points_per_level + held points_from + bonus; 0 without a skill points tree. */
    public static int earnedPoints(ServerPlayer player, ResourceLocation power) {
        return pointsTree(power).map(tree -> earned(player, tree, progress(player, power))).orElse(0);
    }

    /** Earned points minus the current cost of the owned nodes; 0 without a skill points tree. */
    public static int availablePoints(ServerPlayer player, ResourceLocation power) {
        SkillProgress progress = progress(player, power);
        return pointsTree(power).map(tree -> earned(player, tree, progress) - SkillMath.cost(tree, progress.nodes(), progress.free())).orElse(0);
    }

    private static Optional<SkillTree> pointsTree(ResourceLocation power) {
        return SkillTrees.get(power).filter(tree -> tree.currency() == SkillTree.Currency.SKILL_POINTS);
    }

    private static int earned(ServerPlayer player, SkillTree tree, SkillProgress progress) {
        int points = progress.bonusPoints() + tree.mastery().map(m -> SkillMath.level(m, progress.masteryXp()) * m.pointsPerLevel()).orElse(0);
        for (SkillTree.PointsFrom from : tree.pointsFrom()) {
            if (done(player, from.advancement())) points += from.points();
        }
        return points;
    }

    private static boolean done(ServerPlayer player, ResourceLocation advancement) {
        AdvancementHolder holder = player.server.getAdvancements().get(advancement);
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    /**
     * Null when bought, else the refusal to show. Checks, in order: the power is unlocked and the node is in its tree and
     * not owned, not in combat, requires owned, condition done, mastery reached, and the points or XP levels to pay.
     */
    public static Component buy(ServerPlayer player, ResourceLocation power, String id) {
        SkillProgress progress = progress(player, power);
        Optional<SkillTree> tree = SkillTrees.get(power);
        SkillTree.Node node = tree.flatMap(t -> t.node(id)).orElse(null);
        if (!PowerService.get(player).unlocked().contains(power) || node == null || progress.nodes().contains(id))
            return Component.translatable("message.btm.skill.unavailable");
        if (TravelService.inCombat(player)) return Component.translatable("message.btm.skill.in_combat");
        Power file = PowerService.powers(player).get(power);
        Optional<String> missing = node.requires().stream().filter(r -> !progress.nodes().contains(r)).findFirst();
        if (missing.isPresent()) return Component.translatable("message.btm.skill.requires", SkillTrees.name(file, tree.get().node(missing.get()).orElseThrow()));
        Optional<ResourceLocation> condition = node.condition().filter(a -> !done(player, a));
        if (condition.isPresent()) return Component.translatable("message.btm.skill.condition", title(player, condition.get()));
        if (node.mastery() > masteryLevel(player, power)) return Component.translatable("message.btm.skill.mastery", file.displayName(), node.mastery());
        boolean levels = tree.get().currency() == SkillTree.Currency.XP_LEVELS;
        int have = levels ? player.experienceLevel : availablePoints(player, power);
        if (have < node.cost())
            return Component.translatable((levels ? "message.btm.skill.level" : "message.btm.skill.point") + (node.cost() == 1 ? "" : "s"), node.cost(), have);

        List<String> nodes = new ArrayList<>(progress.nodes());
        nodes.add(id);
        Map<String, Integer> spent = new HashMap<>(progress.spentLevels());
        if (levels && node.cost() > 0) {
            int before = player.experienceLevel;
            player.giveExperienceLevels(-node.cost());
            spent.put(id, before - player.experienceLevel); // what was taken: PlayerXpEvent.LevelChange can change or cancel it
        }
        set(player, power, new SkillProgress(nodes, progress.free(), spent, progress.masteryXp(), progress.bonusPoints(), progress.uses(), progress.kills()));
        player.displayClientMessage(Component.translatable("message.btm.skill.learned", SkillTrees.name(file, node)), true);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.6f);
        PowerService.changed(player);
        return null;
    }

    /**
     * Null when reset, else the refusal. Removes every owned node and gives back the XP levels paid for them; mastery,
     * bonus points and counters stay. {@code force} (commands) skips the unlocked and combat checks.
     */
    public static Component reset(ServerPlayer player, ResourceLocation power, boolean force) {
        if (SkillTrees.get(power).isEmpty() || !force && !PowerService.get(player).unlocked().contains(power))
            return Component.translatable("message.btm.skill.unavailable");
        if (!force && TravelService.inCombat(player)) return Component.translatable("message.btm.skill.in_combat");
        SkillProgress progress = progress(player, power);
        set(player, power, new SkillProgress(List.of(), Set.of(), Map.of(), progress.masteryXp(), progress.bonusPoints(), progress.uses(), progress.kills()));
        int refund = progress.spentLevels().values().stream().mapToInt(Integer::intValue).sum();
        if (refund > 0) player.giveExperienceLevels(refund);
        player.displayClientMessage(Component.translatable("message.btm.skill.reset", PowerService.powers(player).get(power).displayName()), true);
        PowerService.changed(player);
        return null;
    }

    /** The power's mastery for the client; empty without tree mastery. */
    static Optional<MasteryView> masteryView(ServerPlayer player, ResourceLocation power) {
        return SkillTrees.get(power).flatMap(SkillTree::mastery).map(m -> {
            long xp = progress(player, power).masteryXp();
            int level = SkillMath.level(m, xp);
            return new MasteryView(level, m.maxLevel(), xp - SkillMath.xpForLevel(m, level), level < m.maxLevel() ? SkillMath.xpToNext(m, level) : 0);
        });
    }

    /** The power's skill tree for the client; empty without a tree. */
    static Optional<TreeView> treeView(ServerPlayer player, ResourceLocation power) {
        return SkillTrees.get(power).map(tree -> {
            Power file = PowerService.powers(player).get(power);
            List<String> owned = progress(player, power).nodes();
            return new TreeView(tree.currency() == SkillTree.Currency.XP_LEVELS, availablePoints(player, power), tree.nodes().stream().map(n -> new NodeView(
                    n.id(), SkillTrees.name(file, n), SkillTrees.effectText(file, n, owned), SkillTrees.icon(file, n), n.x(), n.y(), n.requires(), n.cost(),
                    n.mastery(), n.condition().map(a -> title(player, a)), n.condition().map(a -> done(player, a)).orElse(true), owned.contains(n.id()))).toList());
        });
    }

    /** The advancement's display title, else its id (also for one that does not exist). */
    private static Component title(ServerPlayer player, ResourceLocation advancement) {
        return Optional.ofNullable(player.server.getAdvancements().get(advancement)).flatMap(h -> h.value().display())
                .map(DisplayInfo::getTitle).orElse(Component.literal(advancement.toString()));
    }

    /**
     * Drops owned nodes the tree no longer has, whose requires are gone, or (newest first) that cost more points than
     * are earned, giving back the XP levels paid for them. Powers without a tree keep their progress untouched.
     */
    public static void reconcile(ServerPlayer player) {
        player.getData(PowerAttachments.SKILLS).forEach((power, progress) -> SkillTrees.get(power).ifPresent(tree -> {
            int earned = tree.currency() == SkillTree.Currency.SKILL_POINTS ? earned(player, tree, progress) : 0;
            List<String> kept = SkillMath.reconcile(tree, progress.nodes(), progress.free(), earned);
            if (kept.equals(progress.nodes())) return;
            Set<String> free = new HashSet<>(progress.free());
            Map<String, Integer> spent = new HashMap<>(progress.spentLevels());
            int refund = 0;
            for (String id : progress.nodes()) {
                if (kept.contains(id)) continue;
                free.remove(id);
                Integer levels = spent.remove(id);
                if (levels != null) refund += levels;
            }
            set(player, power, new SkillProgress(kept, free, spent, progress.masteryXp(), progress.bonusPoints(), progress.uses(), progress.kills()));
            if (refund > 0) player.giveExperienceLevels(refund);
        }));
    }

    /** Completing or revoking an advancement a tree names as a condition or points_from changes points: reconcile and sync. */
    public static void onAdvancementProgress(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean grant = event.getProgressType() == AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT;
        if (grant && !event.getAdvancementProgress().isDone()) return;
        ResourceLocation id = event.getAdvancement().id();
        boolean named = SkillTrees.all().values().stream().anyMatch(tree -> tree.pointsFrom().stream().anyMatch(f -> f.advancement().equals(id))
                || tree.nodes().stream().anyMatch(n -> n.condition().equals(Optional.of(id))));
        if (named) PowerService.changed(player);
    }

    /**
     * Adds mastery XP, capped at the max level's total; nothing without tree mastery or at max level. A level up shows a
     * message, plays a sound and runs {@link PowerService#changed}; any other gain only marks a sync (sent within a second).
     */
    public static void addXp(ServerPlayer player, ResourceLocation power, long xp) {
        Optional<SkillTree> tree = SkillTrees.get(power);
        SkillTree.Mastery m = tree.flatMap(SkillTree::mastery).orElse(null);
        if (m == null || xp <= 0) return;
        SkillProgress p = progress(player, power);
        long cap = SkillMath.xpForLevel(m, m.maxLevel());
        if (p.masteryXp() >= cap) return;
        long total = xp >= cap - p.masteryXp() ? cap : p.masteryXp() + xp; // no overflow
        int before = SkillMath.level(m, p.masteryXp()), after = SkillMath.level(m, total);
        set(player, power, new SkillProgress(p.nodes(), p.free(), p.spentLevels(), total, p.bonusPoints(), p.uses(), p.kills()));
        if (after == before) {
            player.setData(PowerAttachments.SYNC_DUE, true);
            return;
        }
        Component name = PowerService.powers(player).get(power).displayName();
        int points = tree.get().currency() == SkillTree.Currency.SKILL_POINTS ? (after - before) * m.pointsPerLevel() : 0;
        player.displayClientMessage(points > 0 ? Component.translatable(points == 1 ? "message.btm.mastery_up_one" : "message.btm.mastery_up", name, after, points)
                : Component.translatable("message.btm.mastery_up_plain", name, after), true);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.4f);
        PowerService.changed(player);
    }

    /** All-time uses (or kills) summed over the progress entries matching the power and ability type filters; empty matches any. */
    public static int count(ServerPlayer player, Optional<ResourceLocation> power, Optional<ResourceLocation> ability, boolean kills) {
        return player.getData(PowerAttachments.SKILLS).entrySet().stream()
                .filter(e -> power.map(e.getKey()::equals).orElse(true))
                .flatMap(e -> (kills ? e.getValue().kills() : e.getValue().uses()).entrySet().stream())
                .filter(c -> ability.map(c.getKey()::equals).orElse(true))
                .mapToInt(Map.Entry::getValue).sum();
    }

    /** Adds one use or kill of {@code ability} under {@code power}, tree or not. */
    private static void increment(ServerPlayer player, ResourceLocation power, ResourceLocation ability, boolean kills) {
        SkillProgress p = progress(player, power);
        Map<ResourceLocation, Integer> counts = new HashMap<>(kills ? p.kills() : p.uses());
        counts.merge(ability, 1, Integer::sum);
        set(player, power, new SkillProgress(p.nodes(), p.free(), p.spentLevels(), p.masteryXp(), p.bonusPoints(), kills ? p.uses() : counts, kills ? counts : p.kills()));
    }

    private static Optional<SkillTree.Xp> xp(ResourceLocation power) {
        return SkillTrees.get(power).flatMap(SkillTree::mastery).map(SkillTree.Mastery::xp);
    }

    /** An active ability of {@code power} fired: count it, fire {@code btm:ability_used}, add use XP. */
    public static void onUse(ServerPlayer player, ResourceLocation power, Ability ability) {
        ResourceLocation type = BtmAbilities.REGISTRY.getKey(ability.type());
        increment(player, power, type, false);
        BeyondTheMultiverse.ABILITY_USED.get().trigger(player, power, type, null);
        xp(power).ifPresent(xp -> addXp(player, power, xp.use()));
    }

    /** One of {@code power}'s abilities hurt a living target (once per target per activation). */
    public static void onHit(ServerPlayer player, ResourceLocation power) {
        xp(power).ifPresent(xp -> addXp(player, power, xp.hit()));
    }

    /** {@code victim} died within 5 s of {@code power}'s ability {@code ability} hurting it: count it, fire {@code btm:ability_kill}, add kill XP. */
    public static void onKill(ServerPlayer player, ResourceLocation power, ResourceLocation ability, LivingEntity victim) {
        increment(player, power, ability, true);
        BeyondTheMultiverse.ABILITY_KILL.get().trigger(player, power, ability, victim);
        xp(power).ifPresent(xp -> addXp(player, power, xp.kill()));
    }

    /** Once a second: each equipped power counts a second, and every full minute earns its {@code time} XP. */
    public static void everySecond(ServerPlayer player) {
        Map<ResourceLocation, Integer> seconds = player.getData(PowerAttachments.EQUIPPED_SECONDS);
        PowerService.get(player).slots().stream().flatMap(Optional::stream).distinct().forEach(power -> {
            int time = xp(power).map(SkillTree.Xp::time).orElse(0);
            if (time == 0) return;
            if (seconds.merge(power, 1, Integer::sum) < 60) return;
            seconds.remove(power);
            addXp(player, power, time);
        });
    }

    /** On /reload (no player): warn about missing advancements, then reconcile and sync everyone against the new trees. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) return;
        SkillTrees.warnMissingAdvancements(event.getPlayerList().getServer());
        event.getPlayerList().getPlayers().forEach(PowerService::changed);
    }
}
