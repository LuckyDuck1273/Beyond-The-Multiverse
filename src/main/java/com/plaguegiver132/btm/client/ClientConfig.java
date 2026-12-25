package com.plaguegiver132.btm.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client options (config/btm-client.toml, or Mods > Beyond The Multiverse > Config). */
public final class ClientConfig {
    private ClientConfig() {}

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue SCREEN_EFFECTS = BUILDER
            .comment("Camera effects from powers: a brief FOV kick when dashing and camera shake from big impacts near you")
            .define("screenEffects", true);

    public static final ModConfigSpec SPEC = BUILDER.build();
}
