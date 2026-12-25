package com.plaguegiver132.btm.power;

import java.util.Collection;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /btm power grant|revoke <targets> <power>}, {@code /btm power list [<target>]} and {@code /btm quest reset|skip <targets> <power>}, permission level 2. */
public final class PowerCommands {
    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
            id -> Component.translatable("commands.btm.power.unknown", String.valueOf(id)));
    static final SuggestionProvider<CommandSourceStack> POWERS = (ctx, builder) ->
            SharedSuggestionProvider.suggestResource(ctx.getSource().registryAccess().registryOrThrow(BtmRegistries.POWER).keySet(), builder);

    private PowerCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("btm").then(Commands.literal("power")
                .requires(source -> source.hasPermission(2))
                .then(change("power", "grant", PowerService::unlock))
                .then(change("power", "revoke", PowerService::revoke))
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> list(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"))))))
                .then(Commands.literal("quest")
                        .requires(source -> source.hasPermission(2))
                        .then(change("quest", "reset", QuestService::reset))
                        .then(change("quest", "skip", QuestService::skip))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> change(String group, String name, BiPredicate<ServerPlayer, ResourceKey<Power>> action) {
        return Commands.literal(name).then(Commands.argument("targets", EntityArgument.players())
                .then(Commands.argument("power", ResourceLocationArgument.id()).suggests(POWERS).executes(ctx -> {
                    ResourceKey<Power> power = power(ctx);
                    Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                    int changed = (int) targets.stream().filter(p -> action.test(p, power)).count();
                    ctx.getSource().sendSuccess(() -> Component.translatable("commands.btm." + group + "." + name, power.location().toString(), changed), true);
                    return changed;
                })));
    }

    static ResourceKey<Power> power(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "power");
        if (!ctx.getSource().registryAccess().registryOrThrow(BtmRegistries.POWER).containsKey(id)) throw UNKNOWN.create(id);
        return ResourceKey.create(BtmRegistries.POWER, id);
    }

    private static int list(CommandSourceStack source, ServerPlayer player) {
        PlayerPowers powers = PowerService.get(player);
        String unlocked = powers.unlocked().stream().map(ResourceLocation::toString).sorted().collect(Collectors.joining(", "));
        String slots = powers.slots().stream().map(s -> s.map(ResourceLocation::toString).orElse("-")).collect(Collectors.joining(", "));
        source.sendSuccess(() -> Component.translatable("commands.btm.power.list", player.getDisplayName(), unlocked, slots), false);
        return powers.unlocked().size();
    }
}
