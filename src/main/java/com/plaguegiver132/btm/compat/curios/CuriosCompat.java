package com.plaguegiver132.btm.compat.curios;

import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/** The only class that touches Curios. Call it only when Curios is loaded. */
public final class CuriosCompat {
    private CuriosCompat() {}

    public static Optional<ItemStack> findWrist(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .flatMap(inventory -> inventory.findCurio("wrist", 0))
                .map(SlotResult::stack)
                .filter(stack -> stack.is(BeyondTheMultiverse.PORTAL_DEVICE));
    }

    public static boolean isWearing(LivingEntity entity, TagKey<Item> tag) {
        return CuriosApi.getCuriosInventory(entity).map(inventory -> inventory.isEquipped(stack -> stack.is(tag))).orElse(false);
    }
}
