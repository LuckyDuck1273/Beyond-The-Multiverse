package com.plaguegiver132.btm.travel;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.compat.curios.CuriosCompat;
import com.plaguegiver132.btm.universe.Planet;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Players run out of air on a planet that is not breathable. The breathing events fire on both sides. */
public final class PlanetAir {
    public static final ResourceKey<DamageType> NO_AIR = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "no_air"));
    /** Worn in an armour or Curios slot, one of these lets a player breathe anywhere. */
    public static final TagKey<Item> BREATHING_GEAR = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "breathing_gear"));

    private PlanetAir() {}

    public static void onArrive(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) warn(player, UniverseIndexHolder.planet(player.level()));
    }

    public static void onBreathe(LivingBreatheEvent event) {
        if (event.getEntity() instanceof Player player) breathe(event, player, UniverseIndexHolder.planet(player.level()));
    }

    public static void onDrown(LivingDrownEvent event) {
        if (event.getEntity() instanceof Player player) drown(event, player, UniverseIndexHolder.planet(player.level()));
    }

    static void warn(ServerPlayer player, Planet planet) {
        if (needsAir(player, planet)) player.displayClientMessage(Component.translatable("message.btm.no_air"), false);
    }

    static void breathe(LivingBreatheEvent event, Player player, Planet planet) {
        if (outOfFluid(player) && needsAir(player, planet)) event.setCanBreathe(false);
    }

    /** Swaps vanilla's drowning damage and water bubbles for btm's own damage. */
    static void drown(LivingDrownEvent event, Player player, Planet planet) {
        if (!event.isDrowning() || !outOfFluid(player) || !needsAir(player, planet)) return;
        player.hurt(player.damageSources().source(NO_AIR), event.getDamageAmount());
        event.setDamageAmount(0);
        event.setBubbleCount(0);
    }

    // Under water vanilla decides, on any planet.
    private static boolean outOfFluid(Player player) {
        return player.getEyeInFluidType().isAir();
    }

    private static boolean needsAir(Player player, Planet planet) {
        return !planet.breathable() && !player.getAbilities().invulnerable && !MobEffectUtil.hasWaterBreathing(player) && !wearsGear(player);
    }

    private static boolean wearsGear(Player player) {
        for (ItemStack armor : player.getArmorSlots()) {
            if (armor.is(BREATHING_GEAR)) return true;
        }
        // CuriosCompat only loads once called, so a game without Curios never touches Curios classes.
        return ModList.get().isLoaded("curios") && CuriosCompat.isWearing(player, BREATHING_GEAR);
    }
}
