package com.plaguegiver132.btm.power.ability;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.network.ThreatsPayload;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Passive: endless night vision (no flicker), and mobs within {@code radius} blocks that are hunting the player are
 * outlined in violet for that player only (synced to their client, not the vanilla Glowing effect).
 */
public record AbyssalSightAbility(int radius) implements Ability {
    public static final MapCodec<AbyssalSightAbility> CODEC = Settings.intSetting("radius", 1, 64, 16).xmap(AbyssalSightAbility::new, AbyssalSightAbility::radius);

    private static final int SYNC_TICKS = 5;
    private static final NightVisionAbility NIGHT_VISION = new NightVisionAbility();
    // Players last sent a non-empty list, so an empty one goes out once when the last hunter stops. Not saved.
    private static final Map<UUID, List<Integer>> SENT = new ConcurrentHashMap<>();

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.ABYSSAL_SIGHT.get();
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        NIGHT_VISION.apply(player, id);
    }

    @Override
    public void tick(ServerPlayer player) {
        NIGHT_VISION.tick(player);
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        NIGHT_VISION.remove(player, id);
        SENT.remove(player.getUUID());
        PacketDistributor.sendToPlayer(player, new ThreatsPayload(List.of()));
    }

    @Override
    public void everyTick(ServerPlayer player) {
        if (player.tickCount % SYNC_TICKS == 0) sync(player);
    }

    /** Sends the hunters to the player's client when there are any, or once when there stop being any. */
    public void sync(ServerPlayer player) {
        List<Integer> ids = hunters(player).stream().map(Mob::getId).toList();
        if (ids.isEmpty() && SENT.remove(player.getUUID()) == null) return;
        if (!ids.isEmpty()) SENT.put(player.getUUID(), ids);
        PacketDistributor.sendToPlayer(player, new ThreatsPayload(ids));
    }

    /** Living mobs within {@code radius} whose target is the player. */
    public List<Mob> hunters(ServerPlayer player) {
        Vec3 at = player.position();
        return player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(radius),
                m -> m.isAlive() && m.getTarget() == player && m.position().distanceTo(at) <= radius);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.abyssal_sight", Settings.num(radius));
    }
}
