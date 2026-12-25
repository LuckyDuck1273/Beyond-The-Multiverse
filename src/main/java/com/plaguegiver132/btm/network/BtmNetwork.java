package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.Config;
import com.plaguegiver132.btm.client.AssetCheck;
import com.plaguegiver132.btm.client.DeviceAnimations;
import com.plaguegiver132.btm.client.power.ClientPowers;
import com.plaguegiver132.btm.client.vfx.BeamRenderer;
import com.plaguegiver132.btm.client.vfx.ScreenEffects;
import com.plaguegiver132.btm.client.vfx.ThreatOutline;
import com.plaguegiver132.btm.device.DeviceAccess;
import com.plaguegiver132.btm.portal.PortalEntity;
import com.plaguegiver132.btm.power.ActiveAbilities;
import com.plaguegiver132.btm.power.PowerAttachments;
import com.plaguegiver132.btm.power.PowerService;
import com.plaguegiver132.btm.power.SkillService;
import com.plaguegiver132.btm.travel.TravelService;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class BtmNetwork {
    private BtmNetwork() {}

    // Handlers run on the main thread: that is the 1.21.1 registrar default.
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("8")
                // Lambdas, not method references, so DeviceAnimations only loads when a client runs them; a dedicated server never does.
                .playToClient(OpenDevicePayload.TYPE, OpenDevicePayload.STREAM_CODEC, (payload, context) -> DeviceAnimations.onOpenDevice(payload))
                .playToClient(PowerSyncPayload.TYPE, PowerSyncPayload.STREAM_CODEC, (payload, context) -> ClientPowers.onSync(payload))
                .playToClient(DeviceAnimPayload.TYPE, DeviceAnimPayload.STREAM_CODEC, (payload, context) -> DeviceAnimations.handle(payload))
                .playToClient(BeamPayload.TYPE, BeamPayload.STREAM_CODEC, (payload, context) -> BeamRenderer.handle(payload))
                .playToClient(ScreenEffectPayload.TYPE, ScreenEffectPayload.STREAM_CODEC, (payload, context) -> ScreenEffects.handle(payload))
                .playToClient(ThreatsPayload.TYPE, ThreatsPayload.STREAM_CODEC, (payload, context) -> ThreatOutline.handle(payload))
                .playToClient(PowerCooldownPayload.TYPE, PowerCooldownPayload.STREAM_CODEC, (payload, context) -> ClientPowers.onCooldown(payload))
                .playToClient(CheckAssetsPayload.TYPE, CheckAssetsPayload.STREAM_CODEC, (payload, context) -> AssetCheck.handle(payload))
                .playToServer(UsePowerPayload.TYPE, UsePowerPayload.STREAM_CODEC,
                        (payload, context) -> ActiveAbilities.use((ServerPlayer) context.player(), payload.slot()))
                .playToServer(SwitchPowerPayload.TYPE, SwitchPowerPayload.STREAM_CODEC,
                        (payload, context) -> switchPower((ServerPlayer) context.player(), payload))
                .playToServer(EquipPowerPayload.TYPE, EquipPowerPayload.STREAM_CODEC,
                        (payload, context) -> equipPower((ServerPlayer) context.player(), payload))
                .playToServer(TravelRequestPayload.TYPE, TravelRequestPayload.STREAM_CODEC,
                        (payload, context) -> handleTravelRequest((ServerPlayer) context.player(), payload))
                .playToServer(OpenDeviceRequestPayload.TYPE, OpenDeviceRequestPayload.STREAM_CODEC,
                        (payload, context) -> openDevice((ServerPlayer) context.player()))
                .playToServer(DeviceClosedPayload.TYPE, DeviceClosedPayload.STREAM_CODEC,
                        (payload, context) -> broadcastDevice((ServerPlayer) context.player(), false))
                .playToServer(BuySkillPayload.TYPE, BuySkillPayload.STREAM_CODEC,
                        (payload, context) -> buySkill((ServerPlayer) context.player(), payload))
                .playToServer(ResetSkillTreePayload.TYPE, ResetSkillTreePayload.STREAM_CODEC,
                        (payload, context) -> resetSkillTree((ServerPlayer) context.player(), payload));
    }

    public static void equipPower(ServerPlayer player, EquipPowerPayload payload) {
        if (!player.isAlive() || player.isSpectator()) return;
        Component refusal = PowerService.equip(player, payload.slot(), payload.power().map(id -> ResourceKey.create(BtmRegistries.POWER, id)));
        if (refusal != null) player.displayClientMessage(refusal, true);
    }

    public static void buySkill(ServerPlayer player, BuySkillPayload payload) {
        if (!player.isAlive() || player.isSpectator()) return;
        Component refusal = SkillService.buy(player, payload.power(), payload.node());
        if (refusal != null) player.displayClientMessage(refusal, true);
    }

    public static void resetSkillTree(ServerPlayer player, ResetSkillTreePayload payload) {
        if (!player.isAlive() || player.isSpectator()) return;
        Component refusal = SkillService.reset(player, payload.power(), false);
        if (refusal != null) player.displayClientMessage(refusal, true);
    }

    public static void switchPower(ServerPlayer player, SwitchPowerPayload payload) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (payload.set()) PowerService.switchSet(player);
        else PowerService.switchPower(player);
    }

    /** Right-click with the device, or the open key: opens the device screen if the player has the device and is not in a fight. */
    public static void openDevice(ServerPlayer player) {
        if (player.isSpectator() || DeviceAccess.find(player).isEmpty()) return;
        if (TravelService.inCombat(player)) {
            player.displayClientMessage(Component.translatable("message.btm.in_combat"), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, new OpenDevicePayload(TravelService.visibleFor(player)));
        broadcastDevice(player, true);
    }

    /** Shows {@code player}'s arm and device raised or lowered, to them and to everyone watching them. */
    public static void broadcastDevice(ServerPlayer player, boolean raised) {
        player.setData(PowerAttachments.DEVICE_RAISED, raised);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new DeviceAnimPayload(player.getId(), raised, DeviceAccess.arm(player)));
        DeviceAccess.find(player).ifPresent(stack -> BeyondTheMultiverse.PORTAL_DEVICE.get().animate(player, stack, raised));
    }

    /** A player who comes into view with the device already up: tells the one who now sees them. */
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer seen && seen.getData(PowerAttachments.DEVICE_RAISED))
            PacketDistributor.sendToPlayer((ServerPlayer) event.getEntity(), new DeviceAnimPayload(seen.getId(), true, DeviceAccess.arm(seen)));
    }

    public static void handleTravelRequest(ServerPlayer player, TravelRequestPayload payload) {
        Item device = BeyondTheMultiverse.PORTAL_DEVICE.get();
        // The client closed its screen to send this, so the arm comes down whatever the answer is, even if the device left the hand.
        broadcastDevice(player, false);
        if (player.isSpectator() || DeviceAccess.find(player).isEmpty()) return;
        if (player.getCooldowns().isOnCooldown(device)) {
            player.displayClientMessage(Component.translatable("message.btm.cooldown"), true);
            return;
        }
        TravelService.Result check = TravelService.check(player, payload.universe(), payload.dimension());
        if (!check.success()) {
            player.displayClientMessage(check.message(), true);
            return;
        }
        if (PortalEntity.open(player, payload.dimension()) == null) {
            player.displayClientMessage(Component.translatable("message.btm.unknown_destination"), true);
            return;
        }
        // At least the portal's life, so a cooldown of 0 can't stack portals: one live portal per player.
        player.getCooldowns().addCooldown(device, Math.max(Config.TRAVEL_COOLDOWN_TICKS.get(), PortalEntity.REMOVE_AT));
        player.displayClientMessage(Component.translatable("message.btm.portal_opened"), true);
    }
}
