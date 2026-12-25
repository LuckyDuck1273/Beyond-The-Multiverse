package com.plaguegiver132.btm.client;

import javax.annotation.Nullable;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.client.hologram.HologramScreen;
import com.plaguegiver132.btm.device.DeviceAccess;
import com.plaguegiver132.btm.network.DeviceAnimPayload;
import com.plaguegiver132.btm.network.DeviceClosedPayload;
import com.plaguegiver132.btm.network.OpenDevicePayload;
import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.Animation;
import com.zigythebird.playeranimcore.animation.RawAnimation;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.easing.EasingType;
import com.zigythebird.playeranimcore.enums.PlayState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Portal Device arm animations (Player Animation Library, art in player_animations/portal_device.json), and the
 * local open/close flow around them: raise, open the screen when the raise ends, lower on close.
 */
public final class DeviceAnimations {
    public static final ResourceLocation LAYER = id("portal_device");
    /** The raise animation's length: the screen opens when the arm is up. */
    private static final int SCREEN_DELAY = 15;
    /** Blends into and out of the vanilla pose (walk swing), so the arms don't pop. */
    private static final int FADE_TICKS = 4;

    @Nullable private static OpenDevicePayload pending;
    private static int pendingTicks;

    private DeviceAnimations() {}

    /** Client setup: adds the device layer to every player PAL builds from now on. */
    public static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500, Controller::new);
    }

    /** Plays raise_device_<arm>, then loops hold_device_<arm>. Does nothing if already raised. */
    public static void raise(AbstractClientPlayer player, HumanoidArm arm) {
        Controller c = controller(player);
        if (c == null || c.raised) return;
        Animation raise = animation("raise", arm), hold = animation("hold", arm);
        if (raise == null || hold == null) return;
        c.raised = true;
        c.arm = arm;
        c.raisedAt = player.tickCount;
        c.removeAllModifiers();
        // The raise file holds its last frame; play it once so the queue moves on to the hold loop.
        c.replaceAnimationWithFade(fadeIn(), RawAnimation.begin().then(raise, Animation.LoopType.PLAY_ONCE).thenLoop(hold));
    }

    /** Plays lower_device_<arm> for the raised arm. Does nothing if not raised. */
    public static void lower(AbstractClientPlayer player) {
        Controller c = controller(player);
        if (c == null || !c.raised) return;
        c.raised = false;
        Animation lower = animation("lower", c.arm);
        c.removeAllModifiers();
        if (lower == null) {
            c.stopTriggeredAnimation();
            return;
        }
        c.replaceAnimationWithFade(fadeIn(), RawAnimation.begin().thenPlay(lower));
        c.addModifierLast(AbstractFadeModifier.standardFadeOut(FADE_TICKS, EasingType.EASE_IN_OUT_SINE));
    }

    public static boolean isRaised(AbstractClientPlayer player) {
        Controller c = controller(player);
        return c != null && c.raised;
    }

    /** The arm of the last raise (the device arm while {@link #isRaised}). */
    public static HumanoidArm arm(AbstractClientPlayer player) {
        Controller c = controller(player);
        return c == null ? HumanoidArm.LEFT : c.arm;
    }

    /** Raising, holding or lowering: the layer is posing the arms. */
    public static boolean isActive(AbstractClientPlayer player) {
        Controller c = controller(player);
        return c != null && c.isActive();
    }

    /** Ticks since the last raise, partial tick included; meaningful while {@link #isRaised}. */
    public static float raisedTicks(AbstractClientPlayer player, float partialTick) {
        Controller c = controller(player);
        return c == null ? 0 : player.tickCount - c.raisedAt + partialTick;
    }

    /** The server let the local player open the device: raise the arm now, open the screen once it is up. */
    public static void onOpenDevice(OpenDevicePayload payload) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || pending != null) return; // held right-click repeats use(): keep the first open's timer
        raise(player, DeviceAccess.arm(player));
        pending = payload;
        pendingTicks = SCREEN_DELAY;
    }

    /** Someone in view (or the local player) raised or lowered their device. */
    public static void handle(DeviceAnimPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
            if (payload.raised()) raise(player, payload.arm());
            else lower(player);
        }
    }

    /** Closing the device without travelling: the arm comes down here at once and, through the server, for everyone watching. */
    public static void close() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) lower(player);
        PacketDistributor.sendToServer(new DeviceClosedPayload());
    }

    /** Client tick: opens the device screen when the raise has finished. */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (pending == null) return;
        if (minecraft.player == null) {
            pending = null;
            return;
        }
        if (--pendingTicks > 0) return;
        OpenDevicePayload payload = pending;
        pending = null;
        // Something else took the screen during the raise (pause menu, inventory): don't cover it, put the device away.
        if (minecraft.screen != null) close();
        else HologramScreen.open(payload);
    }

    @Nullable
    private static Controller controller(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAnimationLayer(player, LAYER) instanceof Controller c ? c : null;
    }

    @Nullable
    private static Animation animation(String move, HumanoidArm arm) {
        return PlayerAnimResources.getAnimation(id(move + "_device_" + arm.getSerializedName()));
    }

    private static AbstractFadeModifier fadeIn() {
        return AbstractFadeModifier.standardFadeIn(FADE_TICKS, EasingType.EASE_IN_OUT_SINE);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, path);
    }

    /** One per player: plays only what raise and lower trigger, and remembers the device arm. */
    private static final class Controller extends PlayerAnimationController {
        private HumanoidArm arm = HumanoidArm.LEFT;
        private boolean raised;
        private int raisedAt;

        private Controller(AbstractClientPlayer player) {
            super(player, (controller, state, setter) -> PlayState.STOP);
            // First person keeps the vanilla hands: the third-person pose holds the forearm below the view, so
            // PortalDeviceItemRenderer.onRenderHand draws the raised arm there instead.
            setFirstPersonMode(FirstPersonMode.DISABLED);
        }
    }
}
