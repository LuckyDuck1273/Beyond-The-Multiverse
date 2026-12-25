package com.plaguegiver132.btm.check;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.network.CheckAssetsPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** {@code /btm check [<namespace>]}, permission level 2: lists the mistakes in creators' packs and returns how many there are. */
public final class CheckCommand {
    private static final int MAX_LINES = 20;

    private CheckCommand() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("btm").then(Commands.literal("check").requires(source -> source.hasPermission(2))
                .executes(ctx -> check(ctx.getSource(), Optional.empty()))
                .then(Commands.argument("namespace", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(ctx.getSource().getServer().getResourceManager()
                                .listResources("btm", f -> true).keySet().stream().map(ResourceLocation::getNamespace).distinct(), builder))
                        .executes(ctx -> check(ctx.getSource(), Optional.of(StringArgumentType.getString(ctx, "namespace")))))));
    }

    private static int check(CommandSourceStack source, Optional<String> namespace) {
        PackChecker.Result result = PackChecker.check(source.getServer(), source.getServer().getResourceManager(), namespace);
        if (namespace.isPresent() && result.files() == 0 && result.problems().isEmpty()) {
            source.sendFailure(Component.translatable("commands.btm.check.none", namespace.get()));
            return 0;
        }
        int errors = (int) result.problems().stream().filter(PackChecker.Problem::error).count();
        Component files = count("file", result.files());
        show(result.problems().isEmpty() ? Component.translatable("commands.btm.check.ok", files)
                : Component.translatable("commands.btm.check.result", files, count("error", errors), count("warning", result.problems().size() - errors)),
                result.problems(), line -> source.sendSuccess(() -> line, false));
        ServerPlayer player = source.getPlayer();
        // Only a client has resource packs; it answers in its own chat.
        if (player != null) PacketDistributor.sendToPlayer(player, new CheckAssetsPayload(result.assets()));
        else source.sendSuccess(() -> Component.translatable("commands.btm.check.console"), false);
        return result.problems().size();
    }

    /** Sends the header and the first {@link #MAX_LINES} problems, errors first, to {@code chat}, and every problem to the log. */
    public static void show(Component header, List<PackChecker.Problem> problems, Consumer<Component> chat) {
        List<PackChecker.Problem> sorted = Stream.concat(problems.stream().filter(PackChecker.Problem::error), problems.stream().filter(p -> !p.error())).toList();
        chat.accept(header);
        sorted.stream().limit(MAX_LINES).forEach(p -> chat.accept(Component.literal((p.error() ? "✖ " : "⚠ ") + p.text())
                .withStyle(p.error() ? ChatFormatting.RED : ChatFormatting.YELLOW)));
        if (sorted.size() > MAX_LINES) chat.accept(Component.translatable("commands.btm.check.more", sorted.size() - MAX_LINES));
        for (PackChecker.Problem p : sorted) {
            if (p.error()) BeyondTheMultiverse.LOGGER.error(p.text());
            else BeyondTheMultiverse.LOGGER.warn(p.text());
        }
    }

    /** "1 error", "2 errors". */
    public static Component count(String what, int count) {
        return Component.translatable("commands.btm.check." + what + (count == 1 ? "" : "s"), count);
    }
}
