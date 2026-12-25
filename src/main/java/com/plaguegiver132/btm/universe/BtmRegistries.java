package com.plaguegiver132.btm.universe;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.Power;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

public final class BtmRegistries {
    public static final ResourceKey<Registry<Universe>> UNIVERSE = ResourceKey.createRegistryKey(id("universe"));
    public static final ResourceKey<Registry<Planet>> PLANET = ResourceKey.createRegistryKey(id("planet"));
    public static final ResourceKey<Registry<Power>> POWER = ResourceKey.createRegistryKey(id("power"));
    /** Universe-001: gets every dimension no other universe claims. */
    public static final ResourceKey<Universe> BASE = ResourceKey.create(UNIVERSE, id("base"));

    private BtmRegistries() {}

    // Clients get planets because both sides simulate breathing (see PlanetAir): a client that thinks there is air would keep
    // refilling the bubbles. They never get the other two; the server sends display data in a payload instead.
    public static void register(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(UNIVERSE, Universe.CODEC);
        event.dataPackRegistry(PLANET, Planet.CODEC, Planet.CODEC);
        event.dataPackRegistry(POWER, Power.CODEC);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, path);
    }
}
