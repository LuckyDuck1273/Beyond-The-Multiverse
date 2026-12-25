package com.plaguegiver132.btm.travel;

import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.util.function.Consumer;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.universe.Planet;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DataPackRegistriesHooks;
import top.theillusivec4.curios.api.CuriosApi;

@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class PlanetAirGameTests {
    /** Vanilla's 300 air, then 20 ticks to the first hit. */
    private static final int FIRST_HIT = 320;

    @GameTest(template = "empty")
    public static void airlessPlanetDrainsAirThenHurts(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        // ServerPlayer ignores damage for its first 60 ticks (spawn protection), so breathe after that.
        helper.runAfterDelay(65, () -> {
            breathe(player, ashMoon(helper), FIRST_HIT - 1);
            helper.assertTrue(player.getAirSupply() == -19 && player.getHealth() == player.getMaxHealth(),
                    "before the first hit: air " + player.getAirSupply() + ", health " + player.getHealth());
            int bubbles = breathe(player, ashMoon(helper), 1);
            helper.assertTrue(player.getAirSupply() == 0 && player.getHealth() == player.getMaxHealth() - 2,
                    "after the first hit: air " + player.getAirSupply() + ", health " + player.getHealth());
            helper.assertTrue(player.getLastDamageSource() != null && player.getLastDamageSource().is(PlanetAir.NO_AIR), "hurt by " + player.getLastDamageSource());
            helper.assertTrue(bubbles == 0, "water bubbles: " + bubbles);

            breathe(player, Planet.DEFAULT, 75);
            helper.assertTrue(player.getAirSupply() == player.getMaxAirSupply(), "not refilled in air: " + player.getAirSupply());
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void gearEffectsAndCreativeBreatheAnywhere(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        Planet ashMoon = ashMoon(helper);
        assertBreathes(helper, player, Planet.DEFAULT, true, "breathable planet");
        assertBreathes(helper, player, ashMoon, false, "no protection");

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.TURTLE_HELMET));
        assertBreathes(helper, player, ashMoon, true, "gear in an armour slot");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        assertBreathes(helper, player, ashMoon, false, "untagged armour");
        player.getInventory().add(new ItemStack(Items.TURTLE_HELMET));
        assertBreathes(helper, player, ashMoon, false, "gear only carried");

        CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio("wrist", 0, new ItemStack(Items.TURTLE_HELMET));
        assertBreathes(helper, player, ashMoon, true, "gear in a Curios slot");
        CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio("wrist", 0, ItemStack.EMPTY);

        player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 200));
        assertBreathes(helper, player, ashMoon, true, "Water Breathing");
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 200));
        assertBreathes(helper, player, ashMoon, true, "Conduit Power");
        player.removeAllEffects();

        player.setGameMode(GameType.CREATIVE);
        assertBreathes(helper, player, ashMoon, true, "creative");
        player.setGameMode(GameType.SPECTATOR);
        assertBreathes(helper, player, ashMoon, true, "spectator");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void underWaterStaysVanillaOnAnAirlessPlanet(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        helper.runAfterDelay(65, () -> {
            helper.setBlock(1, 5, 1, Blocks.WATER); // the block the player's eyes are in
            int bubbles = breathe(player, ashMoon(helper), FIRST_HIT);
            helper.setBlock(1, 5, 1, Blocks.AIR);
            helper.assertTrue(player.getLastDamageSource() != null && player.getLastDamageSource().is(DamageTypes.DROWN), "hurt by " + player.getLastDamageSource());
            helper.assertTrue(bubbles == 8, "water bubbles: " + bubbles);
            helper.succeed();
        });
    }

    // Without the planets a client would refill the bubbles the server drains, and they would flicker.
    @GameTest(template = "empty")
    public static void planetsAreSyncedToClients(GameTestHelper helper) {
        helper.assertTrue(DataPackRegistriesHooks.getSyncedCustomRegistries().contains(BtmRegistries.PLANET), "btm:planet is not synced");
        helper.succeed();
    }

    private static MockPlayer survival(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 spot = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        player.teleportTo(spot.x, spot.y, spot.z);
        return player;
    }

    private static Planet ashMoon(GameTestHelper helper) {
        return UniverseIndexHolder.planet(helper.getLevel().getServer(),
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("btm", "ash_moon")));
    }

    /**
     * Runs the player's base tick as if on that planet, whose dimension does not exist here (see TravelGameTests), and
     * returns the water bubbles of the last hit. The mock player has no connection ticking it.
     */
    private static int breathe(MockPlayer player, Planet planet, int ticks) {
        int[] bubbles = {0};
        Consumer<LivingBreatheEvent> breathe = event -> {
            if (event.getEntity() == player) PlanetAir.breathe(event, player, planet);
        };
        Consumer<LivingDrownEvent> drown = event -> {
            if (event.getEntity() != player) return;
            PlanetAir.drown(event, player, planet);
            if (event.isDrowning()) bubbles[0] = event.getBubbleCount();
        };
        NeoForge.EVENT_BUS.addListener(LivingBreatheEvent.class, breathe);
        NeoForge.EVENT_BUS.addListener(LivingDrownEvent.class, drown);
        try {
            for (int i = 0; i < ticks; i++) player.baseTick();
        } finally {
            NeoForge.EVENT_BUS.unregister(breathe);
            NeoForge.EVENT_BUS.unregister(drown);
        }
        return bubbles[0];
    }

    /** Checks both the air after ten ticks and the arrival warning. */
    private static void assertBreathes(GameTestHelper helper, MockPlayer player, Planet planet, boolean breathes, String what) {
        player.setAirSupply(player.getMaxAirSupply());
        breathe(player, planet, 10);
        helper.assertTrue(player.getAirSupply() == player.getMaxAirSupply() - (breathes ? 0 : 10), what + ": air " + player.getAirSupply());
        player.messages.clear();
        PlanetAir.warn(player, planet);
        boolean warned = player.messages.stream().anyMatch(m -> m.getContents() instanceof TranslatableContents t && t.getKey().equals("message.btm.no_air"));
        helper.assertTrue(warned != breathes, what + ": messages " + player.messages);
    }
}
