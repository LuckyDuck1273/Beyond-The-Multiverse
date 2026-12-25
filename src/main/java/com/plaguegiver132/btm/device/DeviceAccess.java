package com.plaguegiver132.btm.device;

import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.compat.curios.CuriosCompat;

import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Where a player's Portal Device is: a hand, or the Curios Wrist slot. */
public final class DeviceAccess {
    private DeviceAccess() {}

    public static Optional<ItemStack> find(Player player) {
        if (player.getMainHandItem().is(BeyondTheMultiverse.PORTAL_DEVICE)) return Optional.of(player.getMainHandItem());
        if (player.getOffhandItem().is(BeyondTheMultiverse.PORTAL_DEVICE)) return Optional.of(player.getOffhandItem());
        // CuriosCompat only loads once called, so a game without Curios never touches Curios classes.
        return ModList.get().isLoaded("curios") ? CuriosCompat.findWrist(player) : Optional.empty();
    }

    public static HumanoidArm arm(Player player) {
        if (player.getMainHandItem().is(BeyondTheMultiverse.PORTAL_DEVICE)) return player.getMainArm();
        if (player.getOffhandItem().is(BeyondTheMultiverse.PORTAL_DEVICE)) return player.getMainArm().getOpposite();
        return HumanoidArm.LEFT;
    }
}
