package com.plaguegiver132.btm.travel;

import static com.plaguegiver132.btm.testutil.TestPlayers.mockPlayer;

import java.util.List;
import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.device.DeviceAccess;
import com.plaguegiver132.btm.network.BtmNetwork;
import com.plaguegiver132.btm.network.DeviceAnimPayload;
import com.plaguegiver132.btm.network.OpenDevicePayload;
import com.plaguegiver132.btm.network.TravelRequestPayload;
import com.plaguegiver132.btm.portal.PortalEntity;
import com.plaguegiver132.btm.portal.PortalPlacer;
import com.plaguegiver132.btm.testutil.TestPlayers.MockPlayer;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.universe.Planet;
import com.plaguegiver132.btm.universe.Universe;
import com.plaguegiver132.btm.universe.UniverseIndex;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.connection.ConnectionType;
import software.bernie.geckolib.animatable.GeoItem;

@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class TravelGameTests {
    private static final ResourceKey<Level> EMBER_PRIME = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("btm", "ember_prime"));
    private static final ResourceKey<Level> ASH_MOON = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("btm", "ash_moon"));
    // From examples/test_pack, which build.gradle copies into the GameTest world's datapacks folder.
    private static final ResourceKey<Universe> FROST = ResourceKey.create(BtmRegistries.UNIVERSE, ResourceLocation.fromNamespaceAndPath("testpack", "frost"));
    private static final ResourceKey<Level> FROST_WORLD = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("testpack", "frost_world"));

    // GameTestServer builds its world from the flat preset and drops datapack dimensions, so btm:ember_prime and
    // btm:ash_moon are parsed but never created here; this checks the loaded data, not Ember's index entries.
    @GameTest(template = "empty")
    public static void builtInUniversesLoad(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        UniverseIndex index = UniverseIndexHolder.get();
        ResourceKey<Universe> ember = ResourceKey.create(BtmRegistries.UNIVERSE, ResourceLocation.fromNamespaceAndPath("btm", "ember"));
        helper.assertTrue(index.universes().size() >= 2 && index.universes().subList(0, 2).equals(List.of(BtmRegistries.BASE, ember)),
                "universes: " + index.universes());
        helper.assertTrue(index.dimensions(BtmRegistries.BASE).equals(List.of(Level.OVERWORLD, Level.NETHER, Level.END)),
                "base dimensions: " + index.dimensions(BtmRegistries.BASE));
        Universe emberData = server.registryAccess().registryOrThrow(BtmRegistries.UNIVERSE).getOrThrow(ember);
        helper.assertTrue(emberData.dimensions().equals(List.of(EMBER_PRIME, ASH_MOON)), "ember: " + emberData);
        helper.assertTrue(server.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).containsKey(ASH_MOON.location()), "btm:ash_moon dimension type missing");

        Planet ashMoon = UniverseIndexHolder.planet(server, ASH_MOON);
        helper.assertTrue(ashMoon.gravity() == 0.4f && !ashMoon.breathable(), "ash moon: " + ashMoon);
        Planet nether = UniverseIndexHolder.planet(server, Level.NETHER);
        helper.assertTrue(nether.lock().equals(Optional.of(ResourceLocation.withDefaultNamespace("nether/root"))), "nether: " + nether);
        helper.succeed();
    }

    // Like Ember's, testpack:frost_world is never created here, so the index must skip it and report it as missing.
    @GameTest(template = "empty")
    public static void thirdPartyPackLoads(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Universe frost = server.registryAccess().registryOrThrow(BtmRegistries.UNIVERSE).get(FROST);
        helper.assertTrue(frost != null && frost.number().equals("616") && frost.name().equals("universe.testpack.frost")
                && frost.dimensions().equals(List.of(FROST_WORLD)), "frost: " + frost);
        Planet frostWorld = server.registryAccess().registryOrThrow(BtmRegistries.PLANET).get(FROST_WORLD.location());
        helper.assertTrue(frostWorld != null && frostWorld.gravity() == 0.8f
                && frostWorld.name().equals(Optional.of("planet.testpack.frost_world")), "frost world: " + frostWorld);

        UniverseIndex index = UniverseIndexHolder.get();
        helper.assertTrue(index.universes().contains(FROST) && index.dimensions(FROST).isEmpty(), "frost in index: " + index.dimensions(FROST));
        helper.assertTrue(index.problems().stream().anyMatch(p -> !p.error() && p.message().contains("Universe testpack:frost lists dimension testpack:frost_world")),
                "problems: " + index.problems());
        helper.succeed();
    }

    // The finder tests only touch x/z 0..2 (radius 1 around 1,1) at relative y 3..8: above the barrier shell the runner
    // builds around the 1x1x1 template, inside the space it clears to air.

    @GameTest(template = "empty")
    public static void landsOnSolidGround(GameTestHelper helper) {
        helper.setBlock(1, 3, 1, Blocks.STONE);
        assertLandsAt(helper, find(helper, 6, 4, 3), 1, 4, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void prefersOpenSkyOverCentreOverhang(GameTestHelper helper) {
        // The centre spot is safe but roofed (the roof sits above the searched feet y); the one beside it sees the sky.
        helper.setBlock(1, 3, 1, Blocks.STONE);
        helper.setBlock(1, 7, 1, Blocks.STONE);
        helper.setBlock(2, 3, 1, Blocks.STONE);
        // Sky light under the new roof updates off-thread, so retry until it has.
        helper.succeedWhen(() -> assertLandsAt(helper, find(helper, 6, 4, 3), 2, 4, 1));
    }

    @GameTest(template = "empty")
    public static void doesNotLandInLavaOrCobweb(GameTestHelper helper) {
        // Stone floor covered by lava, with a cobweb in the first ring column the search tries; only 2,2 is open.
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                helper.setBlock(x, 3, z, Blocks.STONE);
                if (x != 2 || z != 2) helper.setBlock(x, 4, z, x == 0 && z == 0 ? Blocks.COBWEB : Blocks.LAVA);
            }
        }
        assertLandsAt(helper, find(helper, 6, 4, 3), 2, 4, 2);
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                helper.setBlock(x, 4, z, Blocks.AIR);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void buildsPlatformWhenNothingIsSafe(GameTestHelper helper) {
        // Magma is not safe ground, and it sits in the space the platform must clear.
        helper.setBlock(1, 6, 1, Blocks.MAGMA_BLOCK);
        Vec3 spot = find(helper, 7, 5, 4);
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                helper.assertBlockPresent(Blocks.OBSIDIAN, x, 4, z);
            }
        }
        helper.assertBlockPresent(Blocks.AIR, 1, 6, 1);
        assertLandsAt(helper, spot, 1, 5, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void travelChecksLocksAndCombat(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        // A new player has not unlocked the Nether or the End. Other universes may show (Ember's dimensions exist in a dev client).
        List<TravelService.VisibleUniverse> visible = TravelService.visibleFor(player);
        helper.assertTrue(visible.stream().anyMatch(u -> u.id().equals(BtmRegistries.BASE)
                && u.planets().stream().map(TravelService.VisiblePlanet::dimension).toList().equals(List.of(Level.OVERWORLD))),
                "visible: " + visible);
        helper.assertTrue(visible.stream().flatMap(u -> u.planets().stream()).map(TravelService.VisiblePlanet::dimension)
                .noneMatch(d -> d.equals(Level.NETHER) || d.equals(Level.END)), "visible: " + visible);

        ResourceLocation base = BtmRegistries.BASE.location();
        assertMessage(helper, TravelService.travel(player, base, Level.NETHER), false, "message.btm.locked");
        assertMessage(helper, TravelService.travel(player, ResourceLocation.fromNamespaceAndPath("btm", "ember"), Level.OVERWORLD),
                false, "message.btm.unknown_destination");
        player.setLastHurtMob(helper.spawnWithNoFreeWill(EntityType.PIG, 1, 3, 1));
        assertMessage(helper, TravelService.travel(player, base, Level.OVERWORLD), false, "message.btm.in_combat");
        player.setLastHurtMob(null);
        player.fallDistance = 10;
        assertMessage(helper, TravelService.travel(player, base, Level.OVERWORLD), true, "message.btm.arrived");
        helper.assertTrue(player.fallDistance == 0, "fall distance not reset: " + player.fallDistance);
        helper.assertTrue(LandingFinder.safe(helper.getLevel(), player.blockPosition()), "not on a safe spot: " + player.blockPosition());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deviceRequestNeedsDevice(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        OpenDevicePayload payload = new OpenDevicePayload(TravelService.visibleFor(player));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        OpenDevicePayload.STREAM_CODEC.encode(buf, payload);
        OpenDevicePayload decoded = OpenDevicePayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(!payload.universes().isEmpty() && decoded.equals(payload), "round trip: " + payload + " -> " + decoded);

        Item device = BeyondTheMultiverse.PORTAL_DEVICE.get();
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(BeyondTheMultiverse.PORTAL_DEVICE.getId()).isPresent(), "portal_device recipe not loaded");
        helper.assertTrue(helper.getLevel().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("btm", "recipes/tools/portal_device")) != null,
                "portal_device recipe advancement not loaded");
        TravelRequestPayload home = new TravelRequestPayload(BtmRegistries.BASE.location(), Level.OVERWORLD);
        Vec3 away = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        player.teleportTo(away.x, away.y, away.z);
        BtmNetwork.handleTravelRequest(player, home);
        helper.assertTrue(portalsNear(helper, player).isEmpty() && !player.getCooldowns().isOnCooldown(device), "opened a portal without a device");
        helper.succeed();
    }

    // No floor in front of the player, so the portal opens where the player stands.
    @GameTest(template = "empty")
    public static void travelRequestOpensPortalAndStartsCooldown(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        player.teleportTo(start.x, start.y, start.z);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BeyondTheMultiverse.PORTAL_DEVICE.get()));
        TravelRequestPayload home = new TravelRequestPayload(BtmRegistries.BASE.location(), Level.OVERWORLD);
        forceLoad(helper, player);

        BtmNetwork.handleTravelRequest(player, home);
        helper.assertTrue(portalsNear(helper, player).size() == 1, "portals: " + portalsNear(helper, player));
        helper.assertTrue(player.getCooldowns().isOnCooldown(BeyondTheMultiverse.PORTAL_DEVICE.get()), "no cooldown after opening a portal");
        assertLastMessage(helper, player, "message.btm.portal_opened");

        BtmNetwork.handleTravelRequest(player, home);
        helper.assertTrue(portalsNear(helper, player).size() == 1, "opened a second portal while recharging");
        assertLastMessage(helper, player, "message.btm.cooldown");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void openDeviceNeedsDeviceAndNoFight(GameTestHelper helper) {
        MockPlayer player = mockPlayer(helper);
        player.setLastHurtMob(helper.spawnWithNoFreeWill(EntityType.PIG, 1, 3, 1));
        BtmNetwork.openDevice(player);
        helper.assertTrue(player.messages.isEmpty(), "answered without a device: " + player.messages);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BeyondTheMultiverse.PORTAL_DEVICE.get()));
        BtmNetwork.openDevice(player);
        assertLastMessage(helper, player, "message.btm.in_combat");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void placerFallsBackWhenBlocked(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        player.teleportTo(start.x, start.y, start.z);
        player.setYRot(0); // facing +z
        for (int x = 0; x <= 2; x++) {
            for (int z = 1; z <= 5; z++) {
                helper.setBlock(x, 3, z, Blocks.STONE);
            }
        }
        Vec3 open = PortalPlacer.place(player);
        helper.assertTrue(open.distanceToSqr(helper.absoluteVec(new Vec3(1.5, 4, 4.5))) < 1e-6, "open floor: " + helper.relativeVec(open));

        for (int x = 0; x <= 2; x++) helper.setBlock(x, 4, 2, Blocks.STONE);
        Vec3 blocked = PortalPlacer.place(player);
        helper.assertTrue(blocked.equals(player.position()), "wall 1 block ahead: " + helper.relativeVec(blocked));
        helper.succeed();
    }

    // Nothing to stand on in front of A, so each portal below opens where A stands.
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void portalSendsEachPlayerOnce(GameTestHelper helper) {
        MockPlayer a = mockPlayer(helper), b = mockPlayer(helper), c = mockPlayer(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        a.teleportTo(start.x, start.y, start.z);
        PortalEntity portal = PortalEntity.open(a, Level.OVERWORLD);
        forceLoad(helper, portal);
        Vec3 inside = portal.position();
        b.teleportTo(inside.x, inside.y, inside.z);
        // tickCount N means the portal's tick N has run.
        helper.onEachTick(() -> {
            int age = portal.tickCount;
            if (portal.isRemoved()) {
                helper.assertTrue(age == PortalEntity.REMOVE_AT, "removed at " + age);
                helper.succeed();
            } else if (age == PortalEntity.OPEN_TICKS - 1) {
                helper.assertTrue(b.position().equals(inside), "B travelled before the portal opened");
            } else if (age == PortalEntity.OPEN_TICKS) {
                helper.assertTrue(b.position().equals(overworldLanding(helper)) && portal.hasTravelled(b.getUUID()), "B did not travel: " + b.position());
                assertLastMessage(helper, b, "message.btm.arrived");
                b.teleportTo(inside.x, inside.y, inside.z);
            } else if (age == PortalEntity.CLOSE_AT - 1) {
                helper.assertTrue(b.position().equals(inside), "B travelled twice");
                c.teleportTo(inside.x, inside.y, inside.z);
            } else if (age == 205) {
                helper.assertTrue(c.position().equals(inside), "C travelled through a closing portal");
            } else if (age > PortalEntity.REMOVE_AT) {
                helper.fail("portal not removed at " + age);
            }
        });
    }

    @GameTest(template = "empty")
    public static void portalStillWorksAfterOwnerLeaves(GameTestHelper helper) {
        MockPlayer a = mockPlayer(helper), b = mockPlayer(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        a.teleportTo(start.x, start.y, start.z);
        PortalEntity portal = PortalEntity.open(a, Level.OVERWORLD);
        forceLoad(helper, portal);
        a.kill();
        Vec3 inside = portal.position();
        helper.onEachTick(() -> {
            if (portal.tickCount == PortalEntity.OPEN_TICKS + 5) {
                b.teleportTo(inside.x, inside.y, inside.z);
            } else if (portal.tickCount == PortalEntity.OPEN_TICKS + 6) {
                helper.assertTrue(b.position().equals(overworldLanding(helper)), "B did not travel: " + b.position());
                helper.assertTrue(!portal.hasTravelled(a.getUUID()), "sent the dead owner");
                helper.succeed();
            }
        });
    }

    // Curios is on the dev runtime, so this also covers an empty Wrist slot.
    @GameTest(template = "empty")
    public static void deviceFoundInEitherHand(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        helper.assertTrue(DeviceAccess.find(player).isEmpty(), "found a device in empty hands");

        ItemStack device = new ItemStack(BeyondTheMultiverse.PORTAL_DEVICE.get());
        player.setItemInHand(InteractionHand.OFF_HAND, device);
        helper.assertTrue(DeviceAccess.find(player).orElse(ItemStack.EMPTY) == device, "off hand device not found");
        HumanoidArm offArm = DeviceAccess.arm(player);
        helper.assertTrue(offArm == player.getMainArm().getOpposite(), "off hand arm: " + offArm);

        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, device);
        helper.assertTrue(DeviceAccess.find(player).orElse(ItemStack.EMPTY) == device, "main hand device not found");
        HumanoidArm mainArm = DeviceAccess.arm(player);
        helper.assertTrue(mainArm == player.getMainArm(), "main hand arm: " + mainArm);
        helper.succeed();
    }

    // Only A's own copy is checked: mock players never ack chunk batches, so they never track each other. The trackers half is
    // NeoForge's sendToPlayersTrackingEntityAndSelf.
    @GameTest(template = "empty")
    public static void openDeviceBroadcastsRaise(GameTestHelper helper) {
        DeviceAnimPayload sample = new DeviceAnimPayload(42, true, HumanoidArm.LEFT);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        DeviceAnimPayload.STREAM_CODEC.encode(buf, sample);
        DeviceAnimPayload decoded = DeviceAnimPayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(decoded.equals(sample), "round trip: " + sample + " -> " + decoded);

        MockPlayer a = mockPlayer(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        a.teleportTo(start.x, start.y, start.z);
        ItemStack device = new ItemStack(BeyondTheMultiverse.PORTAL_DEVICE.get());
        a.setItemInHand(InteractionHand.OFF_HAND, device);
        HumanoidArm arm = a.getMainArm().getOpposite();
        BtmNetwork.openDevice(a);
        DeviceAnimPayload raised = new DeviceAnimPayload(a.getId(), true, arm);
        helper.assertTrue(deviceAnims(a).equals(List.of(raised)), "raise: " + deviceAnims(a));
        helper.assertTrue(GeoItem.getId(device) != Long.MAX_VALUE, "device has no GeckoLib id for its animations");

        forceLoad(helper, a);
        BtmNetwork.handleTravelRequest(a, new TravelRequestPayload(BtmRegistries.BASE.location(), Level.OVERWORLD));
        helper.assertTrue(portalsNear(helper, a).size() == 1, "portals: " + portalsNear(helper, a));
        helper.assertTrue(deviceAnims(a).equals(List.of(raised, new DeviceAnimPayload(a.getId(), false, arm))), "lower: " + deviceAnims(a));
        helper.succeed();
    }
    // A device that left the hand during the raise must not leave the arm up; spectators can't open or travel.
    @GameTest(template = "empty")
    public static void travelRequestLowersWithoutDeviceAndSpectatorsAreRefused(GameTestHelper helper) {
        MockPlayer a = mockPlayer(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 4, 1.5));
        a.teleportTo(start.x, start.y, start.z);
        forceLoad(helper, a);
        TravelRequestPayload home = new TravelRequestPayload(BtmRegistries.BASE.location(), Level.OVERWORLD);
        BtmNetwork.handleTravelRequest(a, home);
        helper.assertTrue(deviceAnims(a).size() == 1 && !deviceAnims(a).getFirst().raised(), "no lower without a device: " + deviceAnims(a));

        a.spectator = true;
        a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BeyondTheMultiverse.PORTAL_DEVICE.get()));
        BtmNetwork.openDevice(a);
        helper.assertTrue(deviceAnims(a).size() == 1, "spectator raised the device: " + deviceAnims(a));
        BtmNetwork.handleTravelRequest(a, home);
        helper.assertTrue(portalsNear(helper, a).isEmpty(), "spectator opened a portal");
        helper.succeed();
    }

    /** Someone who comes into view later still sees a raised device, and nothing extra for a lowered one. */
    @GameTest(template = "empty")
    public static void lateViewerSeesRaisedDevice(GameTestHelper helper) {
        MockPlayer a = mockPlayer(helper), b = mockPlayer(helper);
        a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BeyondTheMultiverse.PORTAL_DEVICE.get()));
        BtmNetwork.broadcastDevice(a, true);
        b.channel.flushOutbound();
        b.channel.outboundMessages().clear();
        EventHooks.onStartEntityTracking(a, b);
        helper.assertTrue(deviceAnims(b).equals(List.of(new DeviceAnimPayload(a.getId(), true, DeviceAccess.arm(a)))), "raised: " + deviceAnims(b));
        BtmNetwork.broadcastDevice(a, false);
        b.channel.flushOutbound();
        b.channel.outboundMessages().clear();
        EventHooks.onStartEntityTracking(a, b);
        helper.assertTrue(deviceAnims(b).isEmpty(), "lowered: " + deviceAnims(b));
        helper.succeed();
    }

    private static List<DeviceAnimPayload> deviceAnims(MockPlayer player) {
        player.channel.flushOutbound(); // the server writes without flushing during its tick
        return player.channel.outboundMessages().stream()
                .filter(m -> m instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof DeviceAnimPayload)
                .map(m -> (DeviceAnimPayload) ((ClientboundCustomPayloadPacket) m).payload()).toList();
    }

    // The "empty" template is one block, so the runner force-loads only that chunk; a portal placed over a chunk border is
    // never found or entity-ticked. Forcing the 3x3 around the entity also covers a portal placed a few blocks ahead of a player.
    // The runner unforces every forced chunk when the batch ends.
    private static void forceLoad(GameTestHelper helper, Entity entity) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.getLevel().setChunkForced(entity.chunkPosition().x + dx, entity.chunkPosition().z + dz, true);
            }
        }
    }

    private static List<PortalEntity> portalsNear(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(PortalEntity.class, player.getBoundingBox().inflate(4));
    }

    private static Vec3 overworldLanding(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        return LandingFinder.find(server.overworld(), UniverseIndexHolder.planet(server, Level.OVERWORLD), server);
    }

    private static void assertLastMessage(GameTestHelper helper, MockPlayer player, String key) {
        Component last = player.messages.isEmpty() ? null : player.messages.getLast();
        helper.assertTrue(last != null && last.getContents() instanceof TranslatableContents t && t.getKey().equals(key),
                "expected " + key + ", got " + player.messages);
    }

    /** Runs the finder over the test area: feet y from {@code topY} down to {@code bottomY}, fallback platform top at {@code platformY}. */
    private static Vec3 find(GameTestHelper helper, int topY, int bottomY, int platformY) {
        BlockPos origin = helper.absolutePos(new BlockPos(1, 0, 1));
        return LandingFinder.find(helper.getLevel(), origin.getX(), origin.getZ(), 1,
                origin.getY() + topY, origin.getY() + bottomY, origin.getY() + platformY);
    }

    private static void assertLandsAt(GameTestHelper helper, Vec3 spot, int x, int y, int z) {
        Vec3 expected = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, y, z)));
        helper.assertTrue(spot.equals(expected), "landed at " + helper.relativeVec(spot) + ", expected " + helper.relativeVec(expected));
    }

    private static void assertMessage(GameTestHelper helper, TravelService.Result result, boolean success, String key) {
        helper.assertTrue(result.success() == success && result.message().getContents() instanceof TranslatableContents t && t.getKey().equals(key),
                "expected " + key + ", got " + result);
    }
}
