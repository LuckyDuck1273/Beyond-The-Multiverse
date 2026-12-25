package com.plaguegiver132.btm.device;

import java.util.function.Consumer;

import com.plaguegiver132.btm.client.render.PortalDeviceItemRenderer;
import com.plaguegiver132.btm.network.BtmNetwork;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class PortalDeviceItem extends Item implements GeoItem {
    private static final String CONTROLLER = "device";
    private static final String PROJECT = "project";
    private static final String RETRACT = "retract";
    // Well under the client's 15-tick screen delay, so a lagging server never refuses a quick Travel.
    private static final int RAISE_TICKS = 8;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.portal_device.idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public PortalDeviceItem(Properties properties) {
        super(properties);
        // The server triggers project/retract, so GeckoLib must find this item by its synced id.
        GeoItem.registerSyncedAnimatable(this);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            // Held right-click repeats use() every 4 ticks: block it for the raise (15 ticks) so project isn't re-triggered.
            // use() never runs while the device is on cooldown, so this can't shorten a travel cooldown.
            serverPlayer.getCooldowns().addCooldown(this, RAISE_TICKS);
            BtmNetwork.openDevice(serverPlayer);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    /** Server: plays the screen's project (raised) or retract animation on this stack, for everyone watching {@code holder}. */
    public void animate(ServerPlayer holder, ItemStack stack, boolean raised) {
        triggerAnim(holder, GeoItem.getOrAssignId(stack, holder.serverLevel()), CONTROLLER, raised ? PROJECT : RETRACT);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, CONTROLLER, 0, state -> state.setAndContinue(IDLE))
                .triggerableAnim(PROJECT, RawAnimation.begin().thenPlayAndHold("animation.portal_device.project"))
                .triggerableAnim(RETRACT, RawAnimation.begin().thenPlay("animation.portal_device.retract")));
    }

    // GeckoLib only calls this on a physical client, so the client-only renderer class never loads on a server.
    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        PortalDeviceItemRenderer.provide(consumer);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
