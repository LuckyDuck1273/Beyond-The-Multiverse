package com.plaguegiver132.btm.client;

import java.util.List;

import com.plaguegiver132.btm.check.CheckCommand;
import com.plaguegiver132.btm.check.PackChecker;
import com.plaguegiver132.btm.network.CheckAssetsPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** The client half of {@code /btm check}: names without text and textures no resource pack has. */
public final class AssetCheck {
    private AssetCheck() {}

    public static void handle(CheckAssetsPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        List<PackChecker.Problem> problems = payload.files().stream()
                .flatMap(f -> f.missing(I18n::exists, t -> minecraft.getResourceManager().getResource(t).isPresent()).stream()).toList();
        CheckCommand.show(problems.isEmpty() ? Component.translatable("commands.btm.check.assets_ok")
                : Component.translatable("commands.btm.check.assets", CheckCommand.count("warning", problems.size())),
                problems, minecraft.gui.getChat()::addMessage);
    }
}
