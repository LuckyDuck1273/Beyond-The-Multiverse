package com.plaguegiver132.btm.universe;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.Power;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Builds the {@link UniverseIndex} once the server has started and reports creator mistakes in the log. */
public final class UniverseIndexHolder {
    private static UniverseIndex index;

    private UniverseIndexHolder() {}

    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        Set<ResourceKey<Level>> existing = server.levelKeys();

        Map<ResourceKey<Universe>, Universe> universes = new HashMap<>();
        server.registryAccess().registryOrThrow(BtmRegistries.UNIVERSE).entrySet().forEach(e -> universes.put(e.getKey(), e.getValue()));
        UniverseIndex built = new UniverseIndex(universes, existing);
        for (UniverseIndex.Problem problem : built.problems()) {
            if (problem.error()) BeyondTheMultiverse.LOGGER.error(problem.message());
            else BeyondTheMultiverse.LOGGER.warn(problem.message());
        }

        for (Map.Entry<ResourceKey<Planet>, Planet> e : server.registryAccess().registryOrThrow(BtmRegistries.PLANET).entrySet()) {
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, e.getKey().location());
            if (!existing.contains(dim)) {
                BeyondTheMultiverse.LOGGER.warn("Planet {} describes a dimension that does not exist on this server", dim.location());
            }
            e.getValue().lock().filter(lock -> server.getAdvancements().get(lock) == null).ifPresent(lock ->
                    BeyondTheMultiverse.LOGGER.warn("Planet {} is locked behind advancement {}, which does not exist; the planet stays locked", dim.location(), lock));
        }

        Registry<Power> powers = server.registryAccess().registryOrThrow(BtmRegistries.POWER);
        for (Map.Entry<ResourceKey<Power>, Power> e : powers.entrySet()) {
            e.getValue().unlock().filter(unlock -> server.getAdvancements().get(unlock) == null).ifPresent(unlock ->
                    BeyondTheMultiverse.LOGGER.warn("Power {} is unlocked by advancement {}, which does not exist; the power can only come from a core, a quest or a command", e.getKey().location(), unlock));
        }
        for (Map.Entry<ResourceKey<Universe>, Universe> e : universes.entrySet()) {
            for (ResourceLocation power : e.getValue().powers()) {
                if (!powers.containsKey(power)) {
                    BeyondTheMultiverse.LOGGER.warn("Universe {} lists power {}, which does not exist; it is not counted", e.getKey().location(), power);
                }
            }
        }

        index = built;
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        index = null;
    }

    public static UniverseIndex get() {
        if (index == null) throw new IllegalStateException("The universe index exists only while a server is running");
        return index;
    }

    public static Planet planet(MinecraftServer server, ResourceKey<Level> dim) {
        return server.registryAccess().registryOrThrow(BtmRegistries.PLANET).getOptional(dim.location()).orElse(Planet.DEFAULT);
    }

    /** The planet of a level on either side; a client has no planets when its server lacks the mod. */
    public static Planet planet(Level level) {
        return level.registryAccess().registry(BtmRegistries.PLANET).flatMap(planets -> planets.getOptional(level.dimension().location())).orElse(Planet.DEFAULT);
    }
}
