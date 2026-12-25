package com.plaguegiver132.btm.universe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;

class PlanetCodecTest {
    private static DataResult<Planet> decode(String json) {
        return Planet.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    @Test
    void emptyFileGetsDefaults() {
        assertEquals(new Planet(Optional.empty(), Optional.empty(), 1.0f, true, Optional.empty(), Optional.empty(), Optional.empty()), decode("{}").getOrThrow());
    }

    @Test
    void hologramIsOptional() {
        assertEquals(Optional.of(ResourceLocation.parse("mypack:textures/hologram/x.png")),
                decode("{\"hologram\":\"mypack:textures/hologram/x.png\"}").getOrThrow().hologram());
        assertEquals(Optional.empty(), decode("{}").getOrThrow().hologram());
    }

    @Test
    void gravityMustBePositive() {
        for (String json : new String[] {"{\"gravity\": 0}", "{\"gravity\": -1}"}) {
            DataResult<Planet> result = decode(json);
            assertTrue(result.error().isPresent(), json + " decoded to " + result);
            assertTrue(result.error().get().message().contains("gravity must be greater than 0"), result.error().get().message());
        }
    }
}
