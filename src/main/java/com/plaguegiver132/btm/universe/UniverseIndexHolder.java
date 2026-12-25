package com.plaguegiver132.btm.universe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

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

        Predicate<ResourceLocation> advancements = a -> server.getAdvancements().get(a) != null;
        Registry<Power> powers = server.registryAccess().registryOrThrow(BtmRegistries.POWER);
        List<String> warnings = new ArrayList<>();
        server.registryAccess().registryOrThrow(BtmRegistries.PLANET).entrySet().forEach(e ->
                warnings.addAll(problems(e.getKey().location(), e.getValue(), existing::contains, advancements)));
        powers.entrySet().forEach(e -> warnings.addAll(problems(e.getKey().location(), e.getValue(), advancements)));
        universes.forEach((id, universe) -> warnings.addAll(problems(id.location(), universe, powers::containsKey)));
        warnings.forEach(BeyondTheMultiverse.LOGGER::warn);

        index = built;
    }

    /** What a planet file refers to that does not exist. */
    public static List<String> problems(ResourceLocation id, Planet planet, Predicate<ResourceKey<Level>> dimensions, Predicate<ResourceLocation> advancements) {
        List<String> problems = new ArrayList<>();
        if (!dimensions.test(ResourceKey.create(Registries.DIMENSION, id)))
            problems.add("Planet " + id + " describes a dimension that does not exist on this server");
        planet.lock().filter(advancements.negate()).ifPresent(lock ->
                problems.add("Planet " + id + " is locked behind advancement " + lock + ", which does not exist; the planet stays locked"));
        return problems;
    }

    /** What a power file refers to that does not exist. */
    public static List<String> problems(ResourceLocation id, Power power, Predicate<ResourceLocation> advancements) {
        return power.unlock().filter(advancements.negate()).map(unlock -> "Power " + id + " is unlocked by advancement " + unlock
                + ", which does not exist; the power can only come from a core, a quest or a command").stream().toList();
    }

    /** The powers a universe file lists that do not exist; {@link UniverseIndex} checks its dimensions. */
    public static List<String> problems(ResourceLocation id, Universe universe, Predicate<ResourceLocation> powers) {
        return universe.powers().stream().filter(powers.negate())
                .map(power -> "Universe " + id + " lists power " + power + ", which does not exist; it is not counted").toList();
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
