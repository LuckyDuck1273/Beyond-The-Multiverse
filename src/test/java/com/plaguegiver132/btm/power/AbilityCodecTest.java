package com.plaguegiver132.btm.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.plaguegiver132.btm.power.ability.DamageResistanceAbility;
import com.plaguegiver132.btm.power.ability.EnergyBlastAbility;
import com.plaguegiver132.btm.power.ability.FireballAbility;
import com.plaguegiver132.btm.power.ability.FlightAbility;
import com.plaguegiver132.btm.power.ability.HealAbility;
import com.plaguegiver132.btm.power.ability.LeapAbility;
import com.plaguegiver132.btm.power.ability.NightVisionAbility;
import com.plaguegiver132.btm.power.ability.ShieldAbility;
import com.plaguegiver132.btm.power.ability.ShortTeleportAbility;
import com.plaguegiver132.btm.power.ability.SpeedAbility;
import com.plaguegiver132.btm.power.ability.StrengthAbility;

class AbilityCodecTest {
    private static <A> DataResult<A> decode(MapCodec<A> codec, String json) {
        return codec.codec().parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    @Test
    void emptySettingsGetSpecDefaults() {
        assertEquals(new FlightAbility(1.0f), decode(FlightAbility.CODEC, "{}").getOrThrow());
        assertEquals(new StrengthAbility(4.0f), decode(StrengthAbility.CODEC, "{}").getOrThrow());
        assertEquals(new SpeedAbility(0.3f), decode(SpeedAbility.CODEC, "{}").getOrThrow());
        assertEquals(new DamageResistanceAbility(0.2f), decode(DamageResistanceAbility.CODEC, "{}").getOrThrow());
        assertEquals(new NightVisionAbility(), decode(NightVisionAbility.CODEC, "{}").getOrThrow());
        assertEquals(new LeapAbility(1.2f, 40, 10), decode(LeapAbility.CODEC, "{}").getOrThrow());
        assertEquals(new EnergyBlastAbility(6.0f, 1.5f, 32, 40, 0x3FA9FF), decode(EnergyBlastAbility.CODEC, "{}").getOrThrow());
        assertEquals(new ShortTeleportAbility(8, 60), decode(ShortTeleportAbility.CODEC, "{}").getOrThrow());
        assertEquals(new HealAbility(6f, 0, 0f, 200, 0x5BE07A), decode(HealAbility.CODEC, "{}").getOrThrow());
        assertEquals(new ShieldAbility(4, 200, 0f, 300, 0x7FC8FF), decode(ShieldAbility.CODEC, "{}").getOrThrow());
    }

    @Test
    void defaultsAreEncoded() {
        JsonObject fireball = FireballAbility.CODEC.codec().encodeStart(JsonOps.INSTANCE, new FireballAbility(6f, 2.5f, 4, 1.3f, 48, 40)).getOrThrow().getAsJsonObject();
        assertEquals(Set.of("damage", "radius", "burn", "speed", "range", "cooldown"), fireball.keySet());
        assertEquals(40, fireball.get("cooldown").getAsInt());
        assertEquals(6.0f, fireball.get("damage").getAsFloat());

        JsonObject blast = EnergyBlastAbility.CODEC.codec().encodeStart(JsonOps.INSTANCE, new EnergyBlastAbility(6f, 1.5f, 32, 40, 0x3FA9FF)).getOrThrow().getAsJsonObject();
        assertEquals("#3FA9FF", blast.get("color").getAsString());

        assertRoundTrips(FlightAbility.CODEC, new FlightAbility(1.0f));
        assertRoundTrips(StrengthAbility.CODEC, new StrengthAbility(4.0f));
        assertRoundTrips(SpeedAbility.CODEC, new SpeedAbility(0.3f));
        assertRoundTrips(DamageResistanceAbility.CODEC, new DamageResistanceAbility(0.2f));
        assertRoundTrips(NightVisionAbility.CODEC, new NightVisionAbility());
        assertRoundTrips(LeapAbility.CODEC, new LeapAbility(1.2f, 40, 10));
        assertRoundTrips(EnergyBlastAbility.CODEC, new EnergyBlastAbility(6.0f, 1.5f, 32, 40, 0x3FA9FF));
        assertRoundTrips(ShortTeleportAbility.CODEC, new ShortTeleportAbility(8, 60));
        assertEquals(Set.of("amount", "duration", "radius", "cooldown", "color"), HealAbility.CODEC.codec()
                .encodeStart(JsonOps.INSTANCE, new HealAbility(6f, 0, 0f, 200, 0x5BE07A)).getOrThrow().getAsJsonObject().keySet());
        assertEquals(Set.of("hearts", "duration", "radius", "cooldown", "color"), ShieldAbility.CODEC.codec()
                .encodeStart(JsonOps.INSTANCE, new ShieldAbility(4, 200, 0f, 300, 0x7FC8FF)).getOrThrow().getAsJsonObject().keySet());
    }

    private static <A> void assertRoundTrips(MapCodec<A> codec, A value) {
        JsonElement json = codec.codec().encodeStart(JsonOps.INSTANCE, value).getOrThrow();
        assertEquals(value, codec.codec().parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    @Test
    void energyBlastSettingsDecode() {
        EnergyBlastAbility blast = decode(EnergyBlastAbility.CODEC, "{\"damage\":6,\"cooldown\":40,\"color\":\"#FF7A1A\"}").getOrThrow();
        assertEquals(6.0f, blast.damage());
        assertEquals(40, blast.cooldown());
        assertEquals(0xFF7A1A, blast.color());
    }

    @Test
    void outOfRangeNamesTheSetting() {
        DataResult<DamageResistanceAbility> result = decode(DamageResistanceAbility.CODEC, "{\"amount\":0.9}");
        assertTrue(result.error().isPresent(), "decoded to " + result);
        assertTrue(result.error().get().message().contains("amount"), result.error().get().message());
    }

    @Test
    void healAndShieldRanges() {
        for (String json : new String[] {"{\"amount\":0.4}", "{\"amount\":101}", "{\"duration\":1201}", "{\"radius\":17}", "{\"cooldown\":6001}"})
            assertRangeError(HealAbility.CODEC, json);
        for (String json : new String[] {"{\"hearts\":1}", "{\"hearts\":41}", "{\"duration\":0}", "{\"duration\":6001}", "{\"radius\":-1}"})
            assertRangeError(ShieldAbility.CODEC, json);
    }

    private static void assertRangeError(MapCodec<?> codec, String json) {
        String setting = JsonParser.parseString(json).getAsJsonObject().keySet().iterator().next();
        assertTrue(decode(codec, json).error().map(e -> e.message().contains(setting + " must be between")).orElse(false), json);
    }

    @Test
    void badColorFails() {
        assertTrue(decode(EnergyBlastAbility.CODEC, "{\"color\":\"orange\"}").error().isPresent());
    }

    @Test
    void zeroTeleportDistanceFails() {
        assertTrue(decode(ShortTeleportAbility.CODEC, "{\"distance\":0}").error().isPresent());
    }
}
