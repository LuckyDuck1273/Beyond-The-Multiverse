package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /btm skill points|unlock|reset|info} and {@code /btm mastery add|set}, permission level 2. Each change returns
 * the number of players whose progress changed.
 */
public final class SkillCommands {
    private static final DynamicCommandExceptionType NO_TREE = error("commands.btm.skill.no_tree");
    private static final DynamicCommandExceptionType UNKNOWN_NODE = error("commands.btm.skill.unknown_node");
    private static final DynamicCommandExceptionType NO_POINTS = error("commands.btm.skill.no_points");
    private static final DynamicCommandExceptionType NO_MASTERY = error("commands.btm.mastery.none");
    private static final SuggestionProvider<CommandSourceStack> NODES = (ctx, builder) -> SharedSuggestionProvider.suggest(
            SkillTrees.get(ResourceLocationArgument.getId(ctx, "power")).map(t -> t.nodes().stream().map(SkillTree.Node::id)).orElse(Stream.empty()), builder);

    private SkillCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("btm")
                .then(Commands.literal("skill").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("points").then(targets(power()
                                .then(Commands.literal("add").then(Commands.argument("amount", IntegerArgumentType.integer()).executes(ctx -> points(ctx, false))))
                                .then(Commands.literal("set").then(Commands.argument("amount", IntegerArgumentType.integer(0)).executes(ctx -> points(ctx, true)))))))
                        .then(Commands.literal("unlock").then(targets(power()
                                .then(Commands.argument("node", StringArgumentType.word()).suggests(NODES).executes(SkillCommands::unlock)))))
                        .then(Commands.literal("reset").then(targets(power().executes(SkillCommands::reset))))
                        .then(Commands.literal("info").then(Commands.argument("target", EntityArgument.player()).then(power().executes(SkillCommands::info)))))
                .then(Commands.literal("mastery").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("add").then(targets(power()
                                .then(Commands.argument("xp", LongArgumentType.longArg(0)).executes(SkillCommands::addXp)))))
                        .then(Commands.literal("set").then(targets(power()
                                .then(Commands.argument("level", IntegerArgumentType.integer(0)).executes(SkillCommands::setLevel)))))));
    }

    /** {@code points add} adds to bonus_points; {@code points set} moves bonus_points so available points equal the amount. */
    private static int points(CommandContext<CommandSourceStack> ctx, boolean set) throws CommandSyntaxException {
        ResourceLocation power = PowerCommands.power(ctx).location();
        if (tree(power).currency() != SkillTree.Currency.SKILL_POINTS) throw NO_POINTS.create(power);
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        return each(ctx, "commands.btm.skill.points", player -> {
            SkillProgress p = SkillService.progress(player, power);
            long delta = set ? (long) amount - SkillService.availablePoints(player, power) : amount;
            int bonus = Math.clamp(p.bonusPoints() + delta, -SkillProgress.MAX_BONUS, SkillProgress.MAX_BONUS);
            if (bonus == p.bonusPoints()) return false;
            SkillService.set(player, power, new SkillProgress(p.nodes(), p.free(), p.spentLevels(), p.masteryXp(), bonus, p.uses(), p.kills()));
            PowerService.changed(player);
            return true;
        }, power.toString());
    }

    /** Owns the node as free: requires, condition, mastery and cost are ignored, and a reset refunds nothing for it. */
    private static int unlock(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation power = PowerCommands.power(ctx).location();
        String node = StringArgumentType.getString(ctx, "node");
        if (tree(power).node(node).isEmpty()) throw UNKNOWN_NODE.create(node);
        return each(ctx, "commands.btm.skill.unlock", player -> {
            SkillProgress p = SkillService.progress(player, power);
            if (p.nodes().contains(node)) return false;
            List<String> nodes = new ArrayList<>(p.nodes());
            nodes.add(node);
            Set<String> free = new HashSet<>(p.free());
            free.add(node);
            SkillService.set(player, power, new SkillProgress(nodes, free, p.spentLevels(), p.masteryXp(), p.bonusPoints(), p.uses(), p.kills()));
            PowerService.changed(player);
            return true;
        }, node, power.toString());
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation power = PowerCommands.power(ctx).location();
        tree(power);
        return each(ctx, "commands.btm.skill.reset", player -> !SkillService.progress(player, power).nodes().isEmpty()
                && SkillService.reset(player, power, true) == null, power.toString());
    }

    private static int addXp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation power = PowerCommands.power(ctx).location();
        mastery(power);
        long xp = LongArgumentType.getLong(ctx, "xp");
        return each(ctx, "commands.btm.mastery.add", player -> {
            long before = SkillService.progress(player, power).masteryXp();
            SkillService.addXp(player, power, xp);
            return SkillService.progress(player, power).masteryXp() != before;
        }, xp, power.toString());
    }

    private static int setLevel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation power = PowerCommands.power(ctx).location();
        SkillTree.Mastery m = mastery(power);
        int level = Math.min(IntegerArgumentType.getInteger(ctx, "level"), m.maxLevel());
        long xp = SkillMath.xpForLevel(m, level);
        return each(ctx, "commands.btm.mastery.set", player -> {
            SkillProgress p = SkillService.progress(player, power);
            if (p.masteryXp() == xp) return false;
            SkillService.set(player, power, new SkillProgress(p.nodes(), p.free(), p.spentLevels(), xp, p.bonusPoints(), p.uses(), p.kills()));
            PowerService.changed(player);
            return true;
        }, power.toString(), level);
    }

    /** Mastery level (total XP / XP for the next level, or the cap at max), available skill points and owned nodes. */
    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "target");
        ResourceLocation power = PowerCommands.power(ctx).location();
        SkillTree tree = tree(power);
        SkillProgress p = SkillService.progress(player, power);
        int level = SkillService.masteryLevel(player, power);
        long next = tree.mastery().map(m -> SkillMath.xpForLevel(m, Math.min(level + 1, m.maxLevel()))).orElse(0L);
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.btm.skill.info", player.getDisplayName(), power.toString(), level,
                p.masteryXp(), next, SkillService.availablePoints(player, power), String.join(", ", p.nodes())), false);
        return 1;
    }

    private static int each(CommandContext<CommandSourceStack> ctx, String key, Predicate<ServerPlayer> action, Object... args) throws CommandSyntaxException {
        int changed = (int) EntityArgument.getPlayers(ctx, "targets").stream().filter(action).count();
        Object[] all = Arrays.copyOf(args, args.length + 1);
        all[args.length] = changed;
        ctx.getSource().sendSuccess(() -> Component.translatable(key, all), true);
        return changed;
    }

    private static SkillTree tree(ResourceLocation power) throws CommandSyntaxException {
        return SkillTrees.get(power).orElseThrow(() -> NO_TREE.create(power));
    }

    private static SkillTree.Mastery mastery(ResourceLocation power) throws CommandSyntaxException {
        return tree(power).mastery().orElseThrow(() -> NO_MASTERY.create(power));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> targets(ArgumentBuilder<CommandSourceStack, ?> power) {
        return Commands.argument("targets", EntityArgument.players()).then(power);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> power() {
        return Commands.argument("power", ResourceLocationArgument.id()).suggests(PowerCommands.POWERS);
    }

    private static DynamicCommandExceptionType error(String key) {
        return new DynamicCommandExceptionType(arg -> Component.translatable(key, String.valueOf(arg)));
    }
}
