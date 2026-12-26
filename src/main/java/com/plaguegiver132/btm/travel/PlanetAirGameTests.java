package com.plaguegiver132.btm.travel;

import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.util.List;
import java.util.function.Consumer;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.universe.Planet;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class PlanetAirGameTests {
    /** Vanilla's 300 air, then 20 ticks to the first hit. */
    private static final int FIRST_HIT = 320;
    private static final ItemLike GEAR = BeyondTheMultiverse.OXYGEN_MASK;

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
    public static void onlyGearAndCreativeBreatheAnywhere(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        Planet ashMoon = ashMoon(helper);
        assertBreathes(helper, player, Planet.DEFAULT, true, "breathable planet");
        assertBreathes(helper, player, ashMoon, false, "no protection");

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GEAR));
        assertBreathes(helper, player, ashMoon, true, "gear in an armour slot");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.TURTLE_HELMET));
        assertBreathes(helper, player, ashMoon, false, "turtle shell");
        player.getInventory().add(new ItemStack(GEAR));
        assertBreathes(helper, player, ashMoon, false, "gear only carried");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(GEAR));
        assertBreathes(helper, player, ashMoon, false, "gear in the hand");

        CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio("wrist", 0, new ItemStack(GEAR));
        assertBreathes(helper, player, ashMoon, true, "gear in a Curios slot");
        CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio("wrist", 0, ItemStack.EMPTY);

        player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 200));
        assertBreathes(helper, player, ashMoon, false, "Water Breathing");
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 200));
        assertBreathes(helper, player, ashMoon, false, "Conduit Power");
        player.removeAllEffects();
        respiration(player);
        assertBreathes(helper, player, ashMoon, false, "Respiration");

        player.setGameMode(GameType.CREATIVE);
        assertBreathes(helper, player, ashMoon, true, "creative");
        player.setGameMode(GameType.SPECTATOR);
        assertBreathes(helper, player, ashMoon, true, "spectator");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void underWaterItIsStillDrowning(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        helper.runAfterDelay(65, () -> {
            helper.setBlock(1, 5, 1, Blocks.WATER); // the block the player's eyes are in
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 1000));
            breathe(player, Planet.DEFAULT, 10);
            int inWater = player.getAirSupply();
            player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 1000));
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.TURTLE_HELMET));
            respiration(player);
            int bubbles = breathe(player, ashMoon(helper), FIRST_HIT);
            helper.setBlock(1, 5, 1, Blocks.AIR);
            helper.assertTrue(inWater == player.getMaxAirSupply(), "Water Breathing without the effect: air " + inWater);
            helper.assertTrue(player.getLastDamageSource() != null && player.getLastDamageSource().is(DamageTypes.DROWN), "hurt by " + player.getLastDamageSource());
            helper.assertTrue(player.getAirSupply() == 0 && player.getHealth() == player.getMaxHealth() - 2, "not the first hit: air " + player.getAirSupply() + ", health " + player.getHealth());
            helper.assertTrue(bubbles == 8, "water bubbles: " + bubbles);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void effectAloneTakesTheAirAnywhere(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        helper.runAfterDelay(65, () -> {
            player.addEffect(effect(1000));
            breathe(player, Planet.DEFAULT, FIRST_HIT);
            helper.assertTrue(player.getHealth() == player.getMaxHealth() - 2 && player.getLastDamageSource().is(PlanetAir.NO_AIR),
                    "health " + player.getHealth() + ", hurt by " + player.getLastDamageSource());

            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GEAR));
            breathe(player, Planet.DEFAULT, 75);
            helper.assertTrue(player.getAirSupply() == player.getMaxAirSupply(), "with gear: air " + player.getAirSupply());
            helper.assertTrue(player.hasEffect(BeyondTheMultiverse.OXYGEN_DEPRIVATION), "gear removed a given effect");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void effectWorksOnMobsThatDrown(GameTestHelper helper) {
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 4, 1);
        LivingEntity gearedPig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 4, 1);
        gearedPig.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GEAR));
        LivingEntity zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 4, 1);
        for (LivingEntity mob : List.of(pig, gearedPig, zombie)) {
            mob.addEffect(effect(1000));
            for (int i = 0; i < FIRST_HIT; i++) mob.baseTick();
        }
        helper.assertTrue(pig.getHealth() == pig.getMaxHealth() - 2 && pig.getLastDamageSource().is(PlanetAir.NO_AIR),
                "pig: health " + pig.getHealth() + ", hurt by " + pig.getLastDamageSource());
        helper.assertTrue(gearedPig.getAirSupply() == gearedPig.getMaxAirSupply(), "pig with gear: air " + gearedPig.getAirSupply());
        helper.assertTrue(zombie.getAirSupply() == zombie.getMaxAirSupply(), "zombie: air " + zombie.getAirSupply());
        List.of(pig, gearedPig, zombie).forEach(LivingEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void planetKeepsItsEffectUntilThePlayerIsSafe(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        Planet ashMoon = ashMoon(helper);
        for (int i = 0; i < 300; i++) {
            breathe(player, ashMoon, 1);
            MobEffectInstance effect = player.getEffect(BeyondTheMultiverse.OXYGEN_DEPRIVATION);
            helper.assertTrue(effect != null && effect.showIcon() && !effect.isVisible() && effect.isAmbient(), "tick " + i + ": " + effect);
        }

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GEAR));
        assertDeprived(helper, player, ashMoon, false, "gear on");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        assertDeprived(helper, player, ashMoon, true, "gear off");
        player.removeEffectsCuredBy(EffectCures.MILK);
        assertDeprived(helper, player, ashMoon, true, "milk");
        player.setGameMode(GameType.CREATIVE);
        assertDeprived(helper, player, ashMoon, false, "creative");
        player.setGameMode(GameType.SURVIVAL);
        assertDeprived(helper, player, ashMoon, true, "survival");
        assertDeprived(helper, player, Planet.DEFAULT, false, "left the planet");

        // Relogging or a server restart, then waking up somewhere with air.
        assertDeprived(helper, player, ashMoon, true, "back on the planet");
        reload(player);
        assertDeprived(helper, player, ashMoon, true, "relogged on the planet");
        reload(player);
        assertDeprived(helper, player, Planet.DEFAULT, false, "relogged off the planet");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void planetNeverRemovesAGivenEffect(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        Planet ashMoon = ashMoon(helper);
        player.addEffect(effect(1000));
        assertDeprived(helper, player, ashMoon, true, "given before arriving");
        assertDeprived(helper, player, Planet.DEFAULT, true, "given before arriving, then left");
        player.removeAllEffects();

        for (int amplifier = 0; amplifier < 2; amplifier++) {
            assertDeprived(helper, player, ashMoon, true, "the planet's own");
            player.addEffect(new MobEffectInstance(BeyondTheMultiverse.OXYGEN_DEPRIVATION, 1000, amplifier));
            breathe(player, ashMoon, 200);
            reload(player);
            assertDeprived(helper, player, Planet.DEFAULT, true, "given on the planet, then left");
            int left = player.getEffect(BeyondTheMultiverse.OXYGEN_DEPRIVATION).getDuration();
            helper.assertTrue(left > 700 && left < 1000, "duration " + left);
            player.removeAllEffects();
        }

        player.addEffect(effect(20));
        breathe(player, ashMoon, 30);
        assertDeprived(helper, player, ashMoon, true, "the given one ran out on the planet");
        assertDeprived(helper, player, Planet.DEFAULT, false, "the given one ran out, then left");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void maskIsCraftedAndWorn(GameTestHelper helper) {
        MockPlayer player = survival(helper);
        ItemStack l = new ItemStack(Items.LEATHER), i = new ItemStack(Items.IRON_INGOT), g = new ItemStack(Items.GLASS), c = new ItemStack(Items.COPPER_INGOT), o = ItemStack.EMPTY;
        CraftingInput grid = CraftingInput.of(3, 3, List.of(l, o, l, i, g, i, c, o, c));
        ItemStack mask = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).orElseThrow().value().assemble(grid, helper.getLevel().registryAccess());
        helper.assertTrue(mask.is(GEAR.asItem()) && mask.getCount() == 1, "crafted " + mask);
        ResourceLocation recipe = BeyondTheMultiverse.OXYGEN_MASK.getId();
        helper.assertTrue(!player.getRecipeBook().contains(recipe), "recipe known already");
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), i);
        helper.assertTrue(player.getRecipeBook().contains(recipe), "an iron ingot does not unlock the recipe");

        helper.assertTrue(mask.getMaxStackSize() == 1 && !mask.isDamageableItem() && !mask.isEnchantable() && mask.getAttributeModifiers().modifiers().isEmpty(), "stacks, breaks, enchants or armours");
        player.creative = false; // would keep the one in the hand
        player.setItemInHand(InteractionHand.MAIN_HAND, mask);
        player.gameMode.useItem(player, helper.getLevel(), mask, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(GEAR.asItem()) && player.getMainHandItem().isEmpty(), "not put on by use");

        LivingEntity stand = helper.spawn(EntityType.ARMOR_STAND, 1, 4, 1);
        BlockPos below = stand.blockPosition().below();
        helper.getLevel().setBlockAndUpdate(below, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP));
        BlockSource dispenser = new BlockSource(helper.getLevel(), below, helper.getLevel().getBlockState(below), (DispenserBlockEntity) helper.getLevel().getBlockEntity(below));
        player.discard(); // or the dispenser dresses the player
        ItemStack left = DispenserBlock.DISPENSER_REGISTRY.get(GEAR.asItem()).dispense(dispenser, new ItemStack(GEAR));
        helper.assertTrue(left.isEmpty() && stand.getItemBySlot(EquipmentSlot.HEAD).is(GEAR.asItem()), "not put on by a dispenser");
        stand.discard();
        helper.getLevel().setBlockAndUpdate(below, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    /** What the enchantment gives, at a level where vanilla would hardly ever use any air. */
    private static void respiration(MockPlayer player) {
        player.getAttribute(Attributes.OXYGEN_BONUS).addTransientModifier(
                new AttributeModifier(ResourceLocation.withDefaultNamespace("enchantment.respiration"), 1000, AttributeModifier.Operation.ADD_VALUE));
    }

    private static MobEffectInstance effect(int ticks) {
        return new MobEffectInstance(BeyondTheMultiverse.OXYGEN_DEPRIVATION, ticks);
    }

    private static void reload(MockPlayer player) {
        CompoundTag saved = player.saveWithoutId(new CompoundTag());
        player.getActiveEffectsMap().clear();
        player.load(saved);
    }

    private static void assertDeprived(GameTestHelper helper, MockPlayer player, Planet planet, boolean deprived, String what) {
        PlanetAir.tick(player, planet);
        helper.assertTrue(player.hasEffect(BeyondTheMultiverse.OXYGEN_DEPRIVATION) == deprived, what + ": " + player.getActiveEffects());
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
     * Ticks the player as if on that planet, whose dimension does not exist here (see TravelGameTests), and returns the
     * water bubbles of the last hit. The mock player has no connection ticking it.
     */
    private static int breathe(MockPlayer player, Planet planet, int ticks) {
        int[] bubbles = {0};
        Consumer<LivingDrownEvent> drown = event -> {
            if (event.getEntity() == player && event.isDrowning()) bubbles[0] = event.getBubbleCount();
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDrownEvent.class, drown);
        try {
            for (int i = 0; i < ticks; i++) {
                PlanetAir.tick(player, planet);
                player.baseTick();
            }
        } finally {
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
