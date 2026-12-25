package com.plaguegiver132.btm.travel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.plaguegiver132.btm.Config;
import com.plaguegiver132.btm.power.PowerService;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.universe.Planet;
import com.plaguegiver132.btm.universe.Universe;
import com.plaguegiver132.btm.universe.UniverseIndex;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side travel: what a player may see on the device, and the checked trip itself.
 * The device cooldown is not checked here: the network handler checks and applies it, because it owns the item.
 */
public final class TravelService {
    public record VisiblePlanet(ResourceKey<Level> dimension, Component name, Optional<Component> description,
                                float gravity, boolean breathable, Optional<ResourceLocation> hologram) {}

    /** {@code name} is the universe's translation key; {@code powersFound} of the universe's {@code powersTotal} powers are unlocked. */
    public record VisibleUniverse(ResourceKey<Universe> id, String number, String name, List<VisiblePlanet> planets,
                                  int powersFound, int powersTotal) {}

    /** {@code message} is the translatable text to show the player either way. */
    public record Result(boolean success, Component message) {}

    private TravelService() {}

    /** Universes in index order, each with the planets this player has unlocked; universes with none are left out. */
    public static List<VisibleUniverse> visibleFor(ServerPlayer player) {
        UniverseIndex index = UniverseIndexHolder.get();
        Registry<Universe> universes = player.server.registryAccess().registryOrThrow(BtmRegistries.UNIVERSE);
        List<VisibleUniverse> visible = new ArrayList<>();
        for (ResourceKey<Universe> id : index.universes()) {
            List<VisiblePlanet> planets = new ArrayList<>();
            for (ResourceKey<Level> dim : index.dimensions(id)) {
                Planet planet = UniverseIndexHolder.planet(player.server, dim);
                if (unlocked(player, planet)) {
                    planets.add(new VisiblePlanet(dim, planet.displayName(dim), planet.displayDescription(), planet.gravity(), planet.breathable(), planet.hologram()));
                }
            }
            if (!planets.isEmpty()) {
                Universe universe = universes.getOrThrow(id);
                int[] count = PowerService.universeCount(player, universe);
                visible.add(new VisibleUniverse(id, universe.number(), universe.name(), planets, count[0], count[1]));
            }
        }
        return visible;
    }

    public static Result travel(ServerPlayer player, ResourceLocation universeId, ResourceKey<Level> dim) {
        Result check = check(player, universeId, dim);
        return check.success() ? teleport(player, dim) : check;
    }

    /** Whether this player may go there; a success carries no message. */
    public static Result check(ServerPlayer player, ResourceLocation universeId, ResourceKey<Level> dim) {
        if (inCombat(player)) return failure("message.btm.in_combat");
        // dimensions() is empty for an unknown universe, so this also covers "universe exists".
        if (!UniverseIndexHolder.get().dimensions(ResourceKey.create(BtmRegistries.UNIVERSE, universeId)).contains(dim)) {
            return failure("message.btm.unknown_destination");
        }
        if (!unlocked(player, UniverseIndexHolder.planet(player.server, dim))) return failure("message.btm.locked");
        if (player.server.getLevel(dim) == null || !player.isAlive()) return failure("message.btm.unknown_destination");
        return new Result(true, Component.empty());
    }

    /** The trip itself, unchecked apart from the player being alive: also used for players following through a portal. */
    public static Result teleport(ServerPlayer player, ResourceKey<Level> dim) {
        ServerLevel level = player.server.getLevel(dim);
        if (level == null || !player.isAlive()) return failure("message.btm.unknown_destination");
        Planet planet = UniverseIndexHolder.planet(player.server, dim);
        Vec3 spot = LandingFinder.find(level, planet, player.server);
        player.teleportTo(level, spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        // Another mod can cancel the dimension change.
        if (player.level() != level) return failure("message.btm.unknown_destination");
        player.resetFallDistance();
        return new Result(true, Component.translatable("message.btm.arrived", planet.displayName(dim)));
    }

    // A missing advancement counts as locked.
    private static boolean unlocked(ServerPlayer player, Planet planet) {
        return planet.lock().map(lock -> {
            AdvancementHolder advancement = player.server.getAdvancements().get(lock);
            return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
        }).orElse(true);
    }

    // Vanilla clears these references when the other entity dies (and hurt-by after 100 ticks); a cleared one is ignored.
    public static boolean inCombat(ServerPlayer player) {
        int window = Config.COMBAT_TICKS.get();
        return player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < window
                || player.getLastHurtMob() != null && player.tickCount - player.getLastHurtMobTimestamp() < window;
    }

    private static Result failure(String key) {
        return new Result(false, Component.translatable(key));
    }
}
