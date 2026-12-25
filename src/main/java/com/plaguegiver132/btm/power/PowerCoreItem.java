package com.plaguegiver132.btm.power;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Unlocks the power in its {@code btm:power} component when used; kept when that does nothing. */
public class PowerCoreItem extends Item {
    private static final int COLOR = 0x3FA9FF;

    public PowerCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        ResourceLocation id = stack.get(BeyondTheMultiverse.POWER_COMPONENT);
        Power power = id == null ? null : PowerService.powers(serverPlayer).get(id);
        if (power == null) {
            player.displayClientMessage(Component.translatable("message.btm.core.unknown"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!PowerService.unlock(serverPlayer, ResourceKey.create(BtmRegistries.POWER, id))) {
            player.displayClientMessage(Component.translatable("message.btm.core.owned", power.displayName()), true);
            return InteractionResultHolder.fail(stack);
        }
        stack.consume(1, player);
        Vfx.sound(serverPlayer.serverLevel(), player.position(), SoundEvents.BEACON_ACTIVATE, 1, 1.4f);
        Vfx.burst(serverPlayer.serverLevel(), Vfx.tint(BtmParticles.SPARK.get(), COLOR), player.getBoundingBox().getCenter(), 40, 0.4, 0.15);
        return InteractionResultHolder.sidedSuccess(stack, false);
    }
}
