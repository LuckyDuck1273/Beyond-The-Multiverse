package com.plaguegiver132.btm.power;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * Which power's ability is running now, so its hits and kills earn that power mastery XP. Set around an activation and
 * each passive hook, and carried into the projectiles and scheduled tasks they start. Ordinary melee runs in none.
 */
public final class PowerCredit {
    /** {@code ability} is the ability's type id; {@code hit} the entity ids already credited a hit in this activation. */
    public record Credit(UUID player, ResourceLocation power, ResourceLocation ability, Set<Integer> hit) {}

    /** The last power ability to hit an entity, and the server tick it did. */
    public record LastCredit(UUID player, ResourceLocation power, ResourceLocation ability, long tick) {}

    static final int KILL_WINDOW = 100; // ticks: a death within 5 s of a power's hit is its kill

    // Per thread: in single player the client thread ticks blasts and meteors too, and must never see the server's credit.
    private static final ThreadLocal<Credit> CURRENT = new ThreadLocal<>();

    private PowerCredit() {}

    public static Credit of(ServerPlayer player, ResourceLocation power, Ability ability) {
        return new Credit(player.getUUID(), power, BtmAbilities.REGISTRY.getKey(ability.type()), new HashSet<>());
    }

    /** The credit of the ability running now, or null. */
    public static Credit current() {
        return CURRENT.get();
    }

    public static void run(Credit credit, Runnable action) {
        call(credit, () -> {
            action.run();
            return null;
        });
    }

    /** Runs {@code action} with {@code credit} (may be null) as the current one, then puts the previous one back, even if it throws. */
    public static <T> T call(Credit credit, Supplier<T> action) {
        Credit previous = CURRENT.get();
        CURRENT.set(credit);
        try {
            return action.get();
        } finally {
            CURRENT.set(previous);
        }
    }

    /** {@code action}, to run later with the credit current now. */
    public static Runnable wrap(Runnable action) {
        Credit credit = current();
        return () -> run(credit, action);
    }

    /** The current ability hurt {@code target}: remember it for kill credit, and the first hit per target per activation earns hit XP. */
    public static void hit(LivingEntity target) {
        Credit credit = current();
        if (credit == null || target.getUUID().equals(credit.player())) return;
        MinecraftServer server = target.getServer();
        target.setData(PowerAttachments.LAST_CREDIT, new LastCredit(credit.player(), credit.power(), credit.ability(), server.getTickCount()));
        ServerPlayer player = server.getPlayerList().getPlayer(credit.player());
        if (credit.hit().add(target.getId()) && player != null) SkillService.onHit(player, credit.power());
    }

    /** A kill by the running ability's player, else by the power that last hit the victim within {@link #KILL_WINDOW} ticks. */
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        MinecraftServer server = victim.getServer();
        if (victim.level().isClientSide || server == null) return;
        Credit credit = current();
        LastCredit last = victim.getExistingDataOrNull(PowerAttachments.LAST_CREDIT);
        if (credit != null && event.getSource().getEntity() != null && event.getSource().getEntity().getUUID().equals(credit.player()))
            last = new LastCredit(credit.player(), credit.power(), credit.ability(), server.getTickCount());
        if (last == null || server.getTickCount() - last.tick() > KILL_WINDOW) return;
        ServerPlayer player = server.getPlayerList().getPlayer(last.player());
        if (player != null && player != victim) SkillService.onKill(player, last.power(), last.ability(), victim);
    }
}
