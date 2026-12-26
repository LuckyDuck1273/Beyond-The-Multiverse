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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Whoever has Oxygen Deprivation runs out of air, and a planet that is not breathable gives it to its players. The breathing
 * events fire on both sides, and a client knows its own player's effects, so both drain the same bubbles.
 */
public final class PlanetAir {
    public static final ResourceKey<DamageType> NO_AIR = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "no_air"));
    /** Worn in an armour or Curios slot, one of these protects against Oxygen Deprivation. */
    public static final TagKey<Item> BREATHING_GEAR = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "breathing_gear"));
    /** Only the planet's own effect has this cure, which is saved with it, so curing it never takes one from a command, potion or ability. */
    static final EffectCure PLANET_AIR = EffectCure.get("btm:planet_air");

    // shortcut: a shorter effect given on top of the planet's lasts as long as the planet's had left, split them if 5 seconds ever matter
    private static final int DURATION = 100;
    private static final int REFRESH_AT = 40;

    private PlanetAir() {}

    public static void onArrive(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) warn(player, planet(player));
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player, planet(player));
    }

    /** Vanilla merges a new effect into the old one: from then on it is no longer the planet's to remove. */
    public static void onEffectAdded(MobEffectEvent.Added event) {
        MobEffectInstance old = event.getOldEffectInstance();
        if (old != null && !event.getEffectInstance().getCures().contains(PLANET_AIR)) old.getCures().remove(PLANET_AIR);
    }

    public static void onBreathe(LivingBreatheEvent event) {
        if (!isDeprived(event.getEntity())) return;
        event.setCanBreathe(false);
        if (event.getEntity() instanceof Player) event.setConsumeAirAmount(1); // Respiration is for water; not for mobs, some use no air
    }

    /** Swaps vanilla's drowning damage and water bubbles for btm's own damage. In a fluid it stays drowning. */
    public static void onDrown(LivingDrownEvent event) {
        LivingEntity entity = event.getEntity();
        if (!event.isDrowning() || !entity.getEyeInFluidType().isAir() || !isDeprived(entity)) return;
        entity.hurt(entity.damageSources().source(NO_AIR), event.getDamageAmount());
        event.setDamageAmount(0);
        event.setBubbleCount(0);
    }

    static void warn(ServerPlayer player, Planet planet) {
        if (needsAir(player, planet)) player.displayClientMessage(Component.translatable("message.btm.no_air"), false);
    }

    static void tick(ServerPlayer player, Planet planet) {
        if (!needsAir(player, planet)) {
            player.removeEffectsCuredBy(PLANET_AIR);
            return;
        }
        MobEffectInstance effect = player.getEffect(BeyondTheMultiverse.OXYGEN_DEPRIVATION);
        if (effect != null && !(effect.getCures().contains(PLANET_AIR) && effect.endsWithin(REFRESH_AT))) return;
        // Ambient, or the HUD would blink the icon for its last 10 seconds, which is always.
        MobEffectInstance planets = new MobEffectInstance(BeyondTheMultiverse.OXYGEN_DEPRIVATION, DURATION, 0, true, false, true);
        planets.getCures().add(PLANET_AIR);
        player.addEffect(planets);
    }

    private static Planet planet(ServerPlayer player) {
        return UniverseIndexHolder.planet(player.server, player.level().dimension());
    }

    private static boolean needsAir(Player player, Planet planet) {
        return !planet.breathable() && !isProtected(player);
    }

    // What never drowns (undead, fish) needs no oxygen.
    private static boolean isDeprived(LivingEntity entity) {
        return entity.hasEffect(BeyondTheMultiverse.OXYGEN_DEPRIVATION) && entity.canDrownInFluidType(NeoForgeMod.WATER_TYPE.value()) && !isProtected(entity);
    }

    private static boolean isProtected(LivingEntity entity) {
        if (entity instanceof Player player && player.getAbilities().invulnerable) return true;
        for (ItemStack armor : entity.getArmorSlots()) {
            if (armor.is(BREATHING_GEAR)) return true;
        }
        // CuriosCompat only loads once called, so a game without Curios never touches Curios classes.
        return ModList.get().isLoaded("curios") && CuriosCompat.isWearing(entity, BREATHING_GEAR);
    }
}
