package com.plaguegiver132.btm;

import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue TRAVEL_COOLDOWN_TICKS = BUILDER
            .comment("Ticks a player must wait between two trips with the Portal Device (20 ticks = 1 second); never less than a portal's 11-second life")
            .defineInRange("travelCooldownTicks", 200, 0, 72000);

    public static final ModConfigSpec.IntValue COMBAT_TICKS = BUILDER
            .comment("The Portal Device is blocked for this many ticks after the player's last hit on, or from, a living entity (max 100, because the game forgets the attacker after that; ends early if the opponent dies)")
            .defineInRange("combatTicks", 100, 0, 100);

    public static final ModConfigSpec.IntValue POWER_SLOTS = BUILDER
            .comment("Powers each player can equip at once (1-3); one is selected and its abilities fill the 5 ability keys. Lowering it unequips powers in removed slots; they stay unlocked.")
            .defineInRange("powerSlots", 3, 1, 3);

    static final ModConfigSpec SPEC = BUILDER.build();
}
